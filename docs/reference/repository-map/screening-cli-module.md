---

id: "screening-cli-module"
title: "Desktop screening CLI"
revision: 2
trailingNewlines: 0
---

# Desktop screening CLI

The screening CLI is part of `composeApp`, not a separate `screeningCli/` module. Its entry point is `composeApp/src/jvmMain/kotlin/com/shaku/hero/cli/ScreenAudioCli.kt`; analysis and optional classifier code are under `composeApp/src/jvmMain/kotlin/com/shaku/hero/audio/`. Gradle exposes `:composeApp:screenAudio` and `:composeApp:screenAudioCliJar`; `screeningCliRuntime` supplies ONNX Runtime to those desktop CLI tasks. The `jvmMain` source set is used by desktop, not Android.

`scripts/train_solo_screening.py` is a local-only Python workflow that uses ffmpeg and the Gradle screening task to train an optional recording-level solo-versus-mixed shakuhachi model. It reads private labels/audio, removes temporary conversions and reports, and requires learned weights to be written outside the repository. The model assumes shakuhachi is already present; it is not an instrument detector.
