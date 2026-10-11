# Project roadmap

This page tracks remaining work across notation and MIDI import. It lists known gaps, not promised release dates. Keep implementation and tests as the source of truth, and update user-facing references only after behavior changes.

## MIDI import robustness

The parser handles common Standard MIDI File events and converts tracks into practice songs, but malformed-file handling needs stronger boundaries.

- **Done:** Event reads are bounded to the current track chunk; a truncated event or variable-length value is rejected instead of consuming bytes from the next chunk. Regression test: `MidiParserTest.rejectsEventThatWouldReadIntoFollowingTrack`.
- Reject a zero PPQ division before converting ticks to time. Add a regression test confirming the parser reports an invalid file instead of returning unusable timing.
- Validate the MIDI header format and track count against supported file structure, with focused tests for invalid or inconsistent headers.

## Notation fidelity

Current Kinko, Tozan, Chikuho, and Myōan presets are partial practice views, not complete school-specific score transcription. Preserve existing presets and persisted settings when extending them.

- Keep notation-specific glyphs and meanings isolated; do not change existing Kinko input semantics or other presets unintentionally.
- Preserve musical identity when changing notation display and test conversion, parsing, rendering, and duration/pitch edge cases relevant to each change.
- Update the relevant notation reference and UI documentation after behavior is implemented; state approximations and school- or edition-dependent limits explicitly.

## Verification

For changes to parsing, notation, or other critical logic, run focused desktop tests, `./gradlew ktlintCheck`, and `./gradlew assemble`. Test malformed MIDI cases directly; successful imports of ordinary files do not verify parser boundary handling.
