---

id: "standalone-audio-screening"
title: "Prototype audio screening CLI"
revision: 2
trailingNewlines: 0
---

# Prototype audio screening CLI

The desktop JVM command screens local WAV, WAVE, and MP3 files. Its default generic-event mode is an unvalidated review prototype. The optional trained mode is only for recordings already known to contain shakuhachi; it does not identify the instrument. Audio stays local. The pinned YAMNet ONNX asset is downloaded and SHA-256 verified on first use.

## Batch screening

Pass one file or directory to the Gradle task; directories are scanned recursively. The JSONL report is replaced atomically and includes all inputs, even when `screeningFilter` filters the printed path list.

```bash
./gradlew :composeApp:screenAudio \
  -PscreeningInput=/path/to/recordings \
  -PscreeningReport=/path/to/screening-report.jsonl
```

The report defaults to `screening-report.jsonl` in the current directory. Each selected path is printed with its outcome and a score; a final summary goes to stderr. Supported inputs are WAV, WAVE, and MP3.

The generic prototype's wind/flute candidate threshold defaults to `0.05` and can be set with `-PcandidateThreshold=0.05` (range 0–1). This option does not tune the trained model. `-PscreeningFilter=solo_likely|mixed|uncertain` filters only stdout. `-PscreeningModel=/path/to/yamnet.onnx` selects a local YAMNet ONNX file; the class map remains cached/downloaded separately.

## Train an optional local classifier

The local training workflow requires Python 3.8+, ffmpeg, JDK 25, and the Gradle wrapper. It reads an owner-authorized `file,label` CSV and every referenced local recording, converts audio to temporary mono 16 kHz WAV files, invokes the pinned YAMNet screener, then fits standardized L2 logistic regression. Temporary WAVs and reports are removed. The JSON artifact is written outside this repository; the script refuses an output path inside it.

```bash
python scripts/train_solo_screening.py \
  --labels /path/to/private/audio-labels.csv \
  --output /path/outside/repository/solo-mixed-model.json
```

The exact label `shakuhachi solo` maps to solo; every other shakuhachi-containing label maps to mixed. Files are deduplicated by source-file SHA-256, then split by class with seed `20260615`: 70% train, 15% development, remainder held out. Train data fits the model and normalization only; development data chooses separate thresholds at a minimum 90% precision and three predictions per class; held-out data is reported once. The current artifact version is `shakuhachi-solo-mixed-logistic-v1`. Results and corpus limitations are documented in [Solo-audio screening](../../explanations/solo-audio-screening.md).

The model uses 28 features: mean, 90th percentile, proportion above a threshold, and maximum for each active-window wind, flute, voice, plucked-strings, percussion, ensemble, and multiple-pitch-ratio value. Fixed feature cutoffs are `0.05` for event scores and `0.25` for multiple-pitch ratio. Its sigmoid score is not a calibrated probability. Do not redistribute the local corpus, labels, or learned weights.

## Use the trained artifact

The Gradle task requires both the artifact and an explicit input-scope assertion:

```bash
./gradlew :composeApp:screenAudio \
  -PscreeningInput=/path/to/known-shakuhachi-recordings \
  -PscreeningClassifierModel=/path/outside/repository/solo-mixed-model.json \
  -PscreeningAssumeShakuhachiPresent=true
```

The standalone JAR accepts equivalent `--classifier-model <json>` and `--assume-shakuhachi-present` options. The CLI rejects either option without its pair. The assumption is required because the model has never been trained or tested to reject non-shakuhachi audio. It remains experimental and needs human review.

With the artifact loaded, the JSONL row adds `classifierModelVersion` and `classifierScore`, and uses `policyVersion` `shakuhachi-solo-mixed-recording-v1`. Scores at or below the artifact's mixed threshold return `mixed`; scores at or above its solo threshold return `solo_likely`; intervening scores return `uncertain`. Silence and read errors remain uncertain. The generic per-window event and pitch evidence remains in the report.

## Standalone JAR

Build and run the self-contained desktop JAR:

```bash
./gradlew :composeApp:screenAudioCliJar
java -jar composeApp/build/libs/shaku-hero-screen-audio-cli.jar \
  --output /path/to/screening-report.jsonl \
  /path/to/recordings
```

The JAR accepts `--model`, `--classifier-model`, `--assume-shakuhachi-present`, `--candidate-threshold`, `--filter`, and `--output`; run it with `--help` for usage. `--classifier-model` requires `--assume-shakuhachi-present`.

## Evidence and limitations

Analysis uses overlapping 5-second windows at 2.5-second hops after downmixing and resampling to 16 kHz. Each JSONL row includes the input path and SHA-256, duration, event-model and policy versions, outcome, reason codes, aggregate scores, active-window count, and per-window scores/multiple-pitch evidence. Per-file decode failures are recorded as uncertain; model initialization failure stops the run. The local training dataset has no non-shakuhachi, other-wind-only, or poor/noisy class and no performer or original-source mapping. Do not interpret the classifier as instrument detection or source-independent validation.
