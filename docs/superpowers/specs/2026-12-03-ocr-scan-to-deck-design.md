# OCR Scan to Deck Design

## Intent

Let a user capture a printed page from the library and turn its recognized sentences into a new deck, one sentence per card.

## Goals

- Add a `:feature:ocr` vertical feature module.
- Launch the Google ML Kit Document Scanner from a camera FloatingActionButton on both empty and populated library states.
- Show the scanner action only when the device reports at least 1.7 GB total RAM, and handle `MlKitException.UNSUPPORTED` if the scanner still rejects the device.
- Run bundled ML Kit Latin text recognition on the returned scanned page images and preserve page and reading order.
- Split recognized text into sentence cards and save a uniquely named deck through the existing `DeckRepository` and current SQLite schema.

## Non-goals

- No database migration or schema change.
- No translation, custom CameraX preview, gallery picker, PDF export, or OCR for non-Latin scripts.
- No changes to existing Anki file import behavior.

## Constraints

- Use `com.google.mlkit:text-recognition:16.0.1`.
- Use `com.google.android.gms:play-services-mlkit-document-scanner:16.0.0-beta1`.
- Device scanner minimum is 1.7 GB total RAM; unsupported errors must remain a runtime fallback.
- The document scanner provides its own capture/viewfinder and page review UI, so the app does not request camera permission.
- Each OCR card stores the sentence in the first field; the second field is empty because no translation is produced.

## Approaches

1. **Use ML Kit Document Scanner UI (chosen).** It uses the requested dependency, supplies capture and cropping, avoids app camera permission, and has the documented RAM guard. ML Kit Text Recognition then processes the returned JPEG pages.
2. **Build a custom CameraX preview.** This offers a tailored preview but adds a separate camera and permission flow and does not use the requested scanner UI. It is not selected because the requested SDK already supplies the required camera experience.

## Architecture and flow

- `:feature:ocr` owns sentence segmentation, OCR processing, import use case, scanner screen/route, and feature DI bindings. Domain logic stays framework-free; Android ML Kit and scanner calls stay in data/presentation adapters.
- `:feature:library` receives scan availability and a scan callback from the app composition root, and displays the camera FAB only when available.
- `:app` registers the OCR feature module, adds the OCR navigation destination, and checks RAM through the OCR feature's availability contract.
- On scan completion, process returned image URIs in order, recognize text, split on sentence-ending punctuation, trim and discard empty fragments, then create `ImportDeck` notes with `fields = listOf(sentence)`.
- Save using the existing repository. Generate a unique deck name from `Scanned sentences` and numeric suffixes so repeated scans do not replace an existing deck.
- Report scanner cancellation as a no-op, unsupported hardware with a clear unavailable message, other scanner/OCR failures with a retryable error, and empty recognition without saving a deck.

## Assumptions

- The scanner SDK's full-screen viewfinder and shutter satisfy the requested camera view.
- A scanned sentence is a single-sided card with an empty back. Language assignment is not part of this flow.
- The existing repository accepts one-field notes and no schema migration is required for a fresh-install database.
