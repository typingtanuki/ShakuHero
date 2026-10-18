# Project roadmap

Items are ordered by priority: P1 correctness and data safety, P2 learner practice workflows, then P3 broader pedagogy, content, and platform validation. Each item links to its scope and acceptance considerations; implementation and tests remain the source of truth. Completed work is recorded in [release notes](RELEASE_NOTES.md), not as future work.

## P2 — Learner practice workflows

- [Add Piece Learning mode](tasks/piece-learning-mode.md) — start at a chosen note; after a mistake, repeat that target three times, pause five seconds, then restart from the selected point.
- [Add passage looping and slow practice](tasks/segment-loop-slow-practice.md) — repeat a selected range at a learner-controlled tempo without changing the saved song.
- [Record and replay a learner performance](tasks/player-recording-replay.md) — replay a local take with synchronized score progress and a fade between the take and guide tone.
- [Track practice history and goals](tasks/practice-history-goals.md) — save session summaries and show progress over time.
- [Add a progressive beginner course](tasks/beginner-course.md) — turn standalone exercises into a teacher-reviewed sequence of lessons.

## P3 — Pedagogy, content, and validation

- [Add teacher-verified shakuhachi demonstrations](tasks/verified-demonstrations.md) — provide permission-cleared, real-instrument examples with source and technique context.
- [Expand instrument-specific pitch and fingering guidance](tasks/instrument-specific-pitch-fingering.md) — broaden measured targets and verified fingering alternatives while keeping fallbacks explicit.
- [Import printed scores and align recordings](tasks/score-import-alignment.md) — explore editable score recognition and alignment to audio, with uncertainty visible.
- [Improve audio transcription pitch detection](reference/roadmap-pitch-detection.md) — establish event-level accuracy and improve boundaries, short-note handling, tempo coherence, and measured performance.
- [Improve microphone pitch detection](tasks/tone-detection-roadmap.md) — validate tuning and expected-note detection across supported devices and recordings.
