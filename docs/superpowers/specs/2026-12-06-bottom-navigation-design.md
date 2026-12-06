# Bottom Navigation Design

## Intent
Add a persistent app-level way to move among Sessions, Library, and Settings, in that order. The existing Library screen remains the Library destination.

## Goals
- Show a Material 3 bottom navigation bar on the three top-level destinations, using the requested labels and order.
- Keep Library as the initial destination and retain its existing import, study, and scan flows as Library child routes.
- Add simple Sessions and Settings placeholder screens until those features have real content.
- Keep tab selection and Library navigation state in the app navigation layer.

## Non-goals and constraints
- Do not change database schema, migration history, or data behavior; a fresh user install is assumed.
- Do not create speculative feature modules or add business/domain logic for placeholders.
- Hide the bottom bar while a Library child flow (import, study, or scan) is open; show it on the three top-level destinations.

## Approaches
- **Navigation 3 with a back stack per tab (selected).** Keeps the existing Library routes together, preserves Library's state while users visit the other tabs, and keeps route assembly in the app layer.
- **A selected-tab state with one shared stack.** Requires less state, but tab changes can discard or mix nested Library routes.
- **A new module for each placeholder.** Creates clear future feature boundaries, but adds modules before either tab has feature behavior.

## Design
Use Navigation 3 for the app-level destinations and maintain a separate stack for each tab, with Library selected at launch. Use the existing Library route unchanged as the Library root. Sessions and Settings display a title and short empty-state message. Selecting a tab switches to its stack; the bottom bar appears only when that stack is at its root. Keep existing import, study, and OCR scan entries on the Library stack. Make no persistence or database changes.

## Implementation choices left to the builder
Use the existing Compose BOM and Navigation 3 setup in the app navigation composition root. Add direct app dependencies on Compose Material 3 and extended icons if needed. Keep placeholders as simple presentation content without feature modules or domain logic.
