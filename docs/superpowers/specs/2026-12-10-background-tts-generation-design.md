# Background TTS Generation Design

## Intent

Generate and cache speech for imported decks automatically once the Kokoro voice model is installed. Keep generation durable in the background with WorkManager, show a foreground notification with the active deck and progress, and let people manage the queue from Library.

## Goals

- Queue imported decks automatically when the model is already ready.
- If imports happen before model setup finishes, begin their queued generation as soon as setup succeeds.
- Allow users to pause, resume, stop, remove, and manually prioritize generation.
- Show notification permission request, active generation, queue, partial results, completed decks, and decks without generated speech in Library.
- Reuse the same cached speech for playback and background generation.

## Non-goals

- Changing the speech model, its download flow, or study playback behavior.
- Migrating existing user databases; the implementation may assume a fresh install.
- Adding a new Gradle module.

## Constraints

- Android min SDK is 24. The app already uses WorkManager for model download and declares notification and data-sync foreground-service permissions. Generation will use WorkManager foreground execution with the media-processing service type for generated audio assets.
- The study feature owns the Kokoro runtime and current file-based audio cache.
- DeckRepository exposes imported decks to the app and returns study-ready text.
- The domain layer remains free of Android and WorkManager APIs.
- Persist queue metadata outside the existing deck database, so no database migration is needed.

## Approaches

1. **One WorkManager chain containing one request per deck (chosen).** This gives each deck a durable WorkInfo and supports sequential execution. Keep an ordered queue ledger so a manually requested deck can be promoted; rebuild the pending chain when the order changes, placing the active deck first so it resumes from cache before the promoted deck.
2. **One WorkManager worker drains a persisted queue.** This makes queue reordering and pause simple, but hides per-deck lifecycle in worker-owned logic and does not provide a WorkInfo per deck.
3. **In-process coroutine generation.** This is small, but generation can stop with the app process and cannot reliably own a foreground notification.

The first approach follows the requested per-deck WorkManager queue and keeps lifecycle observable per deck. Rebuilding the chain may restart the active worker; it resumes by checking the audio cache before generating each speech segment.

## Design

### Queue and audio generation

- Add a framework-free TtsGenerationRepository contract in the core domain for observing generation state and requesting, pausing, resuming, stopping, and removing deck generation.
- Implement queue orchestration and persistence in the study feature. Store deck order and user-controlled states in app preferences; WorkManager owns execution and progress while running.
- Keep one unique WorkManager chain with one request per deck. Queue changes cancel/rebuild the unfinished chain in the saved order. A manually requested deck is placed immediately after the active deck, ahead of other queued decks.
- Make the worker load a StudyDeck through DeckRepository, synthesize each non-empty supported-language side, and write through the existing TTS audio cache. Refactor synthesis so playback and generation share the same model, voice selection, text normalization, cache key, and cache writer; generation must not play audio.
- On restart, determine completed speech segments from the audio cache and skip them. A segment is one non-empty supported-language card side. Report progress by generated segments out of the deck's eligible segment count. Classify a deck as Partially ready if any segment is cached, including when only one side of a card is ready.
- After synthesis, verify that each segment was persisted to the audio cache before advancing progress. Retry a deck when storage does not retain the generated segment. Publish successful cache writes with their text and language so the queue can update only decks containing that segment without rereading the full cache.
- Pausing cancels the active work and preserves the deck in the active slot with a Resume action; its WorkManager foreground notification disappears. Stopping cancels the active deck and returns it to Not generated if it has no cached speech segments, or Partially ready otherwise. Removing a queued deck returns it to Not generated.
- Add import scheduling through a core-domain TtsGenerationRepository contract. ConfirmDeckImportUseCase calls it with the IDs of saved decks after import succeeds, without coupling the deckimport feature to the study feature. Reimported decks recalculate readiness from their current audio segments, so changed card text queues any missing speech. The study queue also observes model readiness and starts saved requests when the model becomes Ready.

### Foreground notification and permission

- Add a generation notification channel and a foreground notification showing the active deck name and generated-segment progress. Keep the existing data-sync foreground type for model download; use the media-processing type for generation.
- Keep notification permission optional for generation. On Android 13+, show a FilledTonalButton labeled “Notify me when updated” with NotificationsActive above the Library sections while permission is not granted. Request POST_NOTIFICATIONS on click and hide the button after grant. On older Android versions, do not show the button.

### Library presentation

Display these blocks from top to bottom:
1. Notification permission button when needed.
2. The active deck with progress and pause/stop actions.
3. “Up next” heading and queued decks, each with title, card count, overflow action, and close action.
4. “Partially ready” heading and decks with progress, play, and resume actions.
5. “Ready to listen” heading and completed decks with card count and play.
6. “Not generated” heading and visually subdued decks with card count and an enabled “Generate audio” action.

Play opens the existing study screen for the deck. A manual generate action queues that deck immediately after any active deck and before the rest of the queue. The Up next overflow menu provides “Move to top”; its trailing close action removes the deck from the queue. Keep the existing model download controls after these ordered sections.

## Open implementation decisions

- Use the existing app design system and Material icons; keep copy from the requested labels.
- Reuse existing study navigation for play actions.
- Preserve the existing import and model-download controls.
