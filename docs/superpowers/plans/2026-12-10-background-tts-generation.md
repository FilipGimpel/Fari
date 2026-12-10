# Background TTS Generation Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox syntax for tracking.

**Goal:** Automatically generate and cache speech for imported decks in a durable WorkManager queue, with generation controls and progress in Library.

**Architecture:** Keep queue contracts and state in core/domain. The study feature implements a persisted queue ledger, WorkManager deck workers, cache-aware synthesis, and foreground notifications. The import use case schedules saved deck IDs through the domain contract; the library view model observes queue state and exposes user controls.

**Tech Stack:** Kotlin, Android, Jetpack Compose Material 3, WorkManager 2.11.0, coroutines and Flow, SharedPreferences, Sherpa ONNX, Koin.

**Spec:** docs/superpowers/specs/2026-12-10-background-tts-generation-design.md

## Global Constraints

- Android min SDK is 24.
- The app already uses WorkManager for model download and declares notification and data-sync foreground-service permissions. Generation will use WorkManager foreground execution with the media-processing service type for generated audio assets.
- The study feature owns the Kokoro runtime and current file-based audio cache.
- DeckRepository exposes imported decks to the app and returns study-ready text.
- The domain layer remains free of Android and WorkManager APIs.
- Persist queue metadata outside the existing deck database, so no database migration is needed.

## Review Focus

- Import while the model is missing: queue the saved deck and start when the model becomes Ready. Test in Task 1 with `queues saved deck ids after successful import` and Task 3 with `queues imported decks until the model is ready`.
- Only one side of a card is cached: report the deck as Partially ready and resume the missing segment. Test in Task 2 with `generates missing sides and counts cached sides as progress`, and Task 3 with `stop classifies any cached segment as partial`.
- Cache write failures: do not advance progress unless the cache contains the generated segment; retry through WorkManager. Test in Task 2 with `fails when generated speech is not saved to cache`.
- Playback updates cache readiness: update only decks containing the cached text/language pair, without rescanning the cache, and do not overcount duplicate events. Test in Task 3 with `refreshes library readiness when playback adds cached audio`.
- Manual priority while another deck is active: keep the current deck first and place the selected deck before other queued decks after rebuilding the chain. Test in Task 3 with `promotes requested deck behind the active deck`.
- Reimporting a deck with changed text: recompute ready and partial state against its current cache keys, then generate missing segments. Test in Task 3 with `reimport recalculates generation progress from current audio`.
- Pause and stop: pause hides foreground work while preserving progress; stop returns to Not generated only when no segment was generated. Test in Task 3 with `pause preserves active deck for resume`, `stop returns not generated with no cached audio`, and `stop returns partial if any audio is cached`.
- Notification permission: show the request on Android 13+ until granted and omit it on older Android. Test in Task 4 with `notification request visibility follows sdk and grant state`.

---

### Task 1: Domain queue contract and import scheduling

**Files:**
- Create: `core/domain/src/main/kotlin/com/gimpel/fari/core/domain/model/TtsGenerationModels.kt`
- Create: `core/domain/src/main/kotlin/com/gimpel/fari/core/domain/repository/TtsGenerationRepository.kt`
- Modify: `feature/deckimport/src/main/java/com/gimpel/fari/feature/deckimport/domain/ConfirmDeckImportUseCase.kt`
- Test: `feature/deckimport/src/test/java/com/gimpel/fari/feature/deckimport/domain/ConfirmDeckImportTest.kt`
- Test: `feature/deckimport/src/test/java/com/gimpel/fari/feature/deckimport/presentation/ImportViewModelTest.kt`

