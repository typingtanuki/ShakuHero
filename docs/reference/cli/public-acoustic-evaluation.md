---

id: "public-acoustic-evaluation"
title: "Public acoustic transcription evaluation"
revision: 1
trailingNewlines: 1
---

# Public acoustic transcription evaluation

The offline benchmark measures acoustic F0 and note events without flute-length selection, score alignment, or notation identities. It does not change app transcription.

## Build and normalize licensed references

Build the standalone JVM exporter:

```bash
./gradlew :composeApp:acousticEvidenceCliJar
```

Acquire and extract datasets separately under their applicable terms. The adapter performs no downloads:

```bash
python3 scripts/transcription_datasets.py \
  --dataset guitarset --root /private/GuitarSet \
  --split test --cache /private/guitarset-channels \
  --output /private/guitarset-test.jsonl
```

GuitarSet requires FFmpeg and six-channel hex recordings, not the microphone mix. Each string becomes a mono PCM-24 WAV at the original sample rate. Optional separate `--audio-root` and `--annotations-root` directories are supported. `--max-recordings` selects a deterministic locally available exploratory subset; six channels remain one performance, not six independent recordings.

NSynth accepts `--dataset nsynth --root /private/nsynth-test`. Its official instrument-disjoint splits are preserved. The pinned public versions are GuitarSet 1.1.0 and NSynth 2017, both CC BY 4.0. Every row includes audio SHA-256, version, source, license, split and grouping metadata. Known GuitarSet delayed-timestamp files and the duplicate-note file are excluded. GuitarSet splits require both performer and style agreement: performers 00–03 / 04 / 05 and styles BN/Rock/SS / Jazz / Funk map to train / validation / test; conflicting memberships are excluded.

URMP and Bach10 require `--permission-confirmed`, an exact `--version`, `--source`, applicable `--license`, and a frozen `--groups` JSON mapping each piece to `{composer, family, split}`. The adapter rejects composer/family split overlap; it does not infer permission from download access. URMP uses separated tracks and performed F0/note files. Bach10 requires SciPy to read MAT annotations; its note timing retains the published frame/beat-interpolation limitations.

## Export and evaluate

```bash
java -jar composeApp/build/libs/shaku-hero-acoustic-evidence-cli.jar \
  --requests /private/guitarset-test.jsonl \
  --output /private/pyin-predictions.jsonl
python3 scripts/transcription_evaluate.py \
  --manifest /private/guitarset-test.jsonl \
  --predictions /private/pyin-predictions.jsonl \
  --output /private/pyin-report.json
```

Inputs and outputs must remain outside the repository. Existing outputs are not overwritten. The exporter verifies source hashes and duplicate identifiers, reads WAV/WAVE or the existing JVM MP3 path, and records source sample rate, decoded duration, frame centers, raw F0/confidence and per-record runtime. Java Sound converts public WAV PCM formats to signed PCM-16 without resampling. The detector uses production-scaled pYIN geometry (4,458-sample frames / 557-sample hops at 48 kHz), not a dataset-specific pitch table. Runtime is per record, not whole-process JVM startup time.

Prediction rows may additionally supply acoustic `notes` as `{onset_s, offset_s, hz}`. Otherwise the evaluator applies a generic six-frame semitone-run baseline using median raw F0; this is not the production shakuhachi note decoder. Notes outside decoded duration are rejected.

## Metric contract and limits

- Frame F0 uses nearest prediction centers within 20 ms on the supplied reference grid. Different grids may reuse a prediction sample; reports expose distinct supported samples. Omitted reference times are unknown, not silence. Voicing precision/F1 are unavailable when there are no explicitly unvoiced reference frames, and otherwise describe only annotated timestamps.
- Pitch accuracy uses a 50-cent tolerance and includes missed voiced reference frames in its denominator. Conditional cents error describes paired voiced frames only; octave errors are separate.
- Note matching is one-to-one, with 50 ms onset / 50 cents pitch tolerances; offset tolerance is the greater of 50 ms or 20% of reference duration. No evaluation-time warping or key search is applied. Reports retain counts, denominators, boundary residuals, runtime, grouping and label limitations.
- NSynth MIDI command pitch/interval is a nominal diagnostic only, never continuous acoustic F0 or attack/release truth. Its frame/note reference fields remain unavailable.
- Small subsets and public guitar/wind results do not establish shakuhachi event accuracy. Check checkpoint training-data overlap before comparing pretrained models on these references.

See the [research evidence and experiment plan](../../investigations/weakly-supervised-transcription.md).
