---

id: "screening-cli-module"
title: "Screening CLI module"
revision: 1
trailingNewlines: 0
---

# Screening CLI module

`screeningCli/` is a standalone JVM module for experimental solo-audio evidence analysis. It contains the windowed decision policy, repeated spectral-peak evidence, and an ONNX Runtime adapter for a pinned YAMNet model. It reuses the `PyinPitchDetector` API from `composeApp`; it does not invoke the app's transcription pipeline. The model is downloaded on first use, verified by checksum, and cached locally. No audio is sent to the model host. It is not included in Android app packaging.
