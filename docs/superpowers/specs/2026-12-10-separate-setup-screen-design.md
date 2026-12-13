# Separate Setup Screen Design

## Intent
Make first-run setup and the saved-deck library separate navigation destinations while preserving import, scan, notification-permission, and TTS model behavior.

## Goals and constraints
- Rename `EmptyStateScreen` to `SetupScreen` and give setup its own `SetupViewModel`.
- Keep `LibraryScreen` responsible for saved decks and give it model-status/download coordination through `LibraryViewModel`.
- Move the initial unmetered TTS model download from `FariApplication` to `SetupViewModel`.
- Start in setup, route existing libraries to Library after initial observation, and route to Library after a successful import.
- Do not change the database schema or add a migration; assume fresh installs for schema compatibility.

## Approaches
- **Separate navigation entries and feature viewmodels (selected):** Register Setup and Library separately; each viewmodel owns its destination's TTS state/actions. This matches the requested ownership and preserves both banners.
- **Keep an empty-library branch in LibraryScreen:** Less navigation work, but it does not separate destinations.
- **Use one shared screen/viewmodel for both routes:** Less repeated TTS wiring, but weakens the requested separation and couples setup to library state.

## Implementation choices
- Setup is the initial Library-stack destination. `SetupViewModel` observes saved decks and requests the initial unmetered model download; existing users route to Library when their decks are observed.
- A successful import returns directly to Library. Canceling import returns to the destination that opened it.
- Both screens continue to show their existing TTS progress banner and notification-permission action.
- No database changes are part of this refactor.

## Anti-goals
- Changing import, scan, download-policy, notification-permission, or library behavior.
- Database migration or data-model changes.
