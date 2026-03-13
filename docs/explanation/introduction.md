# Introduction to ShakuHero

ShakuHero is a comprehensive training application for Shakuhachi (Japanese bamboo flute) players, built using Kotlin Multiplatform. It helps players improve their pitch accuracy and learn songs through real-time feedback.

## Core Training Modes

### Tuner Mode
A real-time pitch detection and tuning assistant. It supports multiple Shakuhachi lengths and registers (Otsu, Kan, Dai Kan), providing immediate visual feedback on pitch accuracy.

### Hero Mode
An interactive song player that guides users through songs note-by-note. It uses the microphone to detect if the correct pitch is being played before advancing, allowing players to focus on accuracy without the pressure of timing (unless timing features are enabled).

## Key Features
* **Multi-Length Support**: Calibrated for Shakuhachi from 1.3 to 2.8 Shaku.
* **Notation Support**: Displays songs using both **Kinko-like** (traditional) and **Western-like** notation styles.
* **MIDI Integration**: Import and practice with any standard MIDI file.
* **Multi-Platform**: Consistent experience across Android and Desktop.

## Technical Goals
The project serves as a demonstration of high-performance audio processing in a shared Kotlin codebase, utilizing autocorrelation for pitch detection and platform-specific audio APIs for low latency.
