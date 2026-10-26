# Configuration

ShakuHero does not require a server or a project-level configuration file at runtime. App behavior is configured through the UI and platform preferences.

## App preferences

The shared `AppPreferences` interface exposes preferences for shakuhachi length and register, notation presets and custom notation, pitch-match precision, microphone volume threshold, optional custom pitch ranges, Tozan and KSK pitch calibration, and silent Kinko beat-marker visibility. Android and desktop provide platform implementations; defaults and supported values are defined in code.

Song tempo, instrument length, and playback style can also be selected in a practice session. These session controls are not all global preferences.

## Build configuration

Dependency and tool versions are listed in [`gradle/libs.versions.toml`](../../gradle/libs.versions.toml). Android SDK levels and target configuration are defined in the Gradle build scripts. Use the root [README](../../README.md) for build commands and prerequisites.
