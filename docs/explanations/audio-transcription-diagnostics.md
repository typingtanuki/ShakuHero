---

id: "audio-transcription-diagnostics"
title: "Audio transcription diagnostics"
revision: 39
trailingNewlines: 0
description: "Current desktop transcription evidence, historical GOT comparisons, and validation limits."
quadrant: explanation
---

# Audio transcription diagnostics

## Overview

The desktop file transcriber uses pYIN-style candidate tracking for a monophonic shakuhachi-like line. Archived real-recording evidence came from three formerly bundled GOT recordings and their human-validated notation. Those WAVs and file-backed regression tests have been removed; the comparisons below are historical and cannot be rerun from this checkout. Deterministic MIDI-to-tone roundtrips separately exercise the renderer and transcriber.

## Supported pitch-range edge handling

YIN search bounds include the same 80-cent margin used by the final supported-pitch classifier. This keeps detector search and classification consistent near the pitch-table endpoints. Synthetic boundary regressions accept tones 18 cents beyond either endpoint as the nearest supported note and reject tones 100 cents outside. These tests cover endpoint behavior, not physical-instrument accuracy.

## Limits

GOT passage selection and score alignment are not independently verified. Lament also contains rain and thunder. Reported pitch/event metrics are diagnostic evidence, not held-out accuracy claims. MIDI-to-tone roundtrips are deterministic renderer checks, not ground truth for real performances.

Broader accuracy claims require recordings with independently checked audio-score alignment and event-level pitch, onset, release, and rest labels, evaluated on performers and sessions not used to tune the transcriber.
