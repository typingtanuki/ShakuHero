# ShakuHero

ShakuHero is a Kotlin Multiplatform shakuhachi tuner and practice app for Android and desktop (JVM). It provides a microphone-based tuner, timed song playback with optional pitch matching, a challenge mode, and MIDI/audio/notation-string imports.

## Documentation

Documentation follows the [Diátaxis](https://diataxis.fr/) framework. Start at the [documentation index](docs/index.md) for tutorials, how-to guides, references, and explanations. See the [project roadmap](docs/ROADMAP.md) for tracked future work and [release notes](docs/RELEASE_NOTES.md) for shipped changes.

## Build and run

Prerequisites: JDK 25 and Android SDK tooling for Android builds.

```bash
# Desktop
./gradlew :composeApp:run

# Android (device/emulator configured)
./gradlew :androidApp:installDebug

# Build all configured targets
./gradlew assemble
```

Shared tests and style checks:

```bash
./gradlew :composeApp:desktopTest --no-daemon --rerun
./gradlew ktlintCheck
```
