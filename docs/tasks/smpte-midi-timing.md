# Handle SMPTE MIDI timing

**Priority: P1 — correctness**

`MidiParser` currently replaces SMPTE division with 480 PPQ. Implement SMPTE tick-to-time conversion, or reject SMPTE files clearly rather than silently assigning incorrect timing.

## Acceptance

- Add fixtures for supported SMPTE frame rates and ticks per frame, or tests for a clear rejection path.
- Preserve PPQ tempo-map behavior.
- Verify note start times and durations against known values.
