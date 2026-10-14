# Synchronize playback visual progress, sound, and rhythm

**Priority:** High

## Problem

During song playback, the progress indicator behind the current note does not move at a constant speed within the note and can fall out of sync with both the tone generator and the song rhythm.

## Scope

Investigate and correct the shared playback timing so note visualization, generated tones, and rhythmic timing use a consistent timeline. Preserve the intended note durations and rests across tempo and time-signature settings.

## Acceptance criteria

- The progress indicator advances uniformly over each note's duration.
- Visual note transitions, tone changes, and rhythmic boundaries occur in sync.
- Timing remains consistent across different note lengths, tempo settings, and rests.
- Add regression tests for playback timing and progress calculations.
