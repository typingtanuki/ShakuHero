---

id: "bad-transcription-review-samples"
title: "Reviewing low-confidence transcription excerpts"
revision: 2
trailingNewlines: 0
---

# Reviewing low-confidence transcription excerpts

Search for `Review` in Tools → Annotation to open the ten short excerpts. The list ranks the ten lowest-confidence entries from the current bad-notation manifest after requiring an exact source-recording match and a current `shakuhachi solo` label in `audio-labels.csv`. All 43 current bad-notation entries have a matching recording and solo label; older review items that no longer meet the source/notation match were removed. Manifest confidence is a ranking value, not a transcription-accuracy score.

For each selected recording, the app continuous-melody transcriber identifies a six-second region containing the greatest number of events with detector support below 0.5. The clip includes up to four seconds of source context on either side, shortened at recording edges. `media/annotation-review/manifest.csv` records source labels, exact notation/source filenames, source and clip hashes, clip and focus times, and event-support diagnostics. The full source recordings are not bundled.

These are candidate passages for human review, not confirmed errors. Event detector support is a review hint, not a probability or correctness score. Compare the generated events against the audio and the named notation before drawing conclusions.
