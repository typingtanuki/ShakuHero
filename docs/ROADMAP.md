# Project roadmap

Items are ordered by priority: P1 correctness and lifecycle work, P2 input validation, then P3 maintenance and product exploration. Each item links to its scope and acceptance considerations; implementation and tests remain the source of truth. Completed MIDI parser hardening is recorded in [release notes](RELEASE_NOTES.md), not as future work.

## P3 — Maintenance and product exploration

- [Clarify pitch detector state and timestamps](tasks/pitch-detector-maintenance.md) — remove dead state and define timestamp behavior; optimize only when measured.
- [Improve audio transcription pitch detection](reference/roadmap-pitch-detection.md) — establish event-level accuracy and improve boundaries, short-note handling, tempo coherence, and measured performance.
- [Improve microphone pitch detection](tasks/tone-detection-roadmap.md) — validate tuning and expected-note detection across supported devices and recordings.
- [Keep breathing within the written pulse](tasks/kinko-breath-timing.md) — distinguish breath opportunities from timed rests and phrase pauses in pulse-based exercises.
- [Model Kinko U and instrument-relative meri targets](tasks/kinko-pitch-and-u.md) — add verified note and calibration support without conflating distinct pitch identities.
- [Represent Kinko beat and subdivision semantics](tasks/kinko-score-rhythm.md) — encode beat positions, holds, silent beat points, and off-beat subdivisions.
