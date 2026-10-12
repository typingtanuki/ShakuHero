# Release notes

## Unreleased

- Added Tozan notation support, including text conversion, register markers, duration and measure rendering, breath/ornament marks, and persisted notation settings.
- Expanded Chikuho notation rendering with core glyphs, register markers, proportional duration branches, measured rests, and breath/ornament marks; added a Myōan Taizan-ha preset and alternate number display.
- Improved MIDI-to-shakuhachi pitch mapping and added selectable school-specific tone mapping and fit recommendations.
- Improved audio transcription tempo use and pitch detection, reducing false candidates and isolated pitch excursions while adding measured timing, duration, and transient-filter tests.
- Hardened MIDI parsing by rejecting malformed track-boundary events, zero time division, unsupported formats, invalid format-0 track counts, and mismatches between declared and actual tracks.
- Reduced persistent playback-settings clutter by moving controls into a settings popup.
