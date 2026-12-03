# ShakuHero

ShakuHero is a Kotlin Multiplatform shakuhachi practice app for Android and desktop (JVM). It provides microphone tuning, timed song practice with optional pitch matching, Challenge and Piece Learning modes, a progressive beginner course, and MIDI/audio/notation-string imports.

## Documentation

Documentation follows the [Diátaxis](https://diataxis.fr/) framework. Start at the [documentation index](docs/index.md), or browse [tutorials](docs/tutorials/), [how-to guides](docs/how-tos/), [reference](docs/reference/), [explanations](docs/explanations/), and [investigations](docs/investigations/). For contributor guidance, see [how to maintain project documentation](docs/how-tos/maintain-documentation.md). The [feature list](docs/explanations/feature-list.md) links to capability explanations, and the [ADR register](docs/reference/adr.md) records architecture decisions. See the [project roadmap](docs/ROADMAP.md) for tracked future work and [release notes](docs/RELEASE_NOTES.md) for shipped changes.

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

## License

ShakuHero source code is released under the MIT License; see [LICENSE](LICENSE). Copyright (c) 2026 Clerc Mathias.

Third-party assets, recordings, notation, model files, and dependencies are not relicensed by this notice and remain subject to their own terms.
