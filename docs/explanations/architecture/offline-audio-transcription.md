---

id: "offline-audio-transcription"
title: "Offline audio transcription"
revision: 1
trailingNewlines: 0
---

# Offline audio transcription

WAV/MP3 file transcription buffers the decoded sample stream and runs PyinPitchDetector across the complete recording. It retains multiple per-window candidates and decodes a sequence with a Viterbi pass; this offline path does not replace YinPitchDetector for live tuning. Candidate pitches are scored against each supported shakuhachi length non-meri pitch table, selecting the length with the most frame matches and preferring the requested length on ties. FluteTranscriptionEngine groups the selected pitch sequence into notes and removes short pitch excursions and ornaments before notation review. The desktop transcription CLI and app imports share this file-transcription path.
