# Kokoro TTS Migration Design

## Intent

Replace the study feature's offline Supertonic 3 speech with the multilingual Kokoro model through [soniqo/speech-android](https://github.com/soniqo/speech-android). Users will download one TTS-only model bundle, then generate card speech on device. The database starts fresh, so this change does not add a database migration.

## Goals

- Keep the feature's pure Kotlin `SpeechSynthesizer` and `TtsModelRepository` contracts; replace their data-layer implementations.
- Use `speech-android`'s `ModelManager.ensureTtsModels` and readiness APIs for download, validation, and cache ownership.
- Preserve background download progress, retry, failure, and playback cancellation behavior.
- Limit new deck language choices to Kokoro's eight multilingual languages: English (`en`), French (`fr`), Spanish (`es`), Italian (`it`), Portuguese (`pt`), Hindi (`hi`), Japanese (`ja`), and Chinese (`zh`). Use the default voice for each: `af_heart`, `ff_siwis`, `ef_dora`, `if_sara`, `pf_dora`, `hf_alpha`, `jf_alpha`, and `zf_xiaobei` respectively.
- Raise the app and study feature minimum SDK to API 26, which is the SDK's declared minimum.
- Package only `arm64-v8a` and `x86_64`, the ABIs that the SDK's native speech library provides.
- Keep audio caching keyed by model version, text, language, and voice.

## Non-goals

- No schema changes or database migration.
- No voice picker, German voice pack, Supertonic fallback, or speech-recognition feature.
- No new Gradle module; the implementation remains within the existing `:feature:study` vertical slice.

## Constraints

- Add `audio.soniqo:speech:0.0.28` to `:feature:study` and use the TTS-only Kokoro profile (`KOKORO_SHORT_TURN`, multilingual pack).
- The app currently has `minSdk = 24`. API 24 and 25 devices will no longer be able to install the app after the minimum is raised to 26.
- Do not fetch the SDK's complete speech pipeline bundle; only Kokoro TTS assets should be downloaded.
- The app's import format and database language columns remain unchanged strings.
- Model and SDK licensing must point to the Apache-2.0 Kokoro bundle and SDK, replacing the Supertonic license asset and attribution.

## Approaches

1. **Selected: SDK model manager with an app WorkManager wrapper.** Call `ModelManager.ensureTtsModels` from one app-owned `CoroutineWorker`, report its progress to the existing model status and notification flow, and use `ModelManager.areTtsModelsReady`/`ttsModelDir` for readiness and engine setup. The SDK's bundled `ModelDownloadWorker` does not expose a standalone TTS-only phase, so using it would also require downloading the pipeline bundle or miss the TTS-only assets. This wrapper keeps downloads resumable while the SDK owns model files and validation.
2. Keep the current custom archive downloader and validation, but replace only synthesis. This duplicates model file layout and cache rules already implemented by the SDK, so it is not selected.

## Architecture and behavior

`core:domain` continues to own the supported speech-language list. `feature:deckimport` presents that list, and `feature:study` validates the selected card-side language before synthesis. No UI or domain code depends on SDK types.

In `feature:study:data`, a Kokoro model store observes the app's unique WorkManager request and maps readiness, byte progress, and failure into `TtsModelStatus`. A single download worker calls the SDK's TTS-only manager and keeps the existing app-specific foreground and result notifications. There is no extraction state because the SDK downloads model files directly.

A Kokoro synthesizer adapter creates the SDK `SpeechSynthesizer` from the SDK-owned TTS directory, invokes synchronous synthesis on the worker dispatcher, converts its little-endian PCM16 result for the existing `AudioTrack` playback path, and closes the native engine when playback requests are idle. `stop()` cancels the active generation and playback. The cache key includes the selected language and voice so a voice or model change cannot reuse mismatched audio.

The study download panel and deck import copy name Kokoro and its eight languages. Replace the Supertonic retry receiver and license link/asset with Kokoro equivalents, and remove the Supertonic dependency and downloader code.

## Review focus

- API 24/25 support is intentionally dropped to meet the SDK's API 26 minimum.
- Only a TTS-only model set is requested; verify no VAD, STT, or enhancer assets are fetched.
- Stop/release races must not close the native synthesizer while a synthesis call is active.
- Imported language codes outside the eight supported values must not reach the SDK.

## Verification

Build the app after implementation to catch SDK API and Android manifest/minimum-SDK integration issues. Do not change or migrate the database. Tests are outside this request unless separately requested.

## References

- [speech-android README](https://github.com/soniqo/speech-android)
- [SDK minimum SDK and dependency metadata](https://github.com/soniqo/speech-android/blob/main/sdk/build.gradle.kts)
- [Kokoro multilingual model card](https://huggingface.co/soniqo/Kokoro-82M-ONNX)
