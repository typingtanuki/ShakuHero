# Synchronize playback visual progress, sound, and rhythm

**Priority: P1 — playback correctness**

Make note progress advance at a constant rate and align it with generated tones and song rhythm. Use a single playback timing source for note boundaries and UI progress.

## Acceptance

- Progress follows elapsed playback time across notes, rests, pauses, and resumes.
- Generated tone start/stop timing stays aligned with displayed note progress.
- Add deterministic tests for timing transitions without relying on wall-clock sleeps where possible.
