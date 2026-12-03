---

id: "acoustic-transcription-ablations"
title: "Acoustic transcription ablations"
revision: 4
trailingNewlines: 0
---

# Acoustic transcription ablations

These offline scripts compare raw pYIN evidence and event-boundary decoders; they are not used by the app transcription path and do not change app output. External audio, manifests, and predictions stay outside the repository.

## Fixed-pitch boundary experiments

`transcription_boundaries.py` applies attack/duration boundary decoding to existing pYIN predictions without refitting pitch. `transcription_compare.py` evaluates paired predictions against the same external references.

## Controlled diagnostics

`transcription_probes.py` generates deterministic procedural signals with known pitch and event timing. These diagnostics exercise decoder behavior; they are not evidence of real-instrument accuracy. For source-locked pYIN export and generic reference scoring, see the external acoustic reference workflow.
