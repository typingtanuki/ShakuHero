# Verify MIDI track-boundary handling

**Priority: P1 — correctness**

Confirm multi-track MIDI parsing respects each track's bounds and that the shared reader's limit is correctly replaced for each parse. The earlier review flagged this as a possible defect; `MidiTrackParser.parse` sets the limit on each invocation, so reproduce the failure before changing code.

## Acceptance

- Add or update a multi-track fixture/test that parses each track and its notes independently.
- Confirm malformed events cannot consume bytes beyond their track chunk.
- Fix only a reproduced defect; retain passing single-track and malformed-input coverage.
