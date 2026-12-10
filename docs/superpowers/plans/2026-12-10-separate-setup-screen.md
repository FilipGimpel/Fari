# Separate Setup Screen Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Give setup and library separate navigation entries and viewmodels while preserving existing behavior.

**Architecture:** Keep both destinations in the existing library feature and wire their viewmodels through app DI. Setup owns the initial model download and setup banner state; Library owns deck state and TTS banner state. AppNavigation handles startup routing and successful import navigation.

**Tech Stack:** Kotlin, Jetpack Compose, Navigation 3, Koin, coroutines/Flow.

**Spec:** `docs/superpowers/specs/2026-12-10-separate-setup-screen-design.md`

## Global Constraints
- No database schema changes or migration.
- Preserve import, scan, notification-permission, and TTS behavior.
- Screens obtain usecases through viewmodels, never Compose injection.

## Review Focus
- Existing decks route to Library after setup observes them.
- An empty fresh library stays on Setup until successful import.
- Canceling import returns to the prior destination.
- Model status and both download policies remain available on Setup and Library.
- Scanner back-stack guards work from both Library and Setup.

---

### Task 1: Move model ownership into viewmodels

**Files:**
- Modify `feature/library/src/main/java/com/gimpel/fari/feature/library/presentation/LibraryViewModel.kt`
- Create `feature/library/src/main/java/com/gimpel/fari/feature/library/presentation/SetupViewModel.kt`
- Modify `feature/library/src/test/java/com/gimpel/fari/feature/library/presentation/LibraryViewModelTest.kt`
- Modify `app/src/main/java/com/gimpel/fari/core/di/AppModules.kt`
- Modify `app/src/main/java/com/gimpel/fari/app/FariApplication.kt`

- [ ] Add observable TTS model state and download actions to both viewmodels.
- [ ] Move startup `UnmeteredOnly` scheduling to `SetupViewModel` and preserve cancellation/error handling.
- [ ] Register `SetupViewModel` in Koin and remove TTS download wiring from `FariApplication`.

### Task 2: Separate screens and navigation entries

**Files:**
- Rename `feature/library/src/main/java/com/gimpel/fari/feature/library/presentation/EmptyStateScreen.kt` to `SetupScreen.kt`
- Modify `feature/library/src/main/java/com/gimpel/fari/feature/library/presentation/LibraryScreen.kt`
- Modify `app/src/main/java/com/gimpel/fari/core/navigation/AppNavigation.kt`
- Modify `feature/deckimport/src/main/java/com/gimpel/fari/feature/deckimport/presentation/ImportViewModel.kt`
- Modify related navigation tests.

- [ ] Give Setup and Library separate route composables and keys.
- [ ] Remove the empty-state branch and direct TTS usecase/scope injection from `LibraryRoute`.
- [ ] Keep setup and imported-library TTS banner callbacks backed by their respective viewmodels.
- [ ] Route existing libraries and successful imports to Library while cancel returns to the prior entry.
- [ ] Preserve OCR push/pop guards for both Library and Setup.

### Task 3: Review changes
- [ ] Inspect the final diff for behavior and scope regressions.
- [ ] Run relevant Kotlin compile checks; do not alter database schemas or migrations.
