# Project roadmap

This page tracks remaining work across notation, MIDI import, and tone generation. It lists known gaps, not promised release dates. Keep implementation and tests as the source of truth, and update user-facing references only after behavior changes.

## MIDI import robustness

The parser handles common Standard MIDI File events and converts tracks into practice songs, but malformed-file handling needs stronger boundaries.

- **Done:** Event reads are bounded to the current track chunk; a truncated event or variable-length value is rejected instead of consuming bytes from the next chunk. Regression test: `MidiParserTest.rejectsEventThatWouldReadIntoFollowingTrack`.
- **Done:** Reject a zero time division before converting ticks to time. Regression test: `MidiParserTest.rejectsZeroPpqDivision`.
- **Done:** Validate supported MIDI formats, require format 0 to declare exactly one track, and require the declared number of tracks to match actual `MTrk` chunks.

## Notation fidelity

Current Kinko, Tozan, Chikuho, and Myōan presets are partial practice views, not complete school-specific score transcription. Preserve existing presets and persisted settings when extending them.

- Keep notation-specific glyphs and meanings isolated; do not change existing Kinko input semantics or other presets unintentionally.
- Preserve musical identity when changing notation display and test conversion, parsing, rendering, and duration/pitch edge cases relevant to each change.
- Update the relevant notation reference and UI documentation after behavior is implemented; state approximations and school- or edition-dependent limits explicitly.

## UI settings access

- **Reduce persistent settings footprint:** Replace the always-visible notation, shakuhachi length, and tone-generator controls with a cog button that opens a settings popup. Keep commonly used song and practice content prominent, make all existing settings easy to discover and accessible in the popup, and verify the layout on supported screen sizes.

## Tone generation

The existing tone generator is intentionally concise and focused on playback; keep it unchanged for that use. Add a separate, richer generator for listening to converted MIDI and exploring a song's phrasing when a suitable recording is hard to find. Treat both parts below as goals to investigate and validate, not claims of a physically exact instrument model.

1. **Validate the revised atari by listening:** The existing generator now uses a reduced, eased pitch excursion without an amplitude boost. Automated signal tests cover its range and duration; listening across notes and registers against reference recordings remains unverified.
2. **Validate and extend the sound-model prototype:** `ShakuhachiSoundModel` now provides sample-level harmonic shaping, breath envelopes, and smooth note transitions, with a generic fingering-openness control. It is not connected to playback and is not a measured air-column or bamboo model; compare rendered samples with recordings before extending or presenting it as an instrument model.
3. **Add human-performance expression:** As a separate layer over the instrument sound, interpret notation and timing into expressive choices not fully written in the score—atari, ornaments, and flourishes. Make clear that these are plausible interpretations, not authoritative school-specific readings; allow a neutral rendering for comparison.
4. **Integrate for song exploration:** Make the richer generator available separately from the existing player for converted MIDI/song playback. Check responsiveness, stable timing, resource cleanup, and that users can compare expressive and neutral playback without changing the existing focused playback experience.

## Verification

For changes to parsing, notation, or other critical logic, run focused desktop tests, `./gradlew ktlintCheck`, and `./gradlew assemble`. Test malformed MIDI cases directly; successful imports of ordinary files do not verify parser boundary handling.
