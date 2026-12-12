---

id: "held-out-regression-protocol"
title: "Held-out regression protocol"
revision: 7
trailingNewlines: 0
---

# Held-out regression protocol

`BundledMidiToneRoundTripTest` uses a fixed seed to select compatible bundled MIDI tracks, synthesizes them with the app sound model, and evaluates the generated audio with pYIN. Its recorded baseline is event F1 77.8%, pitch-count absolute delta 96, first-note-relative cents match 87.3%, mean duration error 40.9%, and mean onset error 352 ms. Each metric has a separate regression allowance; a gain in one cannot offset a regression in another. This is a deterministic renderer/transcriber baseline, not independent ground truth for instrument recordings.

Historical score-backed comparisons used three formerly bundled GOT WAVs and human-validated notation. The source recordings and file-backed regression tests have been removed; the reported comparisons below are archived and cannot be rerun from this checkout. They covered one selected passage from each longer recording; passage selection and alignment were not independently verified, and Lament contained rain and thunder. At 80 BPM the recorded comparisons reported:

| Recording | Selected length | Exact pitch-runs matched | Pitch coverage | Pitch match | Longest source-pitched / rendered-unpitched gap |
|---|---:|---:|---:|---:|---:|
| Lament of the Storm | 2.8 | 6/20 (30.0%) | 1,141/1,141 | 87.5% | 0 ms |
| Shadows in the Fog | 1.9 | 10/30 (33.3%) | 3,525/3,525 | 97.1% | 0 ms |
| The Sun’s Warm Embrace | 1.8 | 22/50 (44.0%) | 16,176/16,176 | 95.2% | 0 ms |

Exact pitch-run alignment collapses adjacent identical pitches, so it does not measure same-pitch rearticulation. The gap metric compares source pitch presence with whether rendered audio is detected as pitched; it is not a direct REST count. The 80 BPM fallback is used when tempo confidence is below 0.2. These GOT results are diagnostic, not held-out accuracy claims.

Deterministic generated-audio and direct-filter tests cover short notes, rests, repeated-pitch articulation, and ornaments independently of the GOT passage comparisons.
