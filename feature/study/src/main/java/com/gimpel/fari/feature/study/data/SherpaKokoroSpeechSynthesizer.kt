package com.gimpel.fari.feature.study.data

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.gimpel.fari.core.domain.model.SupportedSpeechLanguages
import com.gimpel.fari.feature.study.domain.SpeechSynthesizer
import com.k2fsa.sherpa.onnx.GenerationConfig
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsKokoroModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

internal class SherpaKokoroSpeechSynthesizer(
    private val modelStore: KokoroModelStore,
    private val audioCache: TtsAudioCache,
    private val workerDispatcher: CoroutineDispatcher,
    private val playbackDispatcher: CoroutineDispatcher,
) : SpeechSynthesizer {
    private val synthesisMutex = Mutex()
    private val requestGeneration = AtomicLong(0)
    private val activeTrack = AtomicReference<AudioTrack?>(null)
    private val lifecycleLock = Any()
    private var activeSpeakCount = 0
    private var releaseRequested = false
    @Volatile private var tts: OfflineTts? = null

    override suspend fun speak(text: String, languageCode: String) {
        require(languageCode in SupportedSpeechLanguages.codes) {
            "Kokoro does not have a phonemizer mapping for the language code '$languageCode'."
        }
        val espeakVoice = KokoroLanguageCodes.forLanguage(languageCode)
        val speakerId = KokoroLanguageCodes.speakerId(languageCode)
        if (text.isBlank()) return
        enterSpeak()
        try {
            val generation = requestGeneration.incrementAndGet()
            synthesisMutex.withLock {
                val cacheKey = audioCache.keyFor(
                    text = text,
                    languageCode = languageCode,
                    modelVersion = KokoroModelFiles.MODEL_VERSION,
                    speakerId = speakerId,
                    speed = SPEECH_SPEED,
                )
                var audio = audioCache.read(cacheKey)
                if (audio == null) {
                    val synthesisText = if (languageCode == JAPANESE_LANGUAGE_CODE) {
                        withContext(workerDispatcher) { JapaneseTextNormalizer.toKana(text) }
                    } else {
                        text
                    }
                    val engine = withContext(workerDispatcher) { getEngine() }
                    val generated = withContext(workerDispatcher) {
                        engine.generateWithConfig(
                            text = synthesisText,
                            config = GenerationConfig(
                                sid = speakerId,
                                speed = SPEECH_SPEED,
                                extra = mapOf("lang" to espeakVoice),
                            ),
                        )
                    }
                    currentCoroutineContext().ensureActive()
                    if (requestGeneration.get() != generation) return
                    val pcmSamples = withContext(workerDispatcher) { generated.samples.toPcm16() }
                    audio = CachedPcmAudio(
                        sampleRate = generated.sampleRate,
                        samples = pcmSamples,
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
        releaseEngineWhenIdle()
    }

    private fun getEngine(): OfflineTts {
        tts?.let { return it }
        val directory = modelStore.installedModelDirectory()
            ?: error("Download the Kokoro voice model before playing cards.")
        return OfflineTts(
            config = OfflineTtsConfig(
                model = OfflineTtsModelConfig(
                    kokoro = OfflineTtsKokoroModelConfig(
                        model = File(directory, "model.onnx").absolutePath,
                        voices = File(directory, "voices.bin").absolutePath,
                        tokens = File(directory, "tokens.txt").absolutePath,
                        dataDir = File(directory, "espeak-ng-data").absolutePath,
                        lexicon = listOf("lexicon-us-en.txt", "lexicon-gb-en.txt", "lexicon-zh.txt")
                            .joinToString(",") { File(directory, it).absolutePath },
                        dictDir = File(directory, "dict").absolutePath,
                    ),
                    numThreads = THREAD_COUNT,
                    debug = false,
                    provider = "cpu",
                ),
                ruleFsts = listOf("phone-zh.fst", "date-zh.fst", "number-zh.fst")
                    .joinToString(",") { File(directory, it).absolutePath },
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
        releaseEngineWhenIdle()
    }

    private fun releaseEngineWhenIdle() {
        val engineToRelease = synchronized(lifecycleLock) {
            if (releaseRequested && activeSpeakCount == 0) tts.also { tts = null } else null
        }
        engineToRelease?.release()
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

    private fun FloatArray.toPcm16() = ShortArray(size) { index ->
        (this[index].coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort()
    }

    private companion object {
        const val JAPANESE_LANGUAGE_CODE = "ja"
        const val SPEECH_SPEED = 1f
        const val THREAD_COUNT = 2
        const val PCM_CHUNK_SIZE = 4096
    }
}
