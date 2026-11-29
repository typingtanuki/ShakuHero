---

id: "quiet-pitched-inhale-artifacts"
title: "Quiet pitched inhale artifacts"
revision: 1
trailingNewlines: 0
---

# Quiet pitched inhale artifacts

Only the confidence-enabled offline file-transcription path applies an added low-level-island check after note finalization. It converts a pitched event to REST only when its measured duration is at most 350 ms, it is directly between REST events, and its mean event RMS is at most 10% of the quieter of the nearest surrounding played pitches; adjacent rests are merged with their measured durations preserved.

This handles user-labeled Review 17 event 6 (RI_DM/DAI_KAN, a short inhale that split one rest). Reviews 18 event 5 and 19 event 7 were confirmed acceptable fading-tail rests and are covered by regressions that keep them. This is a narrow heuristic, not breath detection: a genuinely quiet, short played note in the same context could be removed. Whole-track Shadows duration comparison remains four REST events against a score reference of one even after the confirmed inhale is merged; do not suppress other rests to satisfy this diagnostic alone.
