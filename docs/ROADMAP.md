# Project roadmap

Items are ordered by priority: P1 correctness and lifecycle work, P2 input validation, then P3 maintenance and product exploration. Each item links to its scope and acceptance considerations; implementation and tests remain the source of truth. Completed MIDI parser hardening is recorded in [release notes](RELEASE_NOTES.md), not as future work.

## P1 — Correctness and reliability

- [Handle SMPTE MIDI timing](tasks/smpte-midi-timing.md) — implement timing conversion or reject unsupported SMPTE division clearly.
- [Synchronize playback visual progress, sound, and rhythm](tasks/playback-synchronization.md) — align note progress with generated tones and song rhythm.
- [Verify MIDI track-boundary handling](tasks/midi-track-boundaries.md) — reproduce or rule out the suspected multi-track boundary issue and add regression coverage.
- [Make ViewModel audio cleanup reliable](tasks/viewmodel-audio-cleanup.md) — stop playback and capture resources reliably during shutdown and navigation.

## P2 — Input correctness

- [Validate transcription BPM inputs](tasks/transcription-bpm-validation.md) — enforce valid tempo at the transcription boundary.

## P3 — Maintenance and product exploration

- [Clarify pitch detector state and timestamps](tasks/pitch-detector-maintenance.md) — remove dead state and define timestamp behavior; optimize only when measured.
- [Evaluate an audio transcription review step](tasks/transcription-review-workflow.md) — establish whether users need to inspect or correct imported transcriptions.
- [Add richer song tone generation](tasks/richer-tone-generation.md) — investigate a separate expressive sound path without changing focused guide-tone playback.
- [Improve audio transcription pitch detection](reference/roadmap-pitch-detection.md) — establish event-level accuracy and improve boundaries, short-note handling, tempo coherence, and measured performance.
- [Improve microphone pitch detection](tasks/tone-detection-roadmap.md) — validate tuning and expected-note detection across supported devices and recordings.
