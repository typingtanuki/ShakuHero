---

id: "offline-pyin-transcription"
title: "Offline audio transcription"
revision: 6
trailingNewlines: 0
---

# Offline audio transcription

WAV/MP3 transcription scans the complete decoded recording with offline pYIN candidate extraction and temporal decoding. Real-time tuning continues to use YIN. The selected shakuhachi length maximizes supported non-meri pitch matches and prefers the requested length on ties. pYIN candidate probabilities are decoded separately from the live YIN confidence threshold; weak audible frames may use a supported pitch alternative or an adjacent decoded pitch. Normal transcription preserves REST events. For a score known to contain an uninterrupted melody, pass `--continuous-melody` (or `-PcontinuousMelody=true` to Gradle); this merges interior REST spans into the preceding note while retaining leading and trailing rests. It discards genuine interior rests, so do not use it when those rests are musically meaningful.

The CLI reports a recording-tuning estimate only when at least three distinct non-meri pitches have stable candidates within ±40 cents and their per-pitch offsets agree within 15 cents. The estimate is diagnostic and is not currently applied to pitch classification or length selection; using it during length selection increased false note events in the GOT evaluation. Instrument lengths with identical pitch tables cannot be distinguished from audio alone, so the requested length wins ties.

Brief pitch excursions between repetitions are treated as atari only up to the smaller of 80 ms and half a sixteenth-note duration. Different-pitch transition ornaments are removed only up to 80 ms; longer short notes are retained. The file-transcription path does not remove notes solely for being shorter than a sixteenth-note unit. Measured audio timing remains separate from approximate sixteenth-note notation.
