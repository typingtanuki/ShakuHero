# Solo-audio screening classifier

## Goal

Develop a future shakuhachi-specific model to improve on the current CLI prototype, which uses generic YAMNet flute/woodwind scores only to nominate candidates for human review. This work is separate from ShakuHero's transcription pipeline.

## Why this is needed

YAMNet has no shakuhachi or koto class. Its broad flute/woodwind scores cannot establish that a recording contains shakuhachi. The current prototype reports these as candidate evidence and makes no validated instrument-identification claim. A future model needs screening-specific recording labels to support stronger conclusions.

## Work

- Obtain rights-cleared recordings labeled at recording level for solo shakuhachi, shakuhachi with accompaniment, other wind instruments, voice, percussion, noisy/poor recordings, and non-shakuhachi audio.
- Split training, development, and held-out evaluation data by performer, recording, and source; do not leak segments from one recording across splits.
- Train or select a reproducible screening model and document its weights, class mapping, inference inputs, version, license, runtime, and provenance.
- Integrate its output as shakuhachi-specific evidence only when held-out recording-level evaluation supports that target. Generic event scores remain broad supporting evidence.

## Acceptance

The future model can be loaded reproducibly by the screening CLI and produces documented class evidence. Its provenance is reviewable, scores map only to labels it supports, and held-out recordings remain untouched during training and calibration. This follow-up is not a prerequisite for the current manual-review prototype.

## Evidence

- [TensorFlow Hub YAMNet tutorial](https://www.tensorflow.org/hub/tutorials/yamnet) describes YAMNet's 521 AudioSet event classes.
- [AudioSet/YAMNet class map](https://github.com/tensorflow/models/blob/master/research/audioset/yamnet/yamnet_class_map.csv) includes broad flute/woodwind labels but no shakuhachi or koto class.
