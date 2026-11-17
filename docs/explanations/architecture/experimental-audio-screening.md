---

id: "experimental-audio-screening"
title: "Experimental audio screening"
revision: 2
trailingNewlines: 0
---

# Experimental audio screening

`screeningCli` is a separate JVM module for experimental audio screening. It reuses `PyinPitchDetector` from `composeApp` as acoustic evidence, but does not run `AudioFileTranscriber`, infer notation, or consume transcription output. It combines generic YAMNet event scores with repeated independent FFT peaks and emits versioned window and aggregate evidence. The module is not part of the Android or Compose app packages.

The pinned third-party ONNX model is downloaded only on first use, checked against a SHA-256 digest, then cached on the local machine. This initial setup needs network access; screening can run offline after the model is cached. The model runs through ONNX Runtime; audio samples remain local and are not uploaded. The generic AudioSet labels and unvalidated thresholds limit the result to a cautious screening signal, not instrument identification.
