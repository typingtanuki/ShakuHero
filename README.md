# ShakuHero

ShakuHero is a Kotlin Multiplatform shakuhachi practice app for Android and desktop (JVM). It provides microphone tuning, timed song practice with optional pitch matching, Challenge and Piece Learning modes, a progressive beginner course, local practice history and goals, and MIDI/audio/notation-string imports.

## Documentation

Documentation follows the [Diátaxis](https://diataxis.fr/) framework. Start at the [documentation index](docs/index.md), or browse its [tutorials](docs/index.md#tutorials), [how-to guides](docs/index.md#how-to-guides), [reference](docs/index.md#reference), [explanations](docs/index.md#explanation), and [investigations](docs/index.md#investigations). The [feature list](docs/explanation/feature-list.md) links to capability explanations, and the [ADR register](docs/reference/adr.md) records architecture decisions. See the [project roadmap](docs/ROADMAP.md) for tracked future work and [release notes](docs/RELEASE_NOTES.md) for shipped changes.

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
