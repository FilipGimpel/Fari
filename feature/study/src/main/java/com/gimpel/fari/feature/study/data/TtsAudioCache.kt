package com.gimpel.fari.feature.study.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.UUID
import java.util.zip.CRC32

internal data class CachedPcmAudio(
    val sampleRate: Int,
    val samples: ShortArray,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as CachedPcmAudio

        if (sampleRate != other.sampleRate) return false
        if (!samples.contentEquals(other.samples)) return false

        return true
    }

    override fun hashCode(): Int {
        var result = sampleRate
        result = 31 * result + samples.contentHashCode()
        return result
    }
}

internal data class TtsAudioCacheChange(val text: String, val languageCode: String)

internal class TtsAudioCache(
    private val directory: File,
    private val ioDispatcher: CoroutineDispatcher,
) {
    private val temporaryCleanupMutex = Mutex()
    private val mutableChanges = MutableSharedFlow<TtsAudioCacheChange>(extraBufferCapacity = 32)
    val changes: SharedFlow<TtsAudioCacheChange> = mutableChanges.asSharedFlow()
    @Volatile private var temporaryFilesCleaned = false

    fun keyFor(
        text: String,
        languageCode: String,
        modelVersion: String,
        speakerId: Int,
        speed: Float,
    ): String {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.updateInt(KEY_FORMAT_VERSION)
        digest.updateString(text)
        digest.updateString(languageCode)
        digest.updateString(modelVersion)
        digest.updateInt(speakerId)
        digest.updateInt(java.lang.Float.floatToIntBits(speed))
        return digest.digest().toHex()
    }

    suspend fun read(key: String): CachedPcmAudio? = withContext(ioDispatcher) {
        val file = cacheFile(key)
        try {
            cleanupTemporaryFilesOnce()
            if (!file.isFile) return@withContext null
            DataInputStream(BufferedInputStream(FileInputStream(file))).use { input ->
                if (input.readInt() != FILE_MAGIC || input.readInt() != FILE_VERSION) {
                    throw IOException("Unsupported TTS audio cache file.")
                }
                val sampleRate = input.readInt()
                val sampleCount = input.readInt()
                val expectedLength = HEADER_BYTES + sampleCount.toLong() * Short.SIZE_BYTES + Int.SIZE_BYTES
                if (sampleRate <= 0 || sampleCount <= 0 || file.length() != expectedLength) {
                    throw IOException("Invalid TTS audio cache file.")
                }

                val checksum = CRC32().apply {
                    updateInt(sampleRate)
                    updateInt(sampleCount)
                }
                val samples = ShortArray(sampleCount)
                for (index in samples.indices) {
                    if (index % IO_CHECK_INTERVAL == 0) currentCoroutineContext().ensureActive()
                    val sample = input.readShort()
                    checksum.updateShort(sample)
                    samples[index] = sample
                }
                val storedChecksum = input.readInt().toLong() and 0xffff_ffffL
                if (checksum.value != storedChecksum) throw IOException("Corrupt TTS audio cache file.")
                currentCoroutineContext().ensureActive()
                CachedPcmAudio(sampleRate, samples)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            runCatching { file.delete() }
            null
        }
    }

    suspend fun contains(key: String): Boolean = withContext(ioDispatcher) {
        val file = cacheFile(key)
        try {
            cleanupTemporaryFilesOnce()
            if (!file.isFile) return@withContext false
            DataInputStream(BufferedInputStream(FileInputStream(file))).use { input ->
                if (input.readInt() != FILE_MAGIC || input.readInt() != FILE_VERSION) {
                    throw IOException("Unsupported TTS audio cache file.")
                }
                val sampleRate = input.readInt()
                val sampleCount = input.readInt()
                val expectedLength = HEADER_BYTES + sampleCount.toLong() * Short.SIZE_BYTES + Int.SIZE_BYTES
                if (sampleRate <= 0 || sampleCount <= 0 || file.length() != expectedLength) {
                    throw IOException("Invalid TTS audio cache file.")
                }

                val checksum = CRC32().apply {
                    updateInt(sampleRate)
                    updateInt(sampleCount)
                }
                repeat(sampleCount) { index ->
                    if (index % IO_CHECK_INTERVAL == 0) currentCoroutineContext().ensureActive()
                    checksum.updateShort(input.readShort())
                }
                val storedChecksum = input.readInt().toLong() and 0xffff_ffffL
                if (checksum.value != storedChecksum) throw IOException("Corrupt TTS audio cache file.")
                currentCoroutineContext().ensureActive()
                true
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            runCatching { file.delete() }
            false
        }
    }

    suspend fun write(key: String, audio: CachedPcmAudio, text: String, languageCode: String): Boolean {
        val saved = try {
            withContext(ioDispatcher) {
                cleanupTemporaryFilesOnce()
                if (audio.sampleRate <= 0 || audio.samples.isEmpty()) return@withContext false
                if (!directory.isDirectory && !directory.mkdirs()) return@withContext false

                val destination = cacheFile(key)
                val temporary = File(directory, "$key.${UUID.randomUUID()}.part")
                try {
                    DataOutputStream(BufferedOutputStream(FileOutputStream(temporary))).use { output ->
                        output.writeInt(FILE_MAGIC)
                        output.writeInt(FILE_VERSION)
                        output.writeInt(audio.sampleRate)
                        output.writeInt(audio.samples.size)
                        val checksum = CRC32().apply {
                            updateInt(audio.sampleRate)
                            updateInt(audio.samples.size)
                        }
                        for (index in audio.samples.indices) {
                            if (index % IO_CHECK_INTERVAL == 0) currentCoroutineContext().ensureActive()
                            val sample = audio.samples[index]
                            output.writeShort(sample.toInt())
                            checksum.updateShort(sample)
                        }
                        output.writeInt(checksum.value.toInt())
                    }
                    currentCoroutineContext().ensureActive()
                    if (!temporary.renameTo(destination)) {
                        throw IOException("Could not publish TTS audio cache file.")
                    }
                    true
                } finally {
                    temporary.delete()
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Cached audio is optional; playback must continue if storage is unavailable.
            false
        }
        if (saved) mutableChanges.emit(TtsAudioCacheChange(text, languageCode))
        return saved
    }

    private suspend fun cleanupTemporaryFilesOnce() {
        if (temporaryFilesCleaned) return
        temporaryCleanupMutex.withLock {
            if (temporaryFilesCleaned) return@withLock
            directory.listFiles()
                ?.filter { it.isFile && it.name.endsWith(TEMPORARY_FILE_SUFFIX) }
                ?.forEach { it.delete() }
            temporaryFilesCleaned = true
        }
    }

    private fun cacheFile(key: String) = File(directory, "$key.pcm")

    private companion object {
        const val FILE_MAGIC = 0x4B414E4B // KANK
        const val FILE_VERSION = 1
        const val KEY_FORMAT_VERSION = 2
        const val HEADER_BYTES = 4 * Int.SIZE_BYTES
        const val TEMPORARY_FILE_SUFFIX = ".part"
        const val IO_CHECK_INTERVAL = 8_192
        const val HEX = "0123456789abcdef"

        fun MessageDigest.updateInt(value: Int) {
            update(ByteBuffer.allocate(Int.SIZE_BYTES).putInt(value).array())
        }

        fun MessageDigest.updateString(value: String) {
            val bytes = value.toByteArray(StandardCharsets.UTF_8)
            updateInt(bytes.size)
            update(bytes)
        }

        fun CRC32.updateInt(value: Int) {
            update(value ushr 24)
            update(value ushr 16)
            update(value ushr 8)
            update(value)
        }

        fun CRC32.updateShort(value: Short) {
            val unsigned = value.toInt() and 0xffff
            update(unsigned ushr 8)
            update(unsigned)
        }

        fun ByteArray.toHex(): String = buildString(size * 2) {
            for (byte in this@toHex) {
                val value = byte.toInt() and 0xff
                append(HEX[value ushr 4])
                append(HEX[value and 0x0f])
            }
        }
    }
}
