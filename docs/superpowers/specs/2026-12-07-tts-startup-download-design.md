# TTS Startup Download Design

## Intent

Start installing the offline voice engine as soon as the app opens while keeping deck import usable and avoiding cellular data unless the user explicitly opts in.

## Goals and constraints

- Schedule the existing TTS install work at app startup with an unmetered network constraint. WorkManager keeps the request queued until an unmetered connection is available.
- Show one nonblocking TTS banner at the top of both empty and populated library states. While waiting, show “Offline voice engine required (400 MB)”, “Waiting for Wi-Fi to download.”, and a “Download over mobile data” action.
- Keep “Import Anki Deck” immediately below the banner and available while the engine is waiting or downloading.
- Allow the explicit mobile-data action, and existing user-initiated study setup, to enqueue work on any connected network.
- During active setup, show the progress banner's “Notify me when completed” permission action only on Android 13+ while notification permission is missing; older Android versions show the existing worker notification without a runtime prompt.
- Keep failure retries Wi-Fi-only unless the user chooses the explicit mobile-data action.
- On upgrade, replace any unfinished legacy download with no network constraint; do not let an old request bypass the new cellular opt-in.
- Keep the domain policy framework-free and translate it to WorkManager constraints in the TTS data layer.
- Do not change or migrate the database.

## Approaches

- **Selected — WorkManager network constraints:** enqueue unique startup work with `UNMETERED`; the banner can opt in by replacing it with work requiring `CONNECTED`. This persists the Wi-Fi wait and reuses the existing install pipeline.
- **Not selected — app connectivity callback:** wait in app code and start work on a network change. This adds lifecycle handling and does not persist the wait as naturally.

## Design

The app composition root starts the existing download use case after Koin initialization, using an unmetered-only policy and a non-destructive unique-work policy. The TTS domain adds a Wi-Fi-waiting status and a pure Kotlin download-network policy. The WorkManager repository maps those policies to `UNMETERED` and `CONNECTED` constraints and maps an enqueued unmetered request to the waiting status. Startup replaces an unfinished legacy download whose constraint is `NOT_REQUIRED`; it preserves work already constrained to unmetered or connected networks and does not replace a preparation stage.

The library feature renders the same progress/waiting/failure banner above both empty and populated content. During download or preparation, it matches the supplied layout with a progress header and a full-width “Notify me when completed” action. On Android 13+ the action requests `POST_NOTIFICATIONS` and disappears after permission is granted; on older Android versions it is hidden and the existing foreground notification is shown without a runtime prompt. Its mobile-data action requests the connected-network policy, while failure retry stays unmetered and offers a separate mobile-data action. Active work tags take precedence over the saved run ID when the repository selects the current WorkManager run. The startup flow does not request notification permission or block navigation. The import action appears directly after the banner on the empty state.

## Out of scope

Database changes, changing the model files, or changing the study flow beyond preserving its existing manual download action.
