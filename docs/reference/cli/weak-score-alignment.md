---

id: "weak-score-alignment"
title: "Weak audio-score alignment"
revision: 1
trailingNewlines: 1
---

# Weak audio-score alignment

This desktop research path estimates performance positions for a supplied score. It is **known-score assistance**, not score-free transcription or independent ground truth. App transcription and human scores remain unchanged.

## Frozen private input

Use a [private inventory](transcription-inventory.md) with original source hashes:

```bash
/private/venv/bin/python scripts/transcription_align.py \
  --inventory /private/inventory.json \
  --recording-token youtube:8WTR8Mk9Qtk \
  --cache /private/decoded-audio \
  --output /private/hon-alignment.json
```

Dependencies are NumPy, SciPy, SoundFile, mido (tested 1.3.3), FFmpeg and ffprobe. No neural model is required. Recording tokens must identify one frozen correlation. Only solo-labeled candidates qualify; conflicting solo/accompaniment aliases sharing source content or upload IDs are excluded. Known automatic-transcription scores are excluded as independent weak supervision; unknown-origin scores remain explicitly weak, never gold.

MIDI tempo maps retain stable merged track/message order, including legitimate multiple tempo updates at one tick (the last governs subsequent ticks). Track/channel metadata, repeated same-pitch events and overlaps are retained. Only nonpercussion monophonic voices enter alignment; `--track` and `--channel` can narrow candidates. The tool never silently selects the highest chord note. Several eligible voices remain separate alternatives rather than an asserted melody identity.

Original audio is hash-checked and decoded to private mono float WAV at its native sample rate. No crop, stretch or sample-rate conversion is applied to this cache; source stream timestamps and FFmpeg codec-delay handling are recorded on the decoded playback clock. Cached content hashes are checked on reuse. All files remain outside the repository, with exclusive report creation; original audio/MIDI is not overwritten.

## Independent acoustics and two searches

Features use source-centered integer sample positions, delay-compensated polyphase analysis resampling, independent spectral chroma, absolute harmonic salience and short-window attacks/energy. They do not consume pYIN events or performed-reference annotations. Soft pitch profiles tolerate tuning differences; raw source clock and feature configuration are exported.

The multiscale DTW baseline searches the whole recording coarsely, then refines nonlinear bounded bands. Local tempo steps span one-third to three times nominal score timing. It is monotone and cannot jump back through the score. The edit graph uses bounded beams, adaptive dwell/tempo, explicit performance insertions, score deletions and acoustic substitutions. Event-level error priors prevent a cheap brief unsupported visit from masquerading as a performed score note. Graph acoustic blocks are at most about 80 ms plus source feature-hop quantization; these are not sample-accurate boundaries.

Global transpositions default to −12…+12 semitones; `--transpose-min` / `--transpose-max` declare a different whole-performance search range. No per-event key fitting or evaluation-time warping is performed. Nominal score durations are soft priors, not assumed audio timestamps.

The graph optionally explores one complete score repetition by default. `--repeats /private/repeats.json` supplies inclusive score-index bounds, e.g. `[{"start_index":0,"end_index":5,"max_visits":2}]`; an empty list disables backward edges. Repeat budgets are bounded and global, not arbitrary jumps or nested resets. Long pauses remain observed unmatched source time.

## Outputs and abstention

Each method exports competing complete-clock paths, transpositions, visits, skipped score indices, substitutions, source intervals and unmatched/unknown spans. Support, path disagreement, score coverage and explained active-audio coverage are explicit. Frozen qualification priors require acoustic support and a separate attack for written same-pitch reattacks; uncertain regions are **unknown, not silence targets**. A low-cost path is not a calibrated probability or proof the performer played the supplied score.

Boundary/operation subspans belong to a score event plus traversal visit, not new written attacks. Timing evaluation groups them by that identity, retains substituted events in raw errors, and reports fully qualified events separately from partial weak-label source coverage. Do not select only a matched easy window or grade only retained labels.

## Controlled and public timing trials

```bash
/private/venv/bin/python scripts/transcription_alignment_trial.py \
  --output-dir /private/new-alignment-trial \
  --public-manifest /private/guitarset-test.jsonl
```

Original procedural controls inject rubato/tuning, repeats with an exact five-second pause, missing/extra/substituted events, unrelated scores and noise. Injected paths and performed times are grading inputs only. Public trials supply annotation pitch order as a known-score proxy with uniform nominal timing; performed timestamps remain withheld from inference. This is not independent source MIDI, and six string channels from one performance are not six independent recordings. Reports retain raw and qualified onset/offset errors against full reference denominators alongside retained coverage.

See the [investigation](../../investigations/weakly-supervised-transcription.md) for measured results and input limitations.
