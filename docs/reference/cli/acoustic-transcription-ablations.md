---

id: "acoustic-transcription-ablations"
title: "Acoustic transcription ablations"
revision: 2
trailingNewlines: 1
---

# Acoustic transcription ablations

These offline tools compare raw acoustic evidence without supplying a song or score to inference. They do not replace production transcription.

## Pretrained pitch evidence

Use an isolated Python 3.12 environment with CPU Torch/torchaudio 2.6.0, torchcrepe 0.0.24, pesto-pitch 2.0.1, OmegaConf, NumPy, SciPy and SoundFile. For example, install the core model packages with `uv pip install --python /private/venv/bin/python --torch-backend cpu 'torch==2.6.0' 'torchaudio==2.6.0' 'torchcrepe==0.0.24' 'pesto-pitch==2.0.1' numpy scipy soundfile`.

```bash
/private/venv/bin/python scripts/transcription_teachers.py \
  --manifest /private/references.jsonl --teacher pesto \
  --threads 4 --output /private/pesto-predictions.jsonl
```

Choose `--teacher crepe` for the full converted CREPE checkpoint with weighted-argmax decoding, not Viterbi. PESTO uses `mir-1k_g7` and ALWA. Model/package/checkpoint hashes, upstream terms and reported training datasets are retained in predictions. PESTO loading is restricted to the hash-pinned bundled checkpoint, `weights_only=True`, and inspected OmegaConf metadata classes; no unsafe-pickle retry or arbitrary checkpoint is supported.

Inference receives only the source hash, mono waveform and sample rate, never reference frames/notes. Native centered clocks are preserved: PESTO uses its integer source-rate hop; CREPE is explicitly resampled to 16 kHz with 160-sample hops. Padded centers outside source duration are trimmed, not stretched. Raw F0/confidence and abstention reasons remain available. Frozen confidence cutoffs are 0.5 for PESTO and 0.21 for CREPE, with a centered 64-ms source-RMS silence gate at −60 dBFS; these are uncalibrated operational rules, not fitted probabilities.

Per-record runtime excludes separately recorded model/kernel setup; first-use inference work can remain in the runtime. Peak RSS uses Linux current-exec `VmHWM`, not `ru_maxrss` (which can retain a launcher/pre-exec peak). It includes imports, model/setup and prior records in the same process, is unavailable on other systems, and is not incremental model allocation or device memory.

Upstream PESTO reports MIR-1K training; CREPE also reports Bach10, RWC-Synth, MedleyDB, MDB-STEM-Synth and NSynth. GuitarSet is not listed, which does not prove absence of recording/performer overlap. Repository licenses are LGPL-3.0 and MIT respectively; no independent checkpoint-specific grant was verified. Weights remain external and are not shipped with the app.

## Fixed-pitch boundary decoding

```bash
python3 scripts/transcription_boundaries.py \
  --manifest /private/references.jsonl \
  --predictions /private/pyin-predictions.jsonl \
  --mode attack --output /private/attack-predictions.jsonl
```

The source audio is hash-checked and decoded with SoundFile. NumPy provides source-centered 30 ms spectral-flux/RMS features. Both `attack` and `duration` modes retain the complete original F0 frame array and take event pitch from its supported raw median. Energy/flux cannot create a note without pitched support. Missing frame-clock regions are unknown, not sustained notes.

The attack decoder uses independent attacks, persistent pitch transitions and releases. The duration decoder adds explicit attack/sustain/release states with bounded grace periods; there is no blanket minimum event duration. Constants are frozen engineering priors, not fitted to benchmark labels. Added runtime and current-exec peak RSS are recorded separately from the supplied baseline; these are not incremental allocation measurements.

## Paired comparisons

```bash
python3 scripts/transcription_compare.py \
  --manifest /private/references.jsonl \
  --baseline /private/pyin-predictions.jsonl \
  --candidate /private/attack-predictions.jsonl \
  --kind boundary --output /private/attack-comparison.json
```

Coverage, source hashes and decoded duration must agree. `--kind boundary` additionally rejects changed F0 frames. `--kind pitch` evaluates raw frame output and replaces only median pitch within unchanged baseline note intervals; intervals with no voiced candidate samples abstain. Candidate segmentation cannot improve the fixed-boundary pitch comparison.

Reports include paired deltas per original recording and connected group, not independent counts for string channels, crops or transcodes. Group-bootstrap intervals require at least two real-data groups; procedural diagnostic cases do not produce real-population uncertainty intervals. Short-note targets (under 150 ms) and same-pitch reattacks are matched independently, one-to-one, for subset recall only. Rest occupancy uses only explicitly unvoiced reference timestamps; omitted timestamps remain unknown. All outputs are private, exclusive-create files outside the repository.

## Controlled diagnostics

```bash
python3 scripts/transcription_probes.py --output-dir /private/new-probes-directory
```

This generates original deterministic harmonic/noise signals with exact event commands and continuous F0: vibrato, same-pitch reattack, a short note, breath/rest, a bend and unpitched noise. The new directory must be outside the repository. References describe mathematical generation, not real-instrument acoustic boundaries or a representative training corpus. They diagnose behavior without new human timing labels.

Use the [public-reference workflow](public-acoustic-evaluation.md) for baseline export and the [research evidence](../../investigations/weakly-supervised-transcription.md) for measured tradeoffs.
