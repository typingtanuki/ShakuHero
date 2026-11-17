---

id: "experimental-audio-screening"
title: "Experimental audio screening"
revision: 3
trailingNewlines: 0
---

# Experimental audio screening

The desktop screening CLI lives in `composeApp/src/jvmMain/kotlin/com/shaku/hero/cli/ScreenAudioCli.kt` and is exposed by the `:composeApp:screenAudio` Gradle task. `AudioScreeningAnalyzer` combines generic scores from the pinned ONNX Runtime YAMNet adapter with independent spectral multiple-pitch evidence. It does not run `AudioFileTranscriber`, infer notation, or consume transcription output. This is JVM desktop tooling in the Compose app module, not a separate `screeningCli` module and not part of the Android application.

An optional `SoloMixedScreeningModel` loads an external JSON artifact and summarizes window evidence into a recording-level solo-versus-mixed decision. The classifier is trained only on shakuhachi-containing labels and requires an explicit input assumption; it does not identify shakuhachi. `scripts/train_solo_screening.py` converts the owner-authorized local recordings to temporary WAV files with ffmpeg, invokes the screening task, and writes learned weights outside the repository. It keeps the corpus, labels, reports, and artifact local.

The pinned third-party ONNX model is downloaded only on first use, checked against a SHA-256 digest, then cached on the local machine. This initial setup needs network access; audio samples are never uploaded. The third-party model uses broad AudioSet event classes. The optional recording classifier has only a small file-hash held-out evaluation on this private corpus and makes no non-shakuhachi or performer/source-independent claims; see [Solo-audio screening](../solo-audio-screening.md).
