---

id: "offline-audio-transcription"
title: "Offline audio transcription"
revision: 4
trailingNewlines: 0
---

# Offline audio transcription

WAV/MP3 transcription remains available through the desktop CLI; the app does not provide audio import or a review editor. WAV/MP3 file transcription buffers the decoded sample stream and runs PyinPitchDetector across the complete recording. It retains multiple per-window candidates and decodes a sequence with a Viterbi pass; this offline path does not replace YinPitchDetector for live tuning. Automatic length inference scores all represented pitches, including meri and dai-meri, by supported-frame count and mean pitch error; the CLI accepts a known flute length with `--length`; `--auto-length` selects automatic inference. Near-tied length hypotheses remain visible as ambiguity rather than being forced to the preferred flute. FluteTranscriptionEngine groups the selected pitch sequence into notes. Default transcription preserves detected rests, short pitch excursions, meri shifts, and ornaments; explicit aggressive cleanup applies the short-event filters. The desktop transcription CLI and app imports share this file-transcription path.
