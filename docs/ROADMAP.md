# Project roadmap

Items are ordered by priority: P1 correctness and data safety, P2 learner practice workflows, then P3 broader pedagogy, content, and platform validation. Each item links to its scope and acceptance considerations; implementation and tests remain the source of truth. Completed work is recorded in [release notes](RELEASE_NOTES.md), not as future work. Notation syntax, metadata headers, and playback duration semantics are documented in the [Shakuhachi notation reference](reference/shakuhachi-notation.md); audio/MIDI transcription behavior, metadata options, and desktop playback are documented in the [CLI reference](reference/cli.md).

## P2 — Learner practice workflows

- [Add Piece Learning mode](tasks/piece-learning-mode.md) — start at a chosen note; after a mistake, repeat that target three times, pause five seconds, then restart from the selected point.
- [Add a progressive beginner course](tasks/beginner-course.md) — implementation is complete; qualified-teacher review of any school-specific guidance is tracked separately.

## P3 — Pedagogy, content, and validation

- [Add teacher-verified shakuhachi demonstrations](tasks/verified-demonstrations.md) — provide permission-cleared, real-instrument examples with source and technique context.
- [Expand instrument-specific pitch and fingering guidance](tasks/instrument-specific-pitch-fingering.md) — broaden measured targets and verified fingering alternatives while keeping fallbacks explicit.
- [Validate printed-score OCR and recording alignment](tasks/score-import-alignment.md) — test with permission-cleared real score samples and complete external review before claiming edition coverage.
- [Improve audio transcription pitch detection](tasks/audio-transcription-pitch-detection.md) — establish event-level accuracy and improve boundaries, short-note handling, tempo coherence, and measured performance; see [real-recording diagnostics, including the Azuma comparison](explanations/audio-transcription-diagnostics.md) for the current corpus snapshot and accuracy gaps.
- [Improve microphone pitch detection](tasks/tone-detection-roadmap.md) — validate tuning and expected-note detection across supported devices and recordings.
