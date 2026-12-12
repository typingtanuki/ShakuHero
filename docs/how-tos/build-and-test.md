---

id: "build-and-test"
title: "How to build and test ShakuHero"
revision: 4
trailingNewlines: 0
description: "Build Android and desktop targets, run shared tests and style checks, or install a debug build on a connected Android device."
quadrant: how_to
---

# How to build and test ShakuHero

## Goal

Build the Android and desktop targets, run the shared desktop test suite, or install a debug build on a connected Android device.

## Prerequisites

- JDK 25.
- Android SDK Platform 37.1 (`sdkmanager "platforms;android-37.1"`) for Android builds.
- A connected Android device or running emulator for `:androidApp:installDebug`; verify it with `adb devices`.

## Build the app

1. From the repository root, build all configured targets:

   ```bash
   ./gradlew assemble
   ```

2. To run the desktop app, use:

   ```bash
   ./gradlew :composeApp:run
   ```

3. To install the Android debug app on the connected device or emulator, use:

   ```bash
   ./gradlew :androidApp:installDebug
   ```

A successful Gradle task ends with `BUILD SUCCESSFUL`. `installDebug` installs the app; start it from the device launcher or with Android tooling.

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

1. Run the full desktop test suite:

   ```bash
   ./gradlew :composeApp:desktopTest --no-daemon --rerun --info
   ```

2. To run one test class, replace the class name with its fully qualified test class:

   ```bash
   ./gradlew :composeApp:desktopTest --tests "com.shaku.hero.viewmodel.HeroViewModelTest"
   ```

3. Check Kotlin formatting and style:

   ```bash
   ./gradlew ktlintCheck
   ```

4. Apply formatting only when you intend to modify source files:

   ```bash
   ./gradlew ktlintFormat
   ```

## Verify the result

Confirm the requested Gradle tasks report `BUILD SUCCESSFUL`. For Android installation, confirm the target appears as `device` in `adb devices` before running `installDebug`. A build does not deploy to an Android device unless the install task is run.

## Troubleshooting

- If Gradle cannot find Java, set `JAVA_HOME` to a JDK 25 installation and retry.
- If Android tasks cannot find the SDK, install the Android SDK and configure the project-local `local.properties` or `ANDROID_HOME` as required by your environment.
- If `adb devices` lists no device, enable USB debugging or start an emulator, accept the device authorization prompt, and check again.