**Interfaces:**
- Produce `TtsGenerationStatus` values `NOT_GENERATED`, `QUEUED`, `GENERATING`, `PAUSED`, `PARTIALLY_READY`, and `READY`.
- Produce `TtsGenerationItemState(deckId: Long, status: TtsGenerationStatus, completedSegments: Int, totalSegments: Int)` and `TtsGenerationQueueState(active: TtsGenerationItemState?, upNext: List<TtsGenerationItemState>, partiallyReady: List<TtsGenerationItemState>, ready: List<TtsGenerationItemState>)`.
- Produce `TtsGenerationRepository.queueState: StateFlow<TtsGenerationQueueState>` and suspend operations `enqueueImportedDecks(deckIds: List<Long>)`, `enqueueDeck(deckId: Long)`, `removeFromQueue(deckId: Long)`, `pause()`, `stop()`, and `resume(deckId: Long)`.
- `ConfirmDeckImportUseCase` saves the selected decks, reads the saved library IDs, and calls `enqueueImportedDecks` only after a successful save.
- Match saved IDs to selected deck names so imports schedule only their newly saved or updated decks; reimports preserve stable database IDs.

- [x] **Step 1: Write the failing import scheduling test** named `queues saved deck ids after successful import`; assert that the imported deck IDs are passed to the generation repository after saving.
- [x] **Step 2: Run the test to verify it fails** with the generation repository dependency or enqueue call missing.

Run: `./gradlew :feature:deckimport:testDebugUnitTest --tests com.gimpel.fari.feature.deckimport.domain.ConfirmDeckImportTest`
Expected: FAIL because import scheduling is not implemented.

- [x] **Step 3: Add the domain queue types and schedule saved deck IDs from the import use case.** Keep all contracts framework-free and update both import test fakes for the new dependency.
- [x] **Step 4: Run the import test to verify it passes.**

Run: `./gradlew :feature:deckimport:testDebugUnitTest --tests com.gimpel.fari.feature.deckimport.domain.ConfirmDeckImportTest`
Expected: PASS.

- [x] **Step 5: Commit** the domain contract and import hook with `feat: queue imported decks for speech generation`.

### Task 2: Cache-aware speech generation

**Files:**
- Create: `feature/study/src/main/java/com/gimpel/fari/feature/study/domain/SpeechAudioGenerator.kt`
- Create: `feature/study/src/main/java/com/gimpel/fari/feature/study/domain/GenerateStudyDeckAudioUseCase.kt`
- Modify: `feature/study/src/main/java/com/gimpel/fari/feature/study/data/SherpaKokoroSpeechSynthesizer.kt`
- Modify: `feature/study/src/main/java/com/gimpel/fari/feature/study/data/TtsAudioCache.kt`
- Modify: `feature/study/src/main/java/com/gimpel/fari/feature/study/di/StudyModule.kt`
- Test: `feature/study/src/test/java/com/gimpel/fari/feature/study/domain/GenerateStudyDeckAudioUseCaseTest.kt`

**Interfaces:**
- Produce suspend `SpeechAudioGenerator.hasAudio(text: String, languageCode: String): Boolean` and suspend `generate(text: String, languageCode: String)`.
- Produce `GenerateStudyDeckAudioUseCase(deckRepository: DeckRepository, audioGenerator: SpeechAudioGenerator)` with suspend `invoke(deckId: Long, onProgress: suspend (completedSegments: Int, totalSegments: Int) -> Unit)`.
- Count each non-empty supported-language front or back side as a segment. Count cached segments toward progress and synthesize only missing segments.
- Verify each generated segment is persisted before advancing progress; retry background generation when the audio cache does not retain it.

- [x] **Step 1: Write failing tests** named `generates missing sides and counts cached sides as progress`, `skips blank sides`, and `rejects a missing deck`.
- [x] **Step 2: Run the use-case tests to verify they fail** because the generator use case does not exist.

Run: `./gradlew :feature:study:testDebugUnitTest --tests com.gimpel.fari.feature.study.domain.GenerateStudyDeckAudioUseCaseTest`
Expected: FAIL because the generator use case is missing.

- [x] **Step 3: Extract cache-aware synthesis from playback and add the deck audio use case.** Both playback and generation must use the same voice, language normalization, cache key, model version, and cache writer; generation must not create an AudioTrack.
- [x] **Step 4: Run the use-case tests to verify they pass.**

Run: `./gradlew :feature:study:testDebugUnitTest --tests com.gimpel.fari.feature.study.domain.GenerateStudyDeckAudioUseCaseTest`
Expected: PASS.

