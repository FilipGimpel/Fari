# OCR Scan to Deck Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add an optional library scan action that turns a captured page into a new deck with one OCR sentence per card.

**Architecture:** Add `:feature:ocr` as a vertical feature. Its pure Kotlin domain layer segments text and imports plain-text notes through `DeckRepository.saveNewDeck`; Android adapters use ML Kit OCR and the Google scanner. The app composition root supplies scanner availability and navigation to the library feature.

**Tech Stack:** Kotlin, Android, Jetpack Compose, Koin, ML Kit Text Recognition, ML Kit Document Scanner, existing SQLite deck schema.

**Spec:** `docs/superpowers/specs/2026-12-03-ocr-scan-to-deck-design.md`

## Global Constraints

- Use `com.google.mlkit:text-recognition:16.0.1`.
- Use `com.google.android.gms:play-services-mlkit-document-scanner:16.0.0-beta1`.
- Show the scanner action only at or above 1.7 GB total device RAM; handle `MlKitException.UNSUPPORTED` at launch.
- Each sentence is the first field of a plain-text note and the second field is empty. Preserve literal text through study rendering.
- Do not change the database schema or existing Anki import flow.
- Disable gallery import and request JPEG only from the scanner.

## Review Focus

- RAM immediately below and at the threshold: the camera action must be hidden below and shown at/above it (Task 2 tests).
- Scanner returns `UNSUPPORTED` after passing the RAM check: present a recoverable message without crashing or importing (Task 3 tests).
- User cancels capture: do not run OCR or save a deck (Task 3 tests).
- OCR returns blank text: do not save an empty deck (Task 1 tests).
- Any page recognition fails: do not save a partial deck; surface a retryable error (Task 3 tests).

## File Structure

- `settings.gradle.kts`: include `:feature:ocr`.
- `gradle/libs.versions.toml`: declare the two requested ML Kit coordinates.
- `feature/ocr/build.gradle.kts`: Android Compose module and feature dependencies.
- `feature/ocr/src/main/java/com/gimpel/fari/feature/ocr/domain/ScannedPageTextRecognizer.kt`: framework-free OCR port.
- `feature/ocr/src/main/java/com/gimpel/fari/feature/ocr/domain/SentenceSegmenter.kt`: sentence boundary logic.
- `feature/ocr/src/main/java/com/gimpel/fari/feature/ocr/domain/ImportScannedPagesUseCase.kt`: recognize pages, reject empty results, and send plain-text notes to `DeckRepository.saveNewDeck`.
- `feature/ocr/src/main/java/com/gimpel/fari/feature/ocr/data/MlKitScannedPageTextRecognizer.kt`: sequential ML Kit processing of scanner page URIs.
- `feature/ocr/src/main/java/com/gimpel/fari/feature/ocr/OcrScannerAvailability.kt`: expose the RAM threshold and Android support check to `:app`.
- `feature/ocr/src/main/java/com/gimpel/fari/feature/ocr/presentation/OcrViewModel.kt`: processing state, import orchestration, and user-facing failures.
- `feature/ocr/src/main/java/com/gimpel/fari/feature/ocr/presentation/OcrRoute.kt`: launch the scanner activity result, pass JPEG page URIs to the view model, and display processing/error state.
- `feature/ocr/src/main/java/com/gimpel/fari/feature/ocr/di/OcrModule.kt`: feature Koin bindings.
- `feature/ocr/src/test/java/com/gimpel/fari/feature/ocr/domain/SentenceSegmenterTest.kt`: sentence-boundary behavior.
- `feature/ocr/src/test/java/com/gimpel/fari/feature/ocr/domain/ImportScannedPagesUseCaseTest.kt`: empty text, note creation, and unique naming.
- `feature/ocr/src/test/java/com/gimpel/fari/feature/ocr/OcrScannerAvailabilityTest.kt`: RAM boundary behavior.
- `feature/ocr/src/test/java/com/gimpel/fari/feature/ocr/presentation/OcrViewModelTest.kt`: cancellation and failure behavior.
- `feature/library/src/main/java/com/gimpel/fari/feature/library/presentation/LibraryScreen.kt`: add the conditional camera FAB callback to populated library.
- `feature/library/src/main/java/com/gimpel/fari/feature/library/presentation/EmptyStateScreen.kt`: add the same conditional camera FAB for an empty library.
- `app/build.gradle.kts`, `app/src/main/java/com/gimpel/fari/core/di/AppModules.kt`, `app/src/main/java/com/gimpel/fari/core/navigation/AppNavigation.kt`: register, provide availability, and navigate to OCR.

## Tasks

### Task 1: Sentence segmentation and deck import domain

**Files:**
- Create the domain files and tests listed above.
- Add the OCR module in `settings.gradle.kts` and create `feature/ocr/build.gradle.kts`.
- Declare the exact two ML Kit coordinates above in `gradle/libs.versions.toml`. Task 2 consumes those aliases.
- Extend the existing core domain and SQLite data code for new-deck creation and plain-text study fields.

**Interfaces:**
- `fun interface ScannedPageTextRecognizer { suspend fun recognize(imageLocations: List<String>): String }`
- `class SentenceSegmenter { fun split(text: String): List<String> }`
- `sealed interface ScannedTextImportResult { data object NoSentences; data class Imported(val deckName: String, val sentenceCount: Int) }`
- `class ImportScannedPagesUseCase(recognizer: ScannedPageTextRecognizer, repository: DeckRepository, segmenter: SentenceSegmenter) { suspend operator fun invoke(imageLocations: List<String>): ScannedTextImportResult }`
- `DeckRepository.saveNewDeck(deck: ImportDeck): String` chooses the first available name and inserts the deck and cards in one SQLite transaction. The base name is `Scanned sentences`. Suffixes start at ` (2)`.
- Mark scanned notes with `ImportNote.isPlainText`. Store the marker in the existing `note_type` column so study preserves the original fields.
- Recognize all supplied page locations before saving; do not persist a partial deck if recognition fails.

