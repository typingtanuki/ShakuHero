---

id: "quiet-pitched-inhale-artifacts"
title: "Quiet pitched inhale artifacts"
revision: 2
trailingNewlines: 0
---

# Quiet pitched inhale artifacts

Only the confidence-enabled offline file-transcription path applies an added low-level-island check after note finalization. It converts a pitched event to REST only when its measured duration is at most 350 ms, it is directly between REST events, and its mean event RMS is at most 10% of the quieter of the nearest surrounding played pitches; adjacent rests are merged while preserving their measured durations.

This narrow rule may suppress a genuinely quiet short note in the same context. It is not breath detection and does not justify suppressing other rests; inspect the audio and notation when the distinction matters.
