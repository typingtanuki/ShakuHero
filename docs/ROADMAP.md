# Project roadmap

Future work is listed alphabetically by task title. Each item links to its scope and acceptance considerations; implementation and tests remain the source of truth. Completed MIDI parser hardening is recorded in [release notes](RELEASE_NOTES.md), not as future work.

- [Add richer song tone generation](tasks/richer-tone-generation.md) — investigate a separate expressive sound path for song exploration without changing focused guide-tone playback.
- **High priority:** [Synchronize playback visual progress, sound, and rhythm](tasks/playback-synchronization.md) — make note progress advance at a constant rate and align it with generated tones and song rhythm.
- [Improve audio transcription pitch detection](reference/roadmap-pitch-detection.md) — establish event-level accuracy and improve boundaries, short-note handling, tempo coherence, and measured performance.
- [Improve microphone pitch detection](tasks/tone-detection-roadmap.md) — validate tuning and expected-note detection across supported devices and recordings.
