# Kokoro TTS Migration Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use `superpowers:executing-plans` to apply this plan task by task after the partner chooses an execution approach.

**Goal:** Replace Supertonic 3 study speech with Kokoro multilingual TTS from `soniqo/speech-android`.

**Architecture:** Keep `SpeechSynthesizer` and `TtsModelRepository` as pure Kotlin feature contracts. In `:feature:study`, adapt the SDK synthesizer and TTS-only model manager behind those contracts, retaining Fari's WorkManager status and notification flow.

**Tech Stack:** Kotlin, Android, WorkManager, Koin, Compose, `audio.soniqo:speech:0.0.28`.

**Spec:** `docs/superpowers/specs/2026-12-01-kokoro-tts-design.md`

## Global Constraints

- `app` and `:feature:study` use `minSdk = 26`; API 24 and 25 support is dropped.
- Use `audio.soniqo:speech:0.0.28` and cache synthesized audio under model version `kokoro-multi-lang-v1_0`.
- Use only `TtsModel.KOKORO_SHORT_TURN` with `KokoroPack.MULTILINGUAL`; fetch TTS assets only.
- Supported language codes are exactly `en`, `fr`, `es`, `it`, `pt`, `hi`, `ja`, and `zh`.
- Default voices are `af_heart`, `ff_siwis`, `ef_dora`, `if_sara`, `pf_dora`, `hf_alpha`, `jf_alpha`, and `zf_xiaobei` in that code order.
- Make no database or import-format change and add no database migration.
- Do not add or run tests unless separately requested. Use `./gradlew :app:assembleDebug` for compile and manifest checks.
- Do not add an SDK module or fetch VAD, STT, enhancer, German pack, or Supertonic fallback assets.
- Push the feature branch and open a PR targeting `main` after implementation and review.

## Review Focus

- A deck imported with a stale unsupported language code must stop before calling the SDK.
- A partial Kokoro cache must remain `Missing` until `areTtsModelsReady` returns true.
- The TTS-only download must not enqueue pipeline, VAD, STT, or enhancer assets.
- A voice or model version change must not reuse cached PCM generated with different inputs.
- Stop and release during synchronous native synthesis must not play stale audio or close a live engine.

---

### Task 1: Commit the approved design artifacts

**Files:**
- Include: `docs/superpowers/specs/2026-12-01-kokoro-tts-design.md`
- Include: `docs/superpowers/plans/2026-12-01-kokoro-tts-migration.md`

**Interfaces:**
- Consumes: the design approved by the partner.
- Produces: committed design and implementation plan for the PR.

- [x] **Step 1: Force-add the approved documents**

The repository ignores `docs/`, so stage these two reviewed files with `git add -f` and verify both appear in the staged diff.

- [x] **Step 2: Commit the documents**

```bash
git commit -m "docs: record Kokoro migration design and plan"
```

---

### Task 2: Limit deck language choices to Kokoro's coverage

**Files:**
- Modify: `core/domain/src/main/kotlin/com/gimpel/fari/core/domain/model/SupportedSpeechLanguages.kt`
- Modify: `feature/deckimport/src/main/java/com/gimpel/fari/feature/deckimport/presentation/DeckImportScreen.kt`
- Modify: `feature/deckimport/src/main/java/com/gimpel/fari/feature/deckimport/domain/GetAvailableLanguagesUseCase.kt`

**Interfaces:**
- Consumes: `SupportedSpeechLanguages.all` and `SupportedSpeechLanguages.codes`.
- Produces: the exact selectable language codes `en`, `fr`, `es`, `it`, `pt`, `hi`, `ja`, `zh`; show Portuguese as Brazilian and Chinese as Mandarin.

- [x] **Step 1: Replace the supported-language list**

Keep the existing `SpeechLanguage` model and name lookup. Set the eight entries to English (US), French, Spanish, Italian, Portuguese (Brazil), Hindi, Japanese, and Chinese (Mandarin), using the codes from the global constraints.

Update the parallel flag lookup for the same eight codes: use the US flag for `en`, Brazilian flag for `pt`, and Chinese flag for `zh`.

- [x] **Step 2: Update the deck-import explanation**

Replace the Supertonic/31-language sentence with a Kokoro/8-language explanation. The language options continue to come from `GetAvailableLanguagesUseCase`, so no second list is added.

- [x] **Step 3: Build the app**

Run: `./gradlew :app:assembleDebug`

Expected: `BUILD SUCCESSFUL`; the import screen compiles with language choices derived from the eight-entry catalog.

- [x] **Step 4: Commit the language slice**

