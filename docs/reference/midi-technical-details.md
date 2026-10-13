# MIDI import reference

This page describes the current MIDI file path. The app imports Standard MIDI files selected through the **File** tab and converts their tracks into shakuhachi practice songs.

## Parsing

`MidiParser` reads MIDI header and track chunks, then `MidiTrackParser` parses supported events. The parser recognizes note-on/note-off (including velocity-zero note-on as note-off), track/instrument names, program changes, tempo metadata (`0x51`), time-signature metadata (`0x58`), pitch bend, channel/polyphonic pressure, and selected controller values. Controller and expression values are attached to note data where the model supports them; this is not a general-purpose MIDI event editor.

Each note stores its start and duration in milliseconds and, for PPQ timing, in sixteenth-note units. Tempo events are collected across tracks and used to convert tick positions to elapsed time, including tempo changes during a note. Files with SMPTE division currently fall back to a default PPQ division, so that timing is approximate.

Track and channel note groups are converted independently. A track with no notes is omitted. The time signature is taken from its parsed metadata; files without it default to 4/4.

## Track selection and conversion

For each candidate track, the converter:

1. Resolves overlapping notes into a monophonic line, favoring active notes by velocity, then duration and proximity to the previous pitch.
2. Merges touching repeated pitches and limits overlaps where necessary.
3. Rejects lines with fewer than ten converted events or only one repeated pitch.
4. Maps MIDI semitone intervals onto the app's Ro-to-Hi notes and Otsu/Kan/Dai-kan register model. Meri and dai-meri use the same one- and two-semitone intervals as other app notation views. The converter scores fingering changes, partial-hole use, meri variants, and register changes to choose a low-cost mapping, and tests instrument lengths using those shared intervals; it does not infer a school-specific tone mapping.
5. Quantizes note durations to the nearest supported sixteenth-unit duration: 1, 2, 3, 4, 6, 8, 12, 16, or 24. Gaps can become rests.

When instrument names are present, track candidates are prioritized in this order: Shakuhachi; Japanese instruments such as Shamisen or Koto; wind instruments; synths; then other eligible tracks. If a higher-priority group is present, lower-priority groups are not offered. Imported results are listed for the user to select.

This conversion preserves a playable contour where possible, not the original instrument's fingering or every aspect of a polyphonic arrangement. The resulting note/register assignment is an approximation.

## Time signature and measures

MIDI time-signature metadata is stored with the imported song and shown in the song settings. The Western view uses the stored measure length to draw measure lines and tie note segments across boundaries. Text-entered songs use 4/4. See [Time signatures](time-signatures.md) for the internal unit and limitations.

## Built-in MIDI resources

Bundled MIDI files are converted into a serialized `ShakuhachiSong` catalog by the `generateBundledSongs` Gradle task. Android and desktop load this catalog at runtime instead of parsing each bundled MIDI file during startup. User-selected MIDI imports still use the runtime parser and converter; they do not require copying a file into a special folder.
