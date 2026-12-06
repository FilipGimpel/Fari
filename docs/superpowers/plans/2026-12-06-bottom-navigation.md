# Bottom Navigation Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add Sessions, Library, and Settings bottom tabs while retaining the existing Library flows.

**Architecture:** Keep top-level route coordination in the app navigation layer. Give each tab a Navigation 3 stack and its own decorated entries, display a Material 3 `NavigationBar` at tab roots, and show Sessions and Settings as small presentation placeholders.

**Tech Stack:** Kotlin, Jetpack Compose, Material 3, Navigation 3, kotlinx.serialization.

**Spec:** `docs/superpowers/specs/2026-12-06-bottom-navigation-design.md`

## Global Constraints

- Tab order and labels: `sessions`, `library`, `Settings`.
- Library remains the initial tab and keeps import, study, and OCR scan as child routes.
- Sessions and Settings are simple placeholders without speculative feature modules or domain logic.
- Hide the bottom bar inside Library child flows and show it on tab roots.
- Remove the empty Library screen’s legacy bottom row so only the app-level tab bar is shown.
- Make no database schema, migration, or persistence changes.

## Review Focus

- Restoring the selected tab and each Navigation 3 stack after activity recreation; use saveable Compose state, `rememberNavBackStack`, and one `rememberDecoratedNavEntries` group per tab.
- Switching away from a nested Library route and returning to it; preserve that route and show the bar only at the tab root.
- Pressing Back while a tab has child routes; pop the active tab stack only.
- Opening OCR; retain the existing Library-only push guard and keep OCR on the Library stack.
- System-bar insets around the root bar and existing child screens; consume root Scaffold padding so nested screens do not apply the same inset twice.

---

### Task 1: Add tab placeholders and navigation dependencies

**Files:**
- Create: `app/src/main/java/com/gimpel/fari/core/navigation/TabPlaceholderScreen.kt`
- Modify: `app/build.gradle.kts`

**Interfaces:**
- Produces `TabPlaceholderScreen(title: String, message: String)` for the two unfinished destinations.
- Adds direct app dependencies on Compose Material 3 and extended material icons.

- [x] Add app-level Compose Material 3 and extended-icons dependencies from the existing version catalog.
- [x] Implement a small themed placeholder that accepts a title and message, fills the available content area, and respects safe drawing insets.
- [x] Check the dependency and placeholder diff for scope: no feature module or business logic is introduced.

### Task 2: Add top-level tab stacks and bottom navigation

**Files:**
- Modify: `app/src/main/java/com/gimpel/fari/core/navigation/AppNavigation.kt`
- Modify: `feature/library/src/main/java/com/gimpel/fari/feature/library/presentation/EmptyStateScreen.kt`

**Interfaces:**
- Adds serializable `SessionsKey` and `SettingsKey` roots alongside `LibraryKey`.
- Adds an app tab model with labels in the exact requested order and selected Library at launch.
- Keeps `libraryBackStack` as the owner of `ImportKey`, `StudyKey`, and `OcrKey` routes.
- Produces a separate decorated entry list for each tab so its saveable state and ViewModels survive tab switches.

- [x] Create saveable Navigation 3 stacks for Sessions, Library, and Settings, and a saveable selected-tab value defaulting to Library.
- [x] Route Sessions and Settings roots to their placeholders, and leave the existing Library child routes on `libraryBackStack`.
- [x] Add a Material 3 `NavigationBar` with the exact labels and order. Switch stacks on tab selection, show the bar only when the active stack is at its root, and handle Back against the active stack.
- [x] Keep OCR routing guards tied to the Library stack and retain existing import and study callbacks.
- [x] Create separate `rememberDecoratedNavEntries` groups with separate saveable-state and ViewModel decorators for all three tab stacks, and pass the selected group to `NavDisplay(entries = ...)`.
- [x] Remove the legacy empty-state bottom row and its disabled/no-op navigation callbacks, retaining the Library content and import/scan actions.
- [x] Run `./gradlew :app:compileDebugKotlin` and inspect `git diff --check`; confirm no database or migration files changed.

### Task 3: Commit the complete change

**Files:**
- Include app navigation, app dependencies, tab placeholders, the empty Library screen, design, and plan.

- [x] Stage the initial feature changes and ignored Superpowers design/plan docs explicitly.
- [x] Commit the initial implementation as `feat: add bottom tab navigation`.
- [x] Commit the reviewed fixes as `fix: preserve tab state and remove duplicate navigation`.