```bash
git add core/domain/src/main/kotlin/com/gimpel/fari/core/domain/model/SupportedSpeechLanguages.kt feature/deckimport/src/main/java/com/gimpel/fari/feature/deckimport/presentation/DeckImportScreen.kt feature/deckimport/src/main/java/com/gimpel/fari/feature/deckimport/domain/GetAvailableLanguagesUseCase.kt
git commit -m "feat(deckimport): limit speech languages to Kokoro"
```

---

### Task 3: Add the SDK synthesizer adapter

**Files:**
- Create: `feature/study/src/main/java/com/gimpel/fari/feature/study/data/KokoroSpeechSynthesizer.kt`
- Create: `feature/study/src/main/java/com/gimpel/fari/feature/study/data/KokoroVoice.kt`
- Modify: `feature/study/src/main/java/com/gimpel/fari/feature/study/data/TtsAudioCache.kt`
- Modify: `feature/study/src/main/java/com/gimpel/fari/feature/study/data/SherpaSupertonicSpeechSynthesizer.kt`
- Modify: `feature/study/build.gradle.kts`
- Modify: `app/build.gradle.kts`
- Modify: `gradle/libs.versions.toml`

**Interfaces:**
- Consumes: `SpeechSynthesizer`, `TtsAudioCache`, SDK `ModelManager`, and SDK `SpeechSynthesizer`.
- Produces: `KokoroSpeechSynthesizer(context: Context, audioCache: TtsAudioCache, workerDispatcher: CoroutineDispatcher, playbackDispatcher: CoroutineDispatcher): SpeechSynthesizer`.
- Produces: `KokoroVoice.forLanguage(languageCode: String): String` with the eight mappings in the global constraints.
- Produces: `TtsAudioCache.keyFor(text: String, languageCode: String, modelVersion: String, voice: String): String`.

- [x] **Step 1: Add the SDK dependency and API floor**

Add the `audio.soniqo:speech:0.0.28` catalog entry and use it from `:feature:study`. Set `minSdk = 26` in `app/build.gradle.kts` and `feature/study/build.gradle.kts`. Package only `arm64-v8a` and `x86_64`, the ABIs shipped by the SDK's native speech library.

- [x] **Step 2: Add the Kokoro voice map**

Implement `KokoroVoice.forLanguage` as one exhaustive mapping from supported language code to default voice. Reject unknown codes so malformed deck data cannot reach native synthesis.

- [x] **Step 3: Update the audio cache key inputs**

Replace the active cache key inputs with `voice`; retain text, language, and model version. Bump the key format version so old cache identities cannot collide. Update the still-active Supertonic call to encode its constant speaker, speed, and step values in one temporary voice key; Task 4 removes that caller. Use model version `kokoro-multi-lang-v1_0` at the Kokoro call site.

- [x] **Step 4: Adapt SDK PCM output to the existing playback path**

Create the SDK engine with `SpeechSynthesizerConfig(modelDir = ModelManager.ttsModelDir(context, TtsModel.KOKORO_SHORT_TURN, KokoroPack.MULTILINGUAL), ttsModel = TtsModel.KOKORO_SHORT_TURN)`. Require the SDK readiness API before construction. Run `synthesize(text, languageCode, voice)` on `workerDispatcher`, preserve the returned sample rate, and convert little-endian PCM16 bytes for the current mono `AudioTrack` path.

- [x] **Step 5: Preserve stop and release lifecycle behavior**

Keep the request-generation guard and active-playback tracking. `stop()` must invalidate pending output, call the SDK engine's `stop()`, and stop the active `AudioTrack`. Close the SDK engine only after active `speak` calls have exited.

- [x] **Step 6: Build the app**

Run: `./gradlew :feature:study:compileDebugKotlin`

Expected: `BUILD SUCCESSFUL`; the SDK API and catalog coordinate resolve. During this adapter-only slice, the app still has both native speech runtimes, which each package `libonnxruntime.so`; remove the Sherpa runtime in Task 4 before the full app packaging build.

- [x] **Step 7: Commit the synthesis adapter slice**

Commit the synthesis adapter together with Task 4 after removing the Sherpa runtime. An adapter-only app commit cannot be packaged while both SDKs ship the same native `libonnxruntime.so` file.

---

### Task 4: Replace Supertonic model management and wire Kokoro

