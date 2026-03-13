# ShakuHero

Multiplatform Shakuhachi training application.

## Features

*   **Tuner Mode**: Real-time pitch detection with Shakuhachi-specific labels and visual feedback.
*   **Hero Mode**: Interactive song practice. Supports traditional notation and MIDI files.
*   **Multi-Platform**: Runs on Android and Desktop (JVM).

## Documentation (Diataxis)

Our documentation is organized following the [Diataxis](https://diataxis.fr/) framework:

### [Tutorials](docs/tutorials/)
*   [Getting Started](docs/tutorials/getting-started.md): Your first steps with ShakuHero.

### [How-to Guides](docs/how-to/)
*   [Importing MIDI Songs](docs/how-to/import-midi-songs.md): How to use your own music files.
*   [Advanced Practice Features](docs/how-to/use-advanced-practice-features.md): Difficulty filters and timing support.

### [Reference](docs/reference/)
*   [Pitch Guide](docs/reference/pitch-guide.md): Frequencies and notation mapping.
*   [UI Reference](docs/reference/ui-reference.md): Detailed layout descriptions.
*   [Shakuhachi Notation](docs/reference/shakuhachi-notation.md): Kinko-like and Western-like notation styles.
*   [MIDI Technical Reference](docs/reference/midi-technical-details.md): MIDI message handling and conversion logic.
*   [Note Frequency Converter](docs/reference/note-frequency-converter.md): Technical documentation for the frequency utility.

### [Explanation](docs/explanation/)
*   [Introduction](docs/explanation/introduction.md): High-level overview of the project.
*   [Architecture](docs/explanation/architecture.md): Technical details of the audio pipeline.
*   [Playback Logic](docs/explanation/playback-logic.md): Internal state machine for Hero Mode.

## Getting Started for Developers

### Prerequisites
*   Android Studio / IntelliJ IDEA
*   JDK 17+

### Build & Run
*   **Android**: `./gradlew :composeApp:installDebug`
*   **Desktop**: `./gradlew :composeApp:run`
