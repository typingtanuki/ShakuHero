---

id: "audio-transcription-diagnostics"
title: "Audio transcription diagnostics"
revision: 25
trailingNewlines: 0
description: "Current evidence and limits for desktop audio-transcription validation."
quadrant: explanation
---

# Audio transcription diagnostics

## Overview

The desktop file transcriber uses pYIN-style candidate tracking for a monophonic shakuhachi-like line. Current recorded-audio regression evidence uses the three bundled GOT recordings and their human-validated notation; deterministic MIDI-to-tone roundtrips separately exercise the renderer and transcriber. GOT comparisons cover selected passages and do not establish independent alignment or general accuracy across performances.

## Supported pitch-range edge handling

YIN search bounds include the same 80-cent margin used by the final supported-pitch classifier. This keeps detector search and classification consistent near the pitch-table endpoints. Synthetic boundary regressions accept tones 18 cents beyond either endpoint as the nearest supported note and reject tones 100 cents outside. These tests cover endpoint behavior, not physical-instrument accuracy.

## Limits

GOT passage selection and score alignment are not independently verified. Lament also contains rain and thunder. Reported pitch/event metrics are diagnostic evidence, not held-out accuracy claims. MIDI-to-tone roundtrips are deterministic renderer checks, not ground truth for real performances.

Broader accuracy claims require recordings with independently checked audio-score alignment and event-level pitch, onset, release, and rest labels, evaluated on performers and sessions not used to tune the transcriber.