- [x] **Step 5: Commit** with `feat: generate deck speech into the audio cache`.

### Task 3: Persistent queue and WorkManager workers

**Files:**
- Create: `feature/study/src/main/java/com/gimpel/fari/feature/study/data/TtsGenerationQueueStore.kt`
- Create: `feature/study/src/main/java/com/gimpel/fari/feature/study/data/TtsGenerationWork.kt`
- Create: `feature/study/src/main/java/com/gimpel/fari/feature/study/data/TtsDeckGenerationWorker.kt`
- Create: `feature/study/src/main/java/com/gimpel/fari/feature/study/data/TtsGenerationNotifications.kt`
- Create: `feature/study/src/main/java/com/gimpel/fari/feature/study/data/TtsGenerationRepositoryImpl.kt`
- Modify: `feature/study/src/main/java/com/gimpel/fari/feature/study/di/StudyModule.kt`
- Test: `feature/study/src/test/java/com/gimpel/fari/feature/study/data/TtsGenerationQueueTest.kt`

**Interfaces:**
- Implement `TtsGenerationRepository` with a preferences-backed ordered ledger and a unique WorkManager chain containing one worker request per deck.
- Observe `TtsModelRepository.status`; persist imported deck requests while the model is unavailable and enqueue them when status becomes Ready. Restore the persisted queue when the repository is created after process restart.
- Persist queue mutations before scheduling WorkManager requests. If WorkManager enqueueing fails, keep the ledger so initialization or the next model-status update can retry.
- For an imported or reimported deck, recompute segment progress against the current study deck and cache keys; preserve Ready only when every current segment is cached.
- Cache write events identify the speech text and language. Update progress only for decks containing the changed segment, deduplicate repeated events, and avoid rescanning the entire library cache for each write.
- Worker input carries a deck ID. Worker progress carries completed and total speech segments. Foreground notification content carries deck name and segment progress.
- Queue changes rebuild the chain in ledger order, keeping the active deck first and a manually requested deck immediately after it. Cache checks make a restarted active worker resume without re-synthesizing completed segments.
- Keep paused active work in the active slot with a Resume action and no foreground notification. Stopped work leaves the queue and is Partially ready if any segment is cached, otherwise Not generated.
- Calling `enqueueDeck` for an already queued deck moves it to the front of Up next; this powers the queued deck overflow menu's “Move to top” action.

- [x] **Step 1: Write failing queue tests** named `promotes requested deck behind the active deck`, `pause preserves active deck for resume`, `stop returns not generated with no cached audio`, `stop returns partial if any audio is cached`, `remove queued deck returns it to not generated`, `queues imported decks until the model is ready`, `restores queued requests after process restart`, and `reimport recalculates generation progress from current audio`.
- [x] **Step 2: Run the queue tests to verify they fail** because queue operations and state transitions are not implemented.

Run: `./gradlew :feature:study:testDebugUnitTest --tests com.gimpel.fari.feature.study.data.TtsGenerationQueueTest`
Expected: FAIL because queue persistence and operations are missing.

- [x] **Step 3: Implement the queue store, WorkManager chain scheduler, deck worker, progress notification, and repository adapter.** Use `setProgress` and `setForeground`; use `FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING` for generation and leave the existing model download notification behavior intact.
- [x] **Step 4: Run the queue tests to verify they pass.**

Run: `./gradlew :feature:study:testDebugUnitTest --tests com.gimpel.fari.feature.study.data.TtsGenerationQueueTest`
Expected: PASS.

- [x] **Step 5: Commit** with `feat: generate speech in a persistent work queue`.

### Task 4: Library state and queue controls

**Files:**
- Modify: `feature/library/src/main/java/com/gimpel/fari/feature/library/presentation/LibraryViewModel.kt`
- Modify: `feature/library/src/main/java/com/gimpel/fari/feature/library/presentation/LibraryScreen.kt`
- Modify: `feature/library/src/main/java/com/gimpel/fari/feature/library/presentation/EmptyStateScreen.kt`
- Modify: `feature/library/src/main/java/com/gimpel/fari/feature/library/presentation/TtsModelProgressBanner.kt`
- Test: `feature/library/src/test/java/com/gimpel/fari/feature/library/presentation/LibraryViewModelTest.kt`
- Test: `feature/library/src/test/java/com/gimpel/fari/feature/library/presentation/NotificationPermissionVisibilityTest.kt`

