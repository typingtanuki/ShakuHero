---

id: "bad-transcription-review-samples"
title: "Reviewing low-confidence transcription excerpts"
revision: 3
trailingNewlines: 0
---

# Reviewing low-confidence transcription excerpts

The transcription-review excerpts are no longer selectable in Tools → Annotation; the picker now contains only the three GOT recordings. Their source-pair, review-window, and clip-hash metadata remain test fixtures in `composeApp/src/commonTest/kotlin/com/shaku/hero/viewmodel/AnnotationReviewSampleCatalog.kt`, with excerpts retained for regression and benchmark tests.

The original low-confidence sample set used the current bad-notation manifest and required an exact source-recording match plus a current `shakuhachi solo` label in `audio-labels.csv`. Manifest confidence is a ranking value, not a transcription-accuracy score.

For each excerpt, the continuous-melody transcriber identifies a six-second region with the most events whose detector support is below 0.5; clips include up to four seconds of context on each side when available. `media/annotation-review/manifest.csv` records source labels, source/notation filenames, hashes, clip/focus times, and support diagnostics. Full source recordings are not bundled.

These are candidate passages for review, not confirmed errors. Detector support is a review hint, not a probability or correctness score.
