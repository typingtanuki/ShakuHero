---

id: "offline-pyin-transcription"
title: "Offline audio transcription"
revision: 9
trailingNewlines: 0
---

# Offline audio transcription

WAV/MP3 transcription scans the complete decoded recording with offline pYIN candidate extraction and temporal decoding. Real-time tuning continues to use YIN. Automatic length inference scores every supported length against its complete pitch/register table, including meri and dai-meri pitches, using supported-frame count followed by mean absolute pitch error. Alternative lengths within a one-percent match-count margin (minimum one frame) and 15 cents of the best mean error remain candidates. In ambiguous cases, the requested length is only a visual fallback and the result withholds an aggregate tuning estimate; per-length tuning estimates remain attached to each candidate. pYIN candidate probabilities are decoded separately from the live YIN confidence threshold; weak audible frames may use a supported pitch alternative or an adjacent decoded pitch. Normal transcription preserves REST events. For a score known to contain an uninterrupted melody, pass `--continuous-melody` (or `-PcontinuousMelody=true` to Gradle); this merges interior REST spans into the preceding note while retaining leading and trailing rests. It discards genuine interior rests, so do not use it when those rests are musically meaningful.

Recording-tuning estimates are computed only when at least three distinct non-meri pitches have stable candidates within ±40 cents and their per-pitch offsets agree within 15 cents. Per-length estimates remain diagnostic and are not applied to length scoring or note classification. Applying the estimate during fitting increased GOT Shadows from 26 to 44 events (outside the 24–40 gate) and changed selected alternatives on two generated-visible review clips without improving note-identity matches; these results do not establish held-out instrument-length accuracy. Known-length mode evaluates only the requested flute; automatic mode defaults to the best unadjusted score and retains plausible alternatives. Identical or insufficient pitch evidence cannot establish flute length.

Brief pitch excursions between repetitions are treated as atari only up to the smaller of 80 ms and half a sixteenth-note duration. Different-pitch transition ornaments are removed only up to 80 ms; longer short notes are retained. The file-transcription path does not remove notes solely for being shorter than a sixteenth-note unit. Measured audio timing remains separate from approximate sixteenth-note notation.

Audio CLI metrics: mean supported-candidate pYIN emission score is averaged over all frames above the recovery RMS threshold; frames without a supported pitch contribute zero. Supported-pitch frame coverage is the fraction of those frames with a supported candidate. The score is not calibrated transcription accuracy, and neither metric gates process exit. The CLI reports ambiguous length inference and plausible alternatives separately.
