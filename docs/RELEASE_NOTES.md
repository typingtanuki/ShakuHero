# Release notes

## Unreleased

- Removed selectable tone mapping because all notation presets use the same pitch targets; saved notation settings now use the shared mapping.
- Experimental Interpretive playback now gently tapers sustained notes, reaching a one-third reduction at four whole notes while leaving whole-note-length sounds at full volume.
- All playback styles add a half-note phrase-end breath after more than three whole notes of net note duration; shorter rests subtract from the count and rests longer than a half note reset it. These pauses are included in guide and play-along timing and shown as thicker dotted lines.
- Move playback tone-generator selection into the Song settings popup.
- Prevent output-buffer latency from adding a silent delay after every Hero or Challenge note, preserving the selected tempo.
- Keep song playback controls visible on narrow screens by separating them from the title toolbar.
- Added Neutral and experimental Interpretive song rendering; the song-only expressive layer preserves focused playback, while corpus comparison keeps the unvalidated sound-model prototype out of playback.
- Stop Hero playback immediately on stop/navigation and release microphone resources directly during cleanup before cancelling the processing scope.
- Added multi-track MIDI regression coverage for independent note parsing across differently sized track chunks; existing bounds checks reject malformed cross-track events.
- Run tone generation alongside playback progress timing so note boundaries and visual progress advance together, including output latency.
- Reject MIDI files with SMPTE time division rather than silently interpreting their ticks as PPQ.
- Added project-local documentation and roadmap-execution skills and linked them from contributor guidance.
- Added Tozan notation support, including text conversion, register markers, duration and measure rendering, breath/ornament marks, and persisted notation settings.
- Expanded Chikuho notation rendering with core glyphs, register markers, proportional duration branches, measured rests, and breath/ornament marks; added a Myōan Taizan-ha preset and alternate number display.
- Improved MIDI-to-shakuhachi pitch mapping and added selectable school-specific tone mapping and fit recommendations.
- Improved audio transcription tempo use and pitch detection, reducing false candidates and isolated pitch excursions while adding measured timing, duration, and transient-filter tests.
- Hardened MIDI parsing by rejecting malformed track-boundary events, zero time division, unsupported formats, invalid format-0 track counts, and mismatches between declared and actual tracks.
- Put song settings in the page toolbar during selection and playback, made the popup scrollable, and applied the Android status-bar inset so app content stays clear of system icons.
- Bundled MIDI songs are converted into a serialized catalog at build time and loaded without runtime MIDI conversion. User-selected MIDI files continue to use the runtime import path.
- Atari guide-tone re-articulation now uses a reduced, eased pitch excursion without an artificial amplitude boost; this has automated signal tests but has not been compared by listening against reference performances.
- Added a standalone shared shakuhachi sound-model prototype with harmonic shaping, breath envelope, and smooth pitch transitions. It is not wired into playback or validated against recordings.
- Corrected Kinko meri playback to use the note's length-relative interval and gave uncalibrated Tozan meri notes an interval-based playback fallback.
- Added a selectable KSK preset that retains its identity while reusing Kinko notation and pitch behavior.
- Restored the Android launcher icon using the ShakuHero mark for adaptive and legacy launcher sizes.
- Unified meri and dai-meri pitch intervals across notation presets: one and two equal-tempered semitones below their base notes. Tozan calibrations remain optional overrides for meri/dai-meri and are still required for kari.
- Simplified MIDI import to fit lengths using shared pitch intervals instead of scoring equivalent school tone mappings.
- Updated GitHub Actions to use JDK 25, matching the Android Java compilation target.
- Release Android microphone capture resources when startup fails, preventing a failed `AudioRecord` from being held until a later retry.
- Stop the Android tone player's audio thread and release its track when the app closes; lazily restart it on the next playback request.
- Add a live notation-review editor for audio transcriptions and manual notation entry, and track a separate roadmap task for local song saving and sharing.
- Enforce the supported 40–120 BPM range for audio transcription config and CLI input; clamp automatically detected tempo estimates to that range.
- Show a live notation preview directly in the String input tab while preserving one-step song loading.
- Save MIDI- and notation-string imports under a user-entered title, filter the Songs list by bundled or user-created source, and delete manually saved songs.
- Share selected songs as lossless notation text with Android's native share chooser and desktop clipboard export.
- Preserve MIDI channel-volume and expression changes through playback and show dynamic changes in notation tremolo-line amplitude.
- Add persistent notation font and size controls, including readable and platform cursive choices and synchronized scaling across notation views.
