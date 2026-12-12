---

id: "tempo-estimation-validation"
title: "Tempo estimation validation"
revision: 3
trailingNewlines: 0
---

# Tempo estimation validation

A deterministic eight-second beat-annotated synthetic recording uses 180 BPM sine bursts, with every fourth pulse accented. The original autocorrelation selected 45 BPM (0.772 confidence), a fourfold slow reading caused by the bar accent; the transcription then used 45 BPM. The detector now also scores faster 2x–4x subdivisions of the winning lag (±1 10 ms frame), selecting a faster candidate only when its score is at least 75% of the strongest lag. The regression now reports expected 180 BPM, raw 182 BPM (+2 BPM, 0.581 confidence), and production 120 BPM (−60 BPM because the transcription engine is capped at 120); the raw result is not a half-/double-time estimate. Existing 60, 80, and 120 BPM synthetic cases still pass.

Archived desktop GOT diagnostics reported 80 BPM for Shadows (confidence 0.210, just above the 0.2 threshold) and Sun (confidence 0.170, so transcription fell back to 80 BPM). The source WAVs have since been removed. They had no independent beat annotations, so these values do not establish that the performances were actually at 80 BPM. More broadly, beat tracking can select the wrong metrical level; Smith’s ISMIR 2010 study evaluated octave-error detection against beat-annotated music and found that a separate metrical-profile check could reduce octave errors ([paper](https://ismir2010.ismir.net/proceedings/ismir2010-19.pdf)). This project’s faster-lag rule is a narrow synthetic regression fix, not an equivalent beat tracker or validation on live recordings.
