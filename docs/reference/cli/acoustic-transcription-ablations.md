---

id: "acoustic-transcription-ablations"
title: "Acoustic transcription ablations"
revision: 3
trailingNewlines: 0
---

# Acoustic transcription ablations

These offline scripts compare acoustic evidence; they are not used by the app transcription path and do not change app output. External reference audio and prediction files must stay outside the repository.

## PESTO pitch evidence

`transcription_teachers.py` exports the PESTO teacher on an input manifest. Use an isolated Python environment with the PESTO package and its required audio/scientific dependencies:

```bash
python3 scripts/transcription_teachers.py \
  --manifest /private/references.jsonl --teacher pesto \
  --threads 4 --output /private/pesto-predictions.jsonl
```

The loader accepts only PESTO, verifies the pinned checkpoint hash, and uses restricted `weights_only=True` loading without an unsafe fallback or arbitrary checkpoint path. Output records retain source timing, raw F0/confidence, and model metadata. The code notes that no separate checkpoint-specific license grant was verified; this research tool is not shipped as an app model.

`transcription_boundaries.py` provides fixed-pitch boundary experiments, `transcription_compare.py` compares paired prediction files, and `transcription_probes.py` creates deterministic procedural signals. These are diagnostics, not evidence of real-instrument accuracy. The [permitted acoustic evaluation workflow](public-acoustic-evaluation.md) documents the supported external-reference adapters.
