package com.gimpel.fari.feature.study.data

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import audio.soniqo.speech.KokoroPack
import audio.soniqo.speech.ModelManager
import audio.soniqo.speech.SpeechSynthesizer as SoniqoSpeechSynthesizer
import audio.soniqo.speech.SpeechSynthesizerConfig
import audio.soniqo.speech.TtsModel
import com.gimpel.fari.core.domain.model.SupportedSpeechLanguages
import com.gimpel.fari.feature.study.domain.SpeechSynthesizer
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

internal class KokoroSpeechSynthesizer(
    context: Context,
    private val audioCache: TtsAudioCache,
    private val workerDispatcher: CoroutineDispatcher,
    private val playbackDispatcher: CoroutineDispatcher,
) : SpeechSynthesizer {
    private val appContext = context.applicationContext
    private val synthesisMutex = Mutex()
    private val requestGeneration = AtomicLong(0)
    private val activeTrack = AtomicReference<AudioTrack?>(null)
    private val lifecycleLock = Any()
    private var activeSpeakCount = 0
    private var releaseRequested = false
    @Volatile private var tts: SoniqoSpeechSynthesizer? = null

    override suspend fun speak(text: String, languageCode: String) {
        require(languageCode in SupportedSpeechLanguages.codes) {
            "Kokoro does not support the language code '$languageCode'."
        }
        if (text.isBlank()) return

        enterSpeak()
        try {
            val generation = requestGeneration.incrementAndGet()
            synthesisMutex.withLock {
                val voice = KokoroVoice.forLanguage(languageCode)
                val cacheKey = audioCache.keyFor(
                    text = text,
                    languageCode = languageCode,
                    modelVersion = MODEL_VERSION,
                    voice = voice,
                )
                var audio = audioCache.read(cacheKey)
                if (audio == null) {
                    val engine = withContext(workerDispatcher) { getEngine() }
                    val result = withContext(workerDispatcher) {
                        engine.synthesize(text, languageCode, voice)
                    }
                    currentCoroutineContext().ensureActive()
                    if (requestGeneration.get() != generation) return

                    audio = CachedPcmAudio(
                        sampleRate = result.sampleRate,
                        samples = result.pcm16.toShortSamples(),
                    )
                    audioCache.write(cacheKey, audio)
                }

                currentCoroutineContext().ensureActive()
                if (requestGeneration.get() != generation) return
                withContext(playbackDispatcher) {
                    play(audio.samples, audio.sampleRate, generation)
                }
            }
        } finally {
            leaveSpeak()
        }
    }

    override fun stop() {
        requestGeneration.incrementAndGet()
        runCatching { tts?.stop() }
        activeTrack.getAndSet(null)?.let { track ->
            runCatching {
                track.pause()
                track.flush()
                track.stop()
            }
        }
    }

    override fun release() {
        synchronized(lifecycleLock) { releaseRequested = true }
        stop()
        closeEngineWhenIdle()
    }

    private fun getEngine(): SoniqoSpeechSynthesizer {
        tts?.let { return it }
        check(
            ModelManager.areTtsModelsReady(
                context = appContext,
                ttsModel = TtsModel.KOKORO_SHORT_TURN,
                kokoroPack = KokoroPack.MULTILINGUAL,
            ),
        ) { "Download the Kokoro voice model before playing cards." }

        val modelDirectory = ModelManager.ttsModelDir(
            context = appContext,
            ttsModel = TtsModel.KOKORO_SHORT_TURN,
            kokoroPack = KokoroPack.MULTILINGUAL,
        )
        return SoniqoSpeechSynthesizer(
            config = SpeechSynthesizerConfig(
                modelDir = modelDirectory,
                ttsModel = TtsModel.KOKORO_SHORT_TURN,
            ),
        ).also { tts = it }
    }

    private fun enterSpeak() {
        synchronized(lifecycleLock) {
            check(!releaseRequested) { "Speech playback has already been released." }
            activeSpeakCount++
        }
    }

    private fun leaveSpeak() {
        synchronized(lifecycleLock) { activeSpeakCount-- }
        closeEngineWhenIdle()
    }

    private fun closeEngineWhenIdle() {
        val engineToClose = synchronized(lifecycleLock) {
            if (releaseRequested && activeSpeakCount == 0) tts.also { tts = null } else null
        }
        runCatching { engineToClose?.close() }
    }

    private suspend fun play(samples: ShortArray, sampleRate: Int, generation: Long) {
        val minimumBufferSize = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(2)
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .build(),
            )
            .setBufferSizeInBytes(minimumBufferSize)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        activeTrack.set(track)
        try {
            track.play()
            var offset = 0
            while (offset < samples.size && requestGeneration.get() == generation) {
                currentCoroutineContext().ensureActive()
                val count = minOf(PCM_CHUNK_SIZE, samples.size - offset)
                val written = track.write(samples, offset, count, AudioTrack.WRITE_BLOCKING)
                if (written < 0 && requestGeneration.get() != generation) break
                check(written > 0) { "Audio playback failed." }
                offset += written
            }
        } finally {
            activeTrack.compareAndSet(track, null)
            runCatching { track.stop() }
            track.release()
        }
    }

    private fun ByteArray.toShortSamples(): ShortArray {
        require(size % Short.SIZE_BYTES == 0) { "Kokoro returned incomplete PCM16 audio." }
        return ShortArray(size / Short.SIZE_BYTES) { index ->
            val lowByte = this[index * Short.SIZE_BYTES].toInt() and 0xff
            val highByte = this[index * Short.SIZE_BYTES + 1].toInt()
            ((highByte shl 8) or lowByte).toShort()
        }
    }

    private companion object {
        const val MODEL_VERSION = "kokoro-multi-lang-v1_0"
        const val PCM_CHUNK_SIZE = 4096
    }
}
