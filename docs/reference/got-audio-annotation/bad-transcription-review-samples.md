---

id: "bad-transcription-review-samples"
title: "Reviewing low-confidence transcription excerpts"
revision: 1
trailingNewlines: 0
---

# Reviewing low-confidence transcription excerpts

Search for `Review` in Tools → Annotation to open the ten short excerpts. The list is ordered by the ascending `confidence` value in the bad-notation manifest. Each clip comes from the recording named for its bad notation entry; `media/annotation-review/manifest.csv` records source and notation filenames, source/clip hashes, source time range, and how the candidate window was selected.

For each recording, ShakuHero's continuous-melody transcription was used to find a six-second region with the most events below the existing 0.5 detector-support threshold. Up to four seconds of source audio on either side are retained as context (the opening Showaraku excerpt has no lead-in). This identifies candidate passages for listening, not confirmed transcription errors: manifest ranking scores and detector support are not calibrated error probabilities, and generated event numbers are not notation-file note numbers.

Selecting a clip runs the normal annotation pipeline on that excerpt and creates a resumable local draft. Correct the generated timeline as needed. Use **Save / Load** to copy the annotation text for later review; no human score is supplied as a reference lane. The original source recordings and bad-notation files remain outside ShakuHero and are not modified.
