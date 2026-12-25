# Monoblock — Minimalist Android Block Puzzle (Kotlin + Jetpack Compose)

A tactile, minimalist **8×8 block puzzle game for Android** built natively with **Kotlin, Jetpack Compose, and Material 3**, organized into a clean two-module Gradle project (`:app` and `:core:engine`) with procedural audio, haptic feedback, material-themed animations, local SQLite persistence, and a home-screen widget.

## Module Architecture
- **`:core:engine` (`core/engine/`):** Pure Kotlin game logic separated from Android UI dependencies:
  - `BitboardEngine.kt` — Fast 64-bit bitboard representation for 8×8 placement and line clearing.
  - `PieceCatalog.kt` — Piece shapes and spawn definitions.
  - `Xoshiro256StarStar.kt` — Deterministic PRNG for reproducible runs.
  - `ReplayCodec.kt` — Compact move replay encoding/decoding.
  - `BoardEngineTest.kt` — Unit tests verifying placement, clearing, and replay logic.
- **`:app` (`app/src/main/java/com/studio/monoblock/`):**
  - `feature/game/` — Jetpack Compose Canvas renderer (`GameBoardCanvas.kt`), UI (`GameScreen.kt`, `GameSheets.kt`), and MVVM state (`GameViewModel.kt`).
  - `core/materials/` — Custom clear animations (`MarbleFractureAnimator.kt`, `SlimeBiteAnimator.kt`, `WoolUnravelAnimator.kt`).
  - `core/audio/` — Synthesized sound effects (`ProceduralSoundSynth.kt`) and combo haptics (`ComboAudioHapticsEngine.kt`).
  - `core/data/` & `feature/widget/` — Local persistence (`MonoblockDatabase.kt`, `PreferencesRepository.kt`) and Android home-screen widget (`MonoblockWidgetProvider.kt`).

## Tech Stack
- **Language & Build:** Kotlin, Gradle Kotlin DSL (`*.gradle.kts`), JDK 17
- **Android SDK:** `minSdk 26`, `targetSdk 36`, `compileSdk 36`
- **UI & Components:** Jetpack Compose, Material 3, Custom Canvas, MVVM (`ViewModel`), SQLite, App Widgets, JUnit

## Build & Run
1. Open this folder in **Android Studio**.
2. Let Gradle sync (`local.properties` is generated automatically for your local SDK path).
3. Run the `:app` configuration on an Android device or emulator, or run `:core:engine:test` for unit tests.

## Author
**Esteban Garnica Mateus** — Physicist · Junior Data Analyst & Process Automation  
[Portfolio](https://estebangarnicamateus.github.io/) · [LinkedIn](https://www.linkedin.com/in/esteban-garnica-mateus/) · [GitHub](https://github.com/EstebanGarnicaMateus)
