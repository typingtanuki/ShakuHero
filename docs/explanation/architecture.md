# Technical Architecture

ShakuHero is built as a Kotlin Multiplatform (KMP) application, sharing most of its logic across Android and Desktop.

## System Overview

The application follows a standard MVVM (Model-View-ViewModel) pattern, with the UI layer built using Jetpack Compose (Multiplatform).

### Audio Pipeline

The core of ShakuHero is its real-time audio processing pipeline:

1.  **Capture**: The `AudioCapture` interface abstracts platform-specific APIs.
    *   **Android**: Uses `AudioRecord` for low-latency capture.
    *   **Desktop**: Uses `TargetDataLine` via the Java Sound API.
2.  **Pitch Detection**: Raw PCM samples are processed by `PitchDetector`. The current implementation uses an autocorrelation algorithm optimized for the frequency range of a Shakuhachi.
3.  **Mapping**: Detected frequencies are mapped to Shakuhachi notes using the `ShakuhachiPitchDatabase`. This mapping is dynamic based on the selected instrument length (e.g., 1.8 Shaku).

## Data Flow

### Tuner Mode
`AudioCapture` -> `PitchDetector` -> `TunerViewModel` -> `Compose UI`
*   Provides real-time feedback on pitch proximity.
*   The `TunerViewModel` manages the state of the scale and detected frequency.

### Hero Mode
`MidiParser` / `ShakuhachiSongDatabase` -> `HeroViewModel` -> `Compose UI`
*   **Playback**: `TonePlayer` generates synthetic guide tones.
*   **Practice**: Uses `AudioCapture` to advance the song only when the correct pitch is sustained by the player.

## Key Components

| Component | Responsibility |
| :--- | :--- |
| `MidiParser` | Processes MIDI files to extract notes and tempo. |
| `MidiShakuConverter` | Converts MIDI data into Shakuhachi-specific note sequences. |
| `ShakuhachiPitchDatabase` | Stores and computes frequencies for different lengths and registers. |
| `HeroViewModel` | Manages the practice session, including song progress and BPM. |
| `NoteFrequencyConverter` | Handles conversions between MIDI notes, Hz, and Western note names. |
| `SongNotationParser` | Parses Kinko-like notation strings into playable notes. |
