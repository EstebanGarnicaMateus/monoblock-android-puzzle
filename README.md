# Monoblock — Minimalist Android Block Puzzle Game (Kotlin + Jetpack Compose)

A tactile, minimalist **8×8 block puzzle game for Android** built natively with **Kotlin, Jetpack Compose, and custom procedural graphics/audio**, featuring material-themed clear animations, haptic feedback, local persistence, and a home-screen widget.

## Key Engineering Highlights
- **Custom Jetpack Compose Canvas Engine (`feature/game/`):** Fluid drag-and-drop piece placement, snap preview, row/column clearing, and reactive state management (`GameViewModel.kt`, `GameBoardCanvas.kt`, `GameScreen.kt`).
- **Procedural Material Clear Animations (`core/materials/`):** Custom animators for marble fracture (`MarbleFractureAnimator.kt`), slime bite (`SlimeBiteAnimator.kt`), and wool unraveling (`WoolUnravelAnimator.kt`).
- **Procedural Audio & Haptics (`core/audio/`):** Real-time synthesized sound effects (`ProceduralSoundSynth.kt`) and combo-scaled haptic engine (`ComboAudioHapticsEngine.kt`) with zero bulky audio assets.
- **Local Persistence & Home Widget:** SQLite/database persistence (`MonoblockDatabase.kt`), preferences repository, and native Android widget (`MonoblockWidgetProvider.kt`).

## Tech Stack
- **Language:** Kotlin
- **UI & Architecture:** Jetpack Compose, Material 3, MVVM (`ViewModel`), Custom Canvas Rendering
- **Android Components:** Local SQLite persistence, App Widgets, Procedural Audio & Haptics, Gradle Kotlin DSL (`*.gradle.kts`)

## Build & Run
1. Open this folder in **Android Studio**.
2. Let Gradle sync (creates `local.properties` automatically for your Android SDK).
3. Run on a physical Android device or emulator.

## Author
**Esteban Garnica Mateus** — Physicist | Process Automation Specialist & Data Analyst  
[LinkedIn](https://www.linkedin.com/in/esteban-garnica-mateus/) · [GitHub](https://github.com/EstebanGarnicaMateus)