**Interfaces:**
- Add queue state to `LibraryUiState` and actions for generate, remove queued, pause, stop, and resume.
- Render the notification button first, then active, Up next, Partially ready, Ready to listen, and Not generated sections in that order. Keep current model download controls after those sections.
- Play delegates to the existing `onDeckClick(deckId)` navigation callback. Generate and resume delegate to the queue repository.
- The Up next overflow menu includes “Move to top”; the trailing close button removes that deck from generation.

- [x] **Step 1: Write failing view-model tests** named `shows queue sections in repository state` and `forwards generation controls to the repository`; write `notification request visibility follows sdk and grant state` for Android version and permission combinations.
- [x] **Step 2: Run the library tests to verify they fail** because queue state, actions, and permission visibility are not implemented.

Run: `./gradlew :feature:library:test`
Expected: FAIL because queue UI state and permission visibility are missing.

- [x] **Step 3: Combine deck and queue flows in the view model and build the requested ordered sections and actions.** Preserve existing deck settings, import, scanner, and model download interactions.
- [x] **Step 4: Run the library tests to verify they pass.**

Run: `./gradlew :feature:library:test`
Expected: PASS.

- [x] **Step 5: Commit** with `feat: manage generated audio from the library`.

### Task 5: App wiring, Android permissions, and end-to-end verification

**Files:**
- Modify: `app/src/main/java/com/gimpel/fari/core/di/AppModules.kt`
- Modify: `app/src/main/java/com/gimpel/fari/app/FariApplication.kt`
- Modify: `app/src/main/AndroidManifest.xml`
- Create: `feature/study/src/main/java/com/gimpel/fari/feature/study/data/TtsGenerationWorkerFactory.kt`

**Interfaces:**
- Bind `TtsGenerationRepository` once in Koin and resolve it at application startup so saved queue state is observed after process restart.
- Keep import scheduling through `ConfirmDeckImportUseCase` and the domain interface; the study repository schedules requests when model status becomes Ready.
- Configure WorkManager with a Koin-backed factory for the generation worker. Declare `FOREGROUND_SERVICE_MEDIA_PROCESSING` and merge `dataSync|mediaProcessing` onto `SystemForegroundService`.
- On Android 13+, request `POST_NOTIFICATIONS` from the “Notify me when updated” button and hide it after grant. Never block generation on that permission.

- [x] **Step 1: Extend DI, WorkManager configuration, and merged manifest declarations** for the generation worker and media-processing service type.
- [x] **Step 2: Run compile checks for the app and study modules to verify the factory and manifest wiring.**

Run: `./gradlew :app:assembleDebug :feature:study:compileDebugKotlin`
Expected: PASS with WorkManager factory and manifest configuration compiling.

- [x] **Step 3: Wire the generation repository and worker factory into Koin and application startup.**
- [x] **Step 4: Run module tests and the full Gradle test suite.**

Run: `./gradlew :core:domain:test :feature:study:test :feature:deckimport:test :feature:library:test :app:test`
Expected: PASS with all changed modules compiling and tests green.

- [x] **Step 5: Commit** with `feat: wire automatic speech generation into the app`.

### Task 6: Review, push, and open the PR

**Files:**
- Review: all changed files in this branch.

- [x] **Step 1: Inspect the complete diff** for every design requirement, no database schema change, and no unrelated edits.
- [x] **Step 2: Run final verification** with `./gradlew :core:domain:test :core:data:test :feature:deckimport:test :feature:study:test :feature:library:test :feature:ocr:test :app:test` and inspect `git diff --check`.
- [x] **Step 3: Push** `codex/background-tts-generation` to origin.
- [x] **Step 4: Open a pull request** from `codex/background-tts-generation` targeting `main` and include summary and verification results.
