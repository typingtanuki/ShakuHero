# Project roadmap

Items are ordered by priority: P1 correctness and lifecycle work, P2 input validation, then P3 maintenance and product exploration. Each item links to its scope and acceptance considerations; implementation and tests remain the source of truth. Completed MIDI parser hardening is recorded in [release notes](RELEASE_NOTES.md), not as future work.

## P3 — Maintenance and product exploration

- [Clarify pitch detector state and timestamps](tasks/pitch-detector-maintenance.md) — remove dead state and define timestamp behavior; optimize only when measured.
- [Add richer song tone generation](tasks/richer-tone-generation.md) — investigate a separate expressive sound path without changing focused guide-tone playback.
- [Improve audio transcription pitch detection](reference/roadmap-pitch-detection.md) — establish event-level accuracy and improve boundaries, short-note handling, tempo coherence, and measured performance.
- [Improve microphone pitch detection](tasks/tone-detection-roadmap.md) — validate tuning and expected-note detection across supported devices and recordings.
- [Save and share imported tracks](tasks/save-and-share-imported-tracks.md) — named local saves, deletion, and source filtering are implemented; portable export through the platform share feature remains.