- [x] Write `SentenceSegmenterTest` cases for sentence punctuation, trimming, punctuationless text, and empty text; run them and confirm the missing class causes failure.
- [x] Implement segmentation in `SentenceSegmenter.kt`; run the focused test and confirm it passes.
- [x] Test one-field plain-text notes, blank output, and the name returned by `saveNewDeck`. Verify SQLite uses the first free suffix and retains existing decks after cancellation. Verify that study preserves HTML-like text and literal sound references for plain-text cards.
- [x] Implement `ImportScannedPagesUseCase`; run focused domain tests and confirm they pass.
- [x] Commit this slice as `feat(ocr): add sentence deck import domain`.

### Task 2: ML Kit adapters and scanner availability

**Files:**
- Create `MlKitScannedPageTextRecognizer.kt` and `OcrScannerAvailability.kt`.
- Modify `feature/ocr/build.gradle.kts` to consume the two ML Kit catalog aliases declared in Task 1.
- Create `OcrScannerAvailabilityTest.kt`.

**Interfaces:**
- `const val MINIMUM_SCANNER_RAM_BYTES = 1_700_000_000L`
- `fun isScannerSupportedByRam(totalRamBytes: Long): Boolean`
- `fun isOcrScannerAvailable(context: Context): Boolean`
- OCR adapter processes page URIs in order with one recognizer instance and returns combined recognized text.
- URI opening/decoding runs on an injected I/O dispatcher so a main-thread caller cannot block the UI.

- [x] Write threshold tests for `1_699_999_999L` and `1_700_000_000L`; confirm they fail before implementation.
- [x] Implement the pure threshold check and Android `ActivityManager.MemoryInfo` adapter; confirm the threshold tests pass.
- [x] Implement sequential JPEG URI recognition with `InputImage.fromFilePath` and `TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)`.
- [x] Keep synchronous URI loading/decoding off the caller's main dispatcher; inject the app I/O dispatcher when wiring the recognizer in Task 3.
- [x] Confirm the OCR module resolves the requested Gradle coordinates.
- [x] Commit this slice as `feat(ocr): add scanner and text recognition adapters`.

### Task 3: Scanner route and OCR processing state

**Files:**
- Create `OcrViewModel.kt`, `OcrRoute.kt`, `OcrModule.kt`, and `OcrViewModelTest.kt`.
- Modify `feature/ocr/build.gradle.kts` for activity result, Koin, and coroutine task dependencies as needed.

**Interfaces:**
- `OcrViewModel` accepts captured page URI strings, scanner cancellation, and scanner failures.
- Route scanner options: gallery disabled, page limit 1, JPEG result only, `SCANNER_MODE_BASE`.
- Cancellation returns to the library without invoking OCR.
- Empty recognition and errors remain visible with a back/retry action; successful import returns to the library.
- Keep scanner launch requests in replayable state until the activity-result launcher accepts them; resume preparation after route recreation and ignore stale request IDs after Back.
- Treat `EXTRA_SEND_INTENT_EXCEPTION` as a recoverable launch failure even when Activity Result reports `RESULT_CANCELED`.

- [x] Write view-model tests proving cancellation does not import, scanner/OCR errors do not save partial decks, and empty recognition shows a useful message; confirm failures before implementation.
- [x] Implement view-model state and actions around `ImportScannedPagesUseCase`; confirm focused tests pass.
- [x] Implement the activity-result scanner launcher and processing/error screen; map `MlKitException.UNSUPPORTED` to an unavailable-device message.
- [x] Register scanner, recognizer, use case, and view model in `OcrModule`.
- [x] Commit this slice as `feat(ocr): add document scanner flow` (`13f553b`).

### Task 4: Library FAB and app wiring

**Files:**
- Modify both library presentation files, `app/build.gradle.kts`, `AppModules.kt`, and `AppNavigation.kt`.

**Interfaces:**
- `LibraryRoute` and `LibraryScreen` receive `scannerAvailable: Boolean` and `onScan: () -> Unit`.
- A camera FAB appears in empty and populated library states only when `scannerAvailable` is true.
- The app pushes an OCR route after the FAB tap; completing/cancelling returns to the library.
- FABs respect Android navigation-bar insets, and the navigation stack guards repeated scan taps and only pops an OCR route at the top.

- [x] Implement the conditional FAB callback in both library states.
- [x] Add OCR feature dependency, Koin module, RAM availability check, and navigation key in the app composition root.
- [x] Build `:app:assembleDebug` to verify module boundaries, scanner API signatures, and app wiring.
- [x] Review the diff for unwanted database or Anki import changes, then commit as `feat(ocr): add library scan entry point` (`c42bbd8`).

### Task 5: Final verification and pull request

- [x] Run the focused OCR unit tests and the existing relevant feature tests.
- [x] Run `:app:assembleDebug` and inspect the complete diff and Git status.
- [x] Push the feature branch and open [PR #4](https://github.com/FilipGimpel/Fari/pull/4) targeting `main` with the design, behavior, device requirement, and verification summary.

## Execution Notes

The scan UI is supplied by Google Play services; no camera permission is added to the app manifest. OCR is limited to the requested Latin recognition dependency. The database continues to use its existing `fields_json` representation, so no migration is introduced.
