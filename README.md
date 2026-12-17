# ShakuHero

ShakuHero is a Kotlin Multiplatform shakuhachi practice app for Android and desktop (JVM). It provides microphone tuning, timed song practice with optional pitch matching, Challenge and Piece Learning modes, a progressive beginner course, and MIDI/notation-string imports.

## Documentation

Documentation follows the [Diátaxis](https://diataxis.fr/) framework. Start at the [documentation index](docs/index.md), or browse [tutorials](docs/tutorials/), [how-to guides](docs/how-tos/), [reference](docs/reference/), [explanations](docs/explanations/), and [investigations](docs/investigations/). For contributor guidance, see [how to maintain project documentation](docs/how-tos/maintain-documentation.md). The [feature list](docs/explanations/feature-list.md) links to capability explanations, and the [ADR register](docs/reference/adr.md) records architecture decisions. See the [project roadmap](docs/ROADMAP.md) for tracked future work and [release notes](docs/RELEASE_NOTES.md) for shipped changes.

## Build and run

Prerequisites: JDK 25 and Android SDK tooling for Android builds.

```bash
# Desktop
./gradlew :composeApp:run

# Android (device/emulator configured)
./gradlew :androidApp:installDebug

# Build Android and host desktop releases, plus CLI distributions
./gradlew do_build
```

## Build CLI tools, APK, and sync notation resources

Build a single CLI JAR, selected tools, or all six:

```bash
./scripts/build_cli.sh transcribe
./scripts/build_cli.sh transcribe play-notation
./scripts/build_cli.sh all
```

Supported CLI names: `transcribe`, `play-notation`, `render-notation-png`, `screen-audio`, `acoustic-evidence`, and `synthetic-phrase`.

Build the Android debug APK independently:

```bash
./scripts/build_apk.sh
```

Sync app-ready notation text from a ShakuFinder export directory independently:

```bash
./scripts/sync_shaku_finder_resources.sh /path/to/shaku-finder/export
```

The sync copies or updates top-level `.txt` files in `composeApp/src/commonMain/resources/midi/import/` and preserves destination-only files.

## Quality checks

```bash
./gradlew do_test  # Requires a connected Android device or running emulator
./gradlew do_lint
./gradlew do_pr    # Required before committing: build, test, lint
```

See [Build and test](docs/how-tos/build-and-test.md) for platform requirements and release outputs.

## License

ShakuHero source code is released under the MIT License; see [LICENSE](LICENSE). Copyright (c) 2026 Clerc Mathias.

Third-party assets, recordings, notation, model files, and dependencies are not relicensed by this notice and remain subject to their own terms.
