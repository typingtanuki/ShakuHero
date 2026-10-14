# Validate transcription BPM inputs

**Priority: P2 — input correctness**

`FluteTranscriptionEngine` derives note durations by dividing by configured BPM. Enforce valid BPM at the engine/session boundary rather than relying only on UI clamping.

## Acceptance

- Define and enforce the supported BPM range consistently with the app's controls and CLI.
- Test zero, negative, and boundary BPM values.
- Invalid configuration fails clearly instead of producing invalid note durations.
