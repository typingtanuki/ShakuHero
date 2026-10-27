# MIDI import reference

This page describes the current MIDI file path. The app imports Standard MIDI files selected through the **File** tab and converts their tracks into shakuhachi practice songs.

## Parsing

`MidiParser` reads MIDI header and track chunks, then `MidiTrackParser` parses supported events. The parser recognizes note-on/note-off (including velocity-zero note-on as note-off), track/instrument names, program changes, tempo metadata (`0x51`), time-signature metadata (`0x58`), pitch bend, channel/polyphonic pressure, and selected controller values. It applies channel volume (CC7), expression (CC11), breath pressure (CC2), sustain (CC64), modulation (CC1), and portamento (CC65); RPN 0,0 sets pitch-bend sensitivity and RPN 0,1 adjusts fine tuning. During user import, unsupported performance controls and unrecognized SysEx/system events are skipped while supported notes continue through conversion. Known bank, mix, and timbre controls that do not map to the app's monophonic note data are also ignored. Bundled-song generation validates the same feature classification in strict mode and fails with the file and unsupported feature when it encounters an unsupported event. This is not a general-purpose MIDI event editor.

Each note stores its start and duration in milliseconds and, for PPQ timing, in sixteenth-note units. Tempo events are collected across tracks and used to convert tick positions to elapsed time, including tempo changes during a note. Files using SMPTE time division are rejected with an unsupported-format error; only PPQ timing is currently accepted.

Rounded note durations outside the nonnegative `Int` millisecond range are rejected during parsing rather than narrowed to invalid timing.

Track and channel note groups are converted independently. A track with no notes is omitted. The time signature is taken from its parsed metadata; files without it default to 4/4.

## Track selection and conversion

For each candidate track, the converter:

1. Resolves overlapping notes into a monophonic line, favoring active notes by velocity, then duration and proximity to the previous pitch.
2. Merges touching repeated pitches and limits overlaps where necessary.
3. Rejects lines with fewer than ten converted events or only one repeated pitch.
4. Maps MIDI semitone intervals onto the app's Ro-to-Hi notes and Otsu/Kan/Dai-kan register model. Meri and dai-meri use the same one- and two-semitone intervals as other app notation views. The converter scores fingering changes, partial-hole use, meri variants, and register changes to choose a low-cost mapping, and tests instrument lengths using those shared intervals; it does not infer a school-specific tone mapping.
5. Quantizes playable note durations to the nearest supported sixteenth-unit duration: 1, 2, 3, 4, 6, 8, 12, 16, or 24. Gaps can become rests. Converted event onsets and durations are also retained on the sixteenth-unit grid for source-timed playback and notation; sub-sixteenth positions are rounded, and very short events occupy at least one unit.

Hero and Challenge machine playback wait through leading silence before the first source-timed MIDI note, as well as gaps between later notes.

When instrument names are present, track candidates are prioritized in this order: Shakuhachi; Japanese instruments such as Shamisen or Koto; wind instruments; synths; then other eligible tracks. If a higher-priority group is present, lower-priority groups are not offered. Imported results are listed for the user to select.

This conversion preserves a playable contour where possible, not the original instrument's fingering or every aspect of a polyphonic arrangement. The resulting note/register assignment is an approximation.

## Time signature and measures

MIDI time-signature metadata is stored with the imported song and shown in the song settings. The Western view uses the stored measure length to draw measure lines and tie note segments across boundaries. Imported MIDI also derives Kinko-style beat points from that meter: the first point is a downbeat at time zero, mid-beat points are upbeats, and a point is marked silent when no playable note begins there. Meter changes restart the derived grid at their event positions. This is a rhythmic inference for display, not evidence that the MIDI author intended Kinko marks. Text-entered songs use 4/4. See [Time signatures](time-signatures.md) for the internal unit and limitations.

## Built-in MIDI resources

Bundled MIDI source files are converted into a serialized `ShakuhachiSong` catalog by the `generateBundledSongs` Gradle task. Only the generated catalog is packaged in Android and desktop apps; source MIDI files remain build/test inputs. User-selected MIDI imports still use the runtime parser and converter; they do not require copying a file into a special folder.
