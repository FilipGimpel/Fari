# TTS Startup Download Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Begin installing the offline voice engine on unmetered network at app startup, and keep deck import available while the user waits or chooses mobile data.

**Architecture:** Keep WorkManager as the durable installer and express network choice as a pure Kotlin domain policy. Start the unmetered request from the app composition root; render the existing TTS status in one reusable library banner for both empty and populated states.

**Tech Stack:** Kotlin, Android WorkManager, Koin, Jetpack Compose, coroutines.

**Spec:** `docs/superpowers/specs/2026-12-07-tts-startup-download-design.md`

## Global Constraints

- Auto-download uses WorkManager `UNMETERED` constraints.
- Mobile-data download requires the explicit “Download over mobile data” action and uses a connected-network policy.
- Failure retry remains Wi-Fi-only; any cellular retry has an explicit “Download over mobile data” action.
- “Import Anki Deck” remains directly below the banner and available while setup is pending.
- No database changes or migrations.

## Review Focus

- Already-installed engine: startup does not download it again.
- Metered network at startup, including an old unconstrained queued download: no transfer until unmetered network or explicit opt-in.
- Mobile-data action while Wi-Fi work is queued: replace the restrictive request so the user’s choice takes effect.
- Repeated app launches or concurrent retries: unique work is preserved and status tracks the active WorkManager run.
- Empty library: banner is topmost, “Import Anki Deck” follows it, and import remains enabled.

---

### Task 1: Add download network policy to the TTS installer

**Files:**
- Create: `core/domain/src/main/kotlin/com/gimpel/fari/core/domain/model/TtsModelDownloadPolicy.kt`
- Modify: `core/domain/src/main/kotlin/com/gimpel/fari/core/domain/model/TtsModelStatus.kt`
- Modify: `core/domain/src/main/kotlin/com/gimpel/fari/core/domain/repository/TtsModelRepository.kt`
- Modify: `core/domain/src/main/kotlin/com/gimpel/fari/core/domain/usecase/TtsModelUseCases.kt`
- Modify: `feature/study/src/main/java/com/gimpel/fari/feature/study/data/KokoroModelWorkers.kt`
- Modify: `feature/study/src/main/java/com/gimpel/fari/feature/study/data/KokoroModelStore.kt`
- Modify: `feature/study/src/main/java/com/gimpel/fari/feature/study/data/TtsModelNotifications.kt` (preserve its explicit Retry action)
- Modify: `feature/study/src/test/java/com/gimpel/fari/feature/study/presentation/StudyViewModelTest.kt` (update the repository fake to the new contract; add no tests)

**Interfaces:**
- Produce `TtsModelDownloadPolicy.UnmeteredOnly` and `TtsModelDownloadPolicy.AnyConnectedNetwork` in the pure Kotlin domain.
- Change the repository contract to `suspend fun download(policy: TtsModelDownloadPolicy)`.
- Keep `DownloadTtsModelUseCase.invoke(policy)` defaulting to `AnyConnectedNetwork` for explicit existing study-screen downloads.
- Add `TtsModelStatus.WaitingForWifi` for an enqueued unmetered request; map policies to WorkManager `UNMETERED` and `CONNECTED` constraints.
- Use `KEEP` for startup requests and `REPLACE` when the user explicitly opts into mobile data.
- On startup, replace an active legacy download with `NOT_REQUIRED` constraints using `UNMETERED`; leave active constrained work and preparation intact.
- Resolve the active run from unfinished WorkManager tags before falling back to the saved run ID.
- Keep `InstallKokoroModelWork.enqueue` synchronous for the notification `BroadcastReceiver`; its explicit Retry action uses `UnmeteredOnly` with `REPLACE`.

- [x] Implement the domain policy, status, and repository/use-case signatures; keep the existing study test fake aligned with the repository API.
- [x] Apply policy-derived constraints to the download request only; replace unfinished legacy `NOT_REQUIRED` downloads with unmetered work, preserve the synchronous Wi-Fi-only notification retry, and let explicit mobile-data opt-in replace work waiting for Wi-Fi.
- [x] Compile production and unit-test sources (without executing tests): `./gradlew :feature:study:compileDebugKotlin :feature:study:compileDebugUnitTestKotlin` (expected: `BUILD SUCCESSFUL`).
- [x] Commit as `feat: add TTS network-aware work scheduling`.

### Task 2: Start at app launch and show the shared library banner

**Files:**
- Modify: `app/src/main/java/com/gimpel/fari/app/FariApplication.kt`
- Modify: `feature/library/src/main/java/com/gimpel/fari/feature/library/presentation/LibraryScreen.kt`
- Modify: `feature/library/src/main/java/com/gimpel/fari/feature/library/presentation/EmptyStateScreen.kt`
- Create: `feature/library/src/main/java/com/gimpel/fari/feature/library/presentation/TtsModelProgressBanner.kt`

**Interfaces:**
- App startup invokes the existing download use case with `UnmeteredOnly` after Koin starts, using the existing application scope.
- `LibraryScreen` and `EmptyStateScreen` consume `TtsModelStatus` and the download/notification callbacks; both render the same banner, including the permission-gated notification action during active setup.
- The empty state import CTA is labeled “Import Anki Deck” and appears directly after the banner.

- [x] Start the idempotent unmetered download from `FariApplication` and remove the deck-dependent, notification-permission-gated auto-start from `LibraryRoute`.
- [x] Render waiting, progress, preparing, and failure states through the shared banner at the top of both library states; connect explicit mobile-data actions to `AnyConnectedNetwork`, failed setup retries to `UnmeteredOnly`, and the Android 13+ notification-permission action to the runtime prompt.
- [x] Compile affected modules: `./gradlew :app:compileDebugKotlin :feature:library:compileDebugKotlin :feature:study:compileDebugKotlin` (expected: `BUILD SUCCESSFUL`).
- [x] Commit as `feat: start TTS install after app launch`.

### Task 3: Review and open the requested PR

**Files:**
- Review all changes against this plan and the design note.

- [x] Confirm no database files or migration versions changed; inspect the final diff and `git status`.
- [x] Commit the feature on `codex/tts-download-on-startup`, push the branch, and open a PR targeting `main` with behavior and compile-check summary.
