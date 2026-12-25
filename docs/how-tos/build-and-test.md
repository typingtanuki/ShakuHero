---

id: "build-and-test"
title: "How to build and test ShakuHero"
revision: 8
trailingNewlines: 0
description: "Build Android and desktop releases, run the pre-commit quality gate, or install a debug build."
quadrant: how_to
---

# How to build and test ShakuHero

## Goal

Build Android and desktop releases and run the same quality gate used by the manual GitHub Actions workflow.

## Prerequisites

- JDK 25 and Android SDK Platform 37.1 (`sdkmanager "platforms;android-37.1"`).
- Native desktop packaging tools for the host OS, including `fakeroot` on Linux for the `.deb` installer.
- A connected Android device or running emulator for `do_test`, `do_pr`, and debug installation. Check `adb devices`.

## Build the app

```bash
./gradlew do_build
```

The task builds the unsigned Android release APK, the desktop release installer for the current operating system, and the CLI distributions. Build the `.deb`, `.msi`, and `.dmg` installers on Linux, Windows, and macOS respectively; Compose does not cross-package them. Use `gradlew.bat` on Windows. A build does not install the app.

To start the desktop app, run `./gradlew :composeApp:run`. To install a debug build on a connected Android device or emulator, run `./gradlew :androidApp:installDebug`.

## Build individual CLI tools

Run `scripts/build_cli.sh` with one or more tool names to build only those standalone desktop JARs. `all` builds all six tools.

```bash
./scripts/build_cli.sh transcribe
./scripts/build_cli.sh transcribe screen-audio
./scripts/build_cli.sh all
```

Supported names are `transcribe`, `play-notation`, `render-notation-png`, `screen-audio`, `acoustic-evidence`, and `synthetic-phrase`. JARs are written under `composeApp/build/libs/`. The script resolves the repository root, so it can be run from any working directory.

## Build the Android APK

Build the debug APK independently with:

```bash
./scripts/build_apk.sh
```

The output is `androidApp/build/outputs/apk/debug/androidApp-debug.apk`.

## Sync ShakuFinder notation resources

Pass the directory containing ShakuFinder's app-ready transformed notation text files:

```bash
./scripts/sync_shaku_finder_resources.sh /path/to/shaku-finder/export
```

The script copies or updates top-level `.txt` files into `composeApp/src/commonMain/resources/midi/import/`. It does not copy MIDI/audio files, delete destination-only files, or build an APK/JAR. Run the desired build script separately after syncing.

## Run tests and style checks

```bash
./gradlew do_test
./gradlew do_lint
./gradlew do_pr
```

- `do_test` runs shared JVM tests on desktop and Android, desktop UI and view-model tests, Android instrumentation, and screening CLI tests. Instrumentation installs a debug app and test APK on the connected device or emulator.
- `do_lint` runs ktlint on shared, platform, test, and Gradle Kotlin code. It also runs Android lint on debug and release with dependency and test-source checks; Android lint warnings fail the gate.
- `do_pr` runs `do_build`, `do_test`, and `do_lint` in order. Run it successfully after your final edit and before every commit. Check for `BUILD SUCCESSFUL`; if a phase fails, fix it and run `do_pr` again.

Use `./gradlew ktlintFormat` only when you intend to modify source files, then re-run the lint gate.

## Troubleshooting

- If Gradle cannot find Java, set `JAVA_HOME` to a JDK 25 installation and retry.
- If Android tasks cannot find the SDK, install the Android SDK and configure the project-local `local.properties` or `ANDROID_HOME` as required by your environment.
- If `adb devices` lists no device, enable USB debugging or start an emulator, accept the device authorization prompt, and check again.
