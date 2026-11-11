---

id: "offline-pyin-transcription"
title: "Offline audio transcription"
revision: 3
trailingNewlines: 0
---

# Offline audio transcription

WAV/MP3 transcription scans the complete decoded recording with offline pYIN candidate extraction and temporal decoding. Real-time tuning continues to use YIN. The selected shakuhachi length maximizes supported non-meri pitch matches and prefers the requested length on ties. pYIN candidate probabilities are decoded separately from the live YIN confidence threshold; weak audible frames may use a supported pitch alternative or an adjacent decoded pitch. Normal transcription preserves REST events. For a score known to contain an uninterrupted melody, pass `--continuous-melody` (or `-PcontinuousMelody=true` to Gradle); this merges interior REST spans into the preceding note while retaining leading and trailing rests. It discards genuine interior rests, so do not use it when those rests are musically meaningful.

Brief pitch excursions up to 200 ms between sustained repetitions are treated as atari. Different-pitch transition ornaments are removed only up to 80 ms; longer short notes are retained. The file-transcription path does not remove notes solely for being shorter than a sixteenth-note unit. Measured audio timing remains separate from approximate sixteenth-note notation.
