---

id: "standalone-audio-screening"
title: "Prototype audio screening CLI"
revision: 3
trailingNewlines: 0
---

# Prototype audio screening CLI

Screen local WAV, WAVE, and MP3 files for solo-shakuhachi candidates with the standalone desktop CLI. It uses generic YAMNet event scores and a spectral multiple-pitch heuristic; this is a candidate-ranking prototype, not a validated shakuhachi detector. Audio is decoded and analyzed locally. The pinned ONNX model is downloaded on first run and SHA-256 verified; audio files are never uploaded.

## Batch screening

Pass one file or directory to the Gradle task. Directories are scanned recursively for supported audio extensions.

```bash
./gradlew :composeApp:screenAudio \
  -PscreeningInput=/path/to/recordings \
  -PscreeningReport=/path/to/screening-report.jsonl
```

The default report is `screening-report.jsonl` in the current directory. Each run replaces that report atomically; source recordings are unchanged. The task prints a tab-separated path and outcome for each selected file, then a summary to stderr.

Options: `-PscreeningFilter=solo_likely|mixed|uncertain` filters only the printed path list; every input remains in the JSONL report. `-PcandidateThreshold=0.05` changes the wind/flute score threshold for solo-likely candidates (range 0–1; lower values increase candidate recall and false positives). The competing-event (0.18) and multiple-pitch-ratio (0.25) thresholds are fixed prototype settings.

## Standalone JAR

Build a self-contained desktop CLI JAR and run it directly with Java:

```bash
./gradlew :composeApp:screenAudioCliJar
java -jar composeApp/build/libs/shaku-hero-screen-audio-cli.jar \
  --output /path/to/screening-report.jsonl \
  /path/to/recordings
```

The JAR accepts the same `--model`, `--candidate-threshold`, and `--filter` options. Run it with `--help` for usage.

## Model and results

By default, the CLI downloads the pinned YAMNet ONNX model and AudioSet class map into `~/.cache/shaku-hero/yamnet-f25b741c`. Use `-PscreeningModel=/path/to/yamnet.onnx` with the Gradle task, or `--model /path/to/yamnet.onnx` with the JAR, to provide a local YAMNet ONNX model; the class map is still fetched if absent. First run requires network access. The model predicts broad AudioSet events such as flute, wind/woodwind, singing, plucked strings, and percussion; it has no shakuhachi or koto class. A `solo_likely` result is therefore a review candidate, not instrument identification or proof of one performer.

Each JSONL row contains path, duration, original-file SHA-256, model and policy versions, decision, reason codes, active-window count, aggregate category scores, and per-window active status, scores, multiple-pitch ratio, and top five model events. Analysis uses overlapping 5-second windows at 2.5-second hops. Per-file decode failures are recorded as `uncertain` with `audio_read_failed` and an error message; model initialization/download failure stops the run. Inspect `mixed` and `uncertain` rows when looking for missed shakuhachi recordings. This prototype has no held-out precision/recall claim; use human review to identify misses and adjust the candidate threshold.
