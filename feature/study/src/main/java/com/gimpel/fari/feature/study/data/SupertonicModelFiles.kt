package com.gimpel.fari.feature.study.data

import android.content.Context
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

internal object SupertonicModelFiles {
    private const val MODEL_VERSION = "supertonic-3-int8-2026-05-11"
    private const val MODEL_DIRECTORY = "sherpa-onnx-supertonic-3-tts-int8-2026-05-11"
    private const val MODEL_URL = "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/sherpa-onnx-supertonic-3-tts-int8-2026-05-11.tar.bz2"
    private const val MAX_ARCHIVE_BYTES = 500_000_000L
    private const val MAX_FILE_BYTES = 300_000_000L
    private const val MAX_EXPANDED_BYTES = 500_000_000L
    private const val MAX_ARCHIVE_ENTRIES = 1_000

    private val onnxModelFiles = listOf(
        "duration_predictor.int8.onnx",
        "text_encoder.int8.onnx",
        "vector_estimator.int8.onnx",
        "vocoder.int8.onnx",
    )
    private val requiredModelFiles = onnxModelFiles + listOf("tts.json", "unicode_indexer.bin", "voice.bin")
    private val minimumFileBytes = mapOf(
        "duration_predictor.int8.onnx" to 1_000_000L,
        "text_encoder.int8.onnx" to 20_000_000L,
        "vector_estimator.int8.onnx" to 50_000_000L,
        "vocoder.int8.onnx" to 15_000_000L,
        "tts.json" to 1_000L,
        "unicode_indexer.bin" to 100_000L,
        "voice.bin" to 100_000L,
    )

    fun installedDirectory(context: Context): File? =
        File(root(context), MODEL_DIRECTORY).takeIf { isInstalled(context) }

    fun isInstalled(context: Context): Boolean {
        val directory = File(root(context), MODEL_DIRECTORY)
        return File(directory, ".installed-version").takeIf(File::isFile)?.readText() == MODEL_VERSION &&
            runCatching { validateModel(directory) }.isSuccess
    }

    fun archive(context: Context): File = File(root(context), "$MODEL_DIRECTORY.tar.bz2")

    fun stagingDirectory(context: Context): File = File(root(context), "$MODEL_DIRECTORY.staging")