**Files:**
- Create: `feature/study/src/main/java/com/gimpel/fari/feature/study/data/KokoroModelStore.kt`
- Create: `feature/study/src/main/java/com/gimpel/fari/feature/study/data/KokoroModelWork.kt`
- Create: `feature/study/src/main/java/com/gimpel/fari/feature/study/data/KokoroModelWorker.kt`
- Modify: `feature/study/src/main/java/com/gimpel/fari/feature/study/di/StudyModule.kt`
- Modify: `feature/study/src/main/java/com/gimpel/fari/feature/study/domain/StudyPorts.kt`
- Modify: `feature/study/src/main/java/com/gimpel/fari/feature/study/presentation/StudyViewModel.kt`
- Modify: `feature/study/src/main/java/com/gimpel/fari/feature/study/presentation/StudyScreen.kt`
- Modify: `feature/study/src/main/java/com/gimpel/fari/feature/study/data/TtsModelNotifications.kt`
- Modify: `feature/study/src/main/AndroidManifest.xml`
- Modify: `feature/study/build.gradle.kts`
- Modify: `gradle/libs.versions.toml`
- Delete: `feature/study/src/main/java/com/gimpel/fari/feature/study/data/SupertonicModelFiles.kt`
- Delete: `feature/study/src/main/java/com/gimpel/fari/feature/study/data/SupertonicModelStore.kt`
- Delete: `feature/study/src/main/java/com/gimpel/fari/feature/study/data/SupertonicModelWorkers.kt`
- Delete: `feature/study/src/main/java/com/gimpel/fari/feature/study/data/SupertonicWorkers.kt`
- Delete: `feature/study/src/main/java/com/gimpel/fari/feature/study/data/SherpaSupertonicSpeechSynthesizer.kt`
- Delete: `feature/study/src/main/assets/supertonic-3-license.txt`

**Interfaces:**
- Consumes: the SDK adapter and `TtsModelRepository` contract from Task 3.
- Produces: `KokoroModelStore(context: Context, ioDispatcher: CoroutineDispatcher): TtsModelRepository`.
- Produces: `InstallKokoroModelWork.enqueue(context: Context, existingWorkPolicy: ExistingWorkPolicy): Unit`.
- Produces: a one-stage `CoroutineWorker` that invokes `ModelManager.ensureTtsModels(context, TtsModel.KOKORO_SHORT_TURN, kokoroPack = KokoroPack.MULTILINGUAL, onProgress = ...)` and reports byte progress through `WorkInfo` and Fari notifications.

- [x] **Step 1: Add the TTS-only model worker and scheduler**

Use the SDK's `ModelManager.ensureTtsModels`; do not use its pipeline `ModelDownloadWorker`. Map `ModelManager.Progress.totalBytesDownloaded` and `.totalBytes` to WorkManager progress and the existing foreground notification. Propagate `CancellationException`, retry network `IOException`s, and expose other failures through output data and the existing result notification.

- [x] **Step 2: Map WorkManager and SDK readiness into model status**

Implement `KokoroModelStore` with the existing `TtsModelRepository.status` and `download()` contract. Readiness is true only when `ModelManager.areTtsModelsReady(context, TtsModel.KOKORO_SHORT_TURN, kokoroPack = KokoroPack.MULTILINGUAL)` is true. Map an active request to `Downloading`, failed work to `Failed`, and a successful but incomplete cache back to `Missing`.

- [x] **Step 3: Wire the Kokoro store and synthesizer in Koin**

Replace the Supertonic bindings in `StudyModule` with `KokoroModelStore` and `KokoroSpeechSynthesizer`. Keep `DownloadTtsModelUseCase`, `SpeakStudyTextUseCase`, and the domain interfaces unchanged.

- [x] **Step 4: Remove the extraction state and update study copy**

Remove `TtsModelStatus.Extracting` and its ViewModel guard/UI branch. Name Kokoro in the study setup title and unsupported-language error. Update model license attribution/link to the Kokoro Apache-2.0 model card.

- [x] **Step 5: Rename retry receiver and remove old engine assets**

Update the receiver declaration and notification retry action to `RetryKokoroModelReceiver`; change success copy to Kokoro. Remove the Supertonic downloader, extraction worker, store, synthesizer, and license. Remove the now-unused Sherpa ONNX and Apache Commons Compress catalog entries and study dependencies.

- [x] **Step 6: Build the app and inspect the final migration diff**

Run: `./gradlew :app:assembleDebug`

Expected: `BUILD SUCCESSFUL`; no Supertonic or Sherpa references remain in production source, model downloads are TTS-only, and no database file or schema version changed.

- [x] **Step 7: Commit the completed speech migration**

```bash
git add app/build.gradle.kts core/domain/src/main/kotlin/com/gimpel/fari/core/domain/model/SupportedSpeechLanguages.kt feature/deckimport/src/main/java/com/gimpel/fari/feature/deckimport/presentation/DeckImportScreen.kt feature/study gradle/libs.versions.toml
git commit -m "feat(study): replace Supertonic with Kokoro speech"
```