    suspend fun downloadArchive(
        context: Context,
        onProgress: suspend (doneBytes: Long, totalBytes: Long?) -> Unit,
    ) {
        val root = root(context)
        check(root.mkdirs() || root.isDirectory) { "Could not create the voice model directory." }
        val destination = archive(context)
        val temporary = File(root, "${destination.name}.part")
        temporary.delete()
        val connection = (URL(MODEL_URL).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20_000
            readTimeout = 30_000
            instanceFollowRedirects = true
            requestMethod = "GET"
        }
        try {
            connection.connect()
            check(connection.responseCode in 200..299) {
                "Model download failed (HTTP ${connection.responseCode})."
            }
            val totalBytes = connection.contentLengthLong.takeIf { it > 0L }
            onProgress(0L, totalBytes)
            connection.inputStream.use { input ->
                FileOutputStream(temporary).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var copied = 0L
                    var lastReported = 0L
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        copied += read
                        check(copied <= MAX_ARCHIVE_BYTES) { "The model archive is larger than expected." }
                        output.write(buffer, 0, read)
                        if (copied - lastReported >= PROGRESS_STEP_BYTES) {
                            onProgress(copied, totalBytes)
                            lastReported = copied
                        }
                    }
                    output.fd.sync()
                    check(totalBytes == null || copied == totalBytes) { "The model download was incomplete." }
                    onProgress(copied, totalBytes)
                }
            }
            destination.delete()
            check(temporary.renameTo(destination)) { "The downloaded voice model could not be saved." }
        } finally {
            connection.disconnect()
        }
    }

    suspend fun extractArchive(
        context: Context,
        onProgress: suspend (doneBytes: Long, totalBytes: Long) -> Unit,
    ) {
        val archive = archive(context)
        check(archive.isFile) { "The downloaded voice model archive is missing." }
        val staging = stagingDirectory(context)
        staging.deleteRecursively()
        check(staging.mkdirs() || staging.isDirectory) { "Could not prepare the voice model directory." }
        val totalBytes = inspectExpandedSize(archive, staging)
        check(totalBytes > 0L) { "The voice model archive is empty." }
        onProgress(0L, totalBytes)
        extractInto(archive, staging, totalBytes, onProgress)

        val modelDirectory = findModelDirectory(staging)
            ?: error("The downloaded Supertonic 3 package did not contain its model files.")
        validateModel(modelDirectory)
        File(modelDirectory, ".installed-version").writeText(MODEL_VERSION)

        val installed = File(root(context), MODEL_DIRECTORY)
        val previous = File(root(context), "$MODEL_DIRECTORY.old")
        previous.deleteRecursively()
        if (installed.exists()) {
            check(installed.renameTo(previous)) { "The previous voice model could not be replaced." }
        }
        if (!modelDirectory.renameTo(installed)) {
            if (previous.exists()) previous.renameTo(installed)
            error("The verified voice model could not be installed.")
        }
        check(isInstalled(context)) { "The installed Supertonic 3 model did not pass validation." }
        previous.deleteRecursively()
        staging.deleteRecursively()
        archive.delete()
    }

    private suspend fun inspectExpandedSize(archive: File, staging: File): Long {
        var expandedBytes = 0L
        var entries = 0
        openTar(archive).use { tar ->
            var entry = tar.nextTarEntry
            while (entry != null) {
                currentCoroutineContext().ensureActive()
                entries += 1
                check(entries <= MAX_ARCHIVE_ENTRIES) { "The model archive contains too many files." }
                validateEntry(entry, staging)
                if (!entry.isDirectory) {
                    check(entry.size in 0L..MAX_FILE_BYTES) { "The model archive contains an oversized file." }
                    expandedBytes += entry.size
                    check(expandedBytes <= MAX_EXPANDED_BYTES) { "The unpacked model is larger than expected." }
                }
                entry = tar.nextTarEntry
            }
        }
        return expandedBytes
    }

    private suspend fun extractInto(
        archive: File,
        staging: File,
        totalBytes: Long,
        onProgress: suspend (doneBytes: Long, totalBytes: Long) -> Unit,
    ) {
        var expandedBytes = 0L
        var entries = 0
        var lastReported = 0L
        openTar(archive).use { tar ->
            var entry = tar.nextTarEntry
            while (entry != null) {
                currentCoroutineContext().ensureActive()
                entries += 1
                check(entries <= MAX_ARCHIVE_ENTRIES) { "The model archive contains too many files." }
                val destination = validateEntry(entry, staging)
                if (entry.isDirectory) {
                    check(destination.mkdirs() || destination.isDirectory) { "Could not unpack the voice model." }
                } else {
                    check(entry.size in 0L..MAX_FILE_BYTES) { "The model archive contains an oversized file." }
                    destination.parentFile?.let { parent ->
                        check(parent.mkdirs() || parent.isDirectory) { "Could not create the model directory." }
                    }
                    FileOutputStream(destination).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = tar.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            expandedBytes += read
                            if (expandedBytes - lastReported >= PROGRESS_STEP_BYTES) {
                                onProgress(expandedBytes, totalBytes)
                                lastReported = expandedBytes
                            }
                        }
                        output.fd.sync()
                    }
                }
                entry = tar.nextTarEntry
            }
        }
        check(expandedBytes == totalBytes) { "The voice model archive was extracted incompletely." }
        onProgress(expandedBytes, totalBytes)
    }

    private fun validateEntry(
        entry: org.apache.commons.compress.archivers.tar.TarArchiveEntry,
        root: File,
    ): File {
        check(!entry.isSymbolicLink && !entry.isLink) { "The model archive contains an unsupported link." }
        check(entry.isDirectory || entry.isFile) { "The model archive contains an unsupported file type." }
        val destination = File(root, entry.name).canonicalFile
        val rootPath = root.canonicalPath + File.separator
        check(destination.path.startsWith(rootPath) || destination == root.canonicalFile) {
            "The model archive contains an invalid path."
        }
        return destination
    }

    private fun openTar(archive: File): TarArchiveInputStream = TarArchiveInputStream(
        BZip2CompressorInputStream(BufferedInputStream(FileInputStream(archive))),
    )

    private fun findModelDirectory(staging: File): File? = staging.walkTopDown()
        .firstOrNull { it.isFile && it.name == requiredModelFiles.first() }
        ?.parentFile

    private fun validateModel(directory: File) {
        requiredModelFiles.forEach { name ->
            val file = File(directory, name)
            check(file.isFile && file.length() >= minimumFileBytes.getValue(name)) {
                "The Supertonic 3 package is missing or has an incomplete $name."
            }
        }
        val onnxBytes = onnxModelFiles.sumOf { File(directory, it).length() }
        check(onnxBytes >= MINIMUM_ONNX_BYTES) { "The Supertonic 3 model files are incomplete." }
    }

    private fun root(context: Context) = File(context.noBackupFilesDir, "speech-models")

    private const val MINIMUM_ONNX_BYTES = 100_000_000L
    private const val PROGRESS_STEP_BYTES = 1_000_000L
}
