# MIDI import reference

This page describes the current MIDI file path. The app imports Standard MIDI files selected through the **File** tab and converts their tracks into shakuhachi practice songs.

## Parsing

`MidiParser` reads MIDI header and track chunks, then `MidiTrackParser` parses supported events. The parser recognizes note-on/note-off (including velocity-zero note-on as note-off), track/instrument names, program changes, tempo metadata (`0x51`), time-signature metadata (`0x58`), pitch bend, channel/polyphonic pressure, and selected controller values. It applies channel volume (CC7), expression (CC11), breath pressure (CC2), sustain (CC64), modulation (CC1), and portamento (CC65); RPN 0,0 sets pitch-bend sensitivity and RPN 0,1 adjusts fine tuning. During user import, unsupported performance controls and unrecognized SysEx/system events are skipped while supported notes continue through conversion. Known bank, mix, and timbre controls that do not map to the app's monophonic note data are also ignored. Bundled-song generation validates the same feature classification in strict mode and fails with the file and unsupported feature when it encounters an unsupported event. This is not a general-purpose MIDI event editor.

The chunk scanner skips non-`MTrk` chunks while locating the number of tracks declared in the header and validates every chunk length before advancing.

Each note stores its start and duration in milliseconds and, for PPQ timing, in sixteenth-note units. Tempo events are collected across tracks and used to convert tick positions to elapsed time, including tempo changes during a note. Files using SMPTE time division are rejected with an unsupported-format error; only PPQ timing is currently accepted.

Rounded note durations outside the nonnegative `Int` millisecond range are rejected during parsing rather than narrowed to invalid timing.

Track and channel note groups are converted independently. A track with no notes is omitted. The time signature is taken from its parsed metadata; files without it default to 4/4.

## Track selection, instrument length, and pitch mapping

The import path parses each MIDI track and channel as a separate candidate. General MIDI channel 10 (zero-based channel 9) is always excluded from pitched candidates. For other channels, the instrument label reflects the program active at the latest note onset; a later program change with no following note does not relabel earlier notes. Tracks with explicitly unsupported instrument families or no valid shakuhachi mapping are also skipped. Unnamed or otherwise eligible instruments may still be considered.

In **Best fit across flute lengths** mode, ShakuHero evaluates every supported shakuhachi length; **Use selected Shakuhachi Length** evaluates only the chosen length. In best-fit mode, 1.8 shaku is evaluated first and wins an exact score tie. Each length uses its standard RO MIDI pitch as an anchor; a mapped note's expected MIDI pitch is the RO anchor plus the app note's semitone interval and the register offset. Nominal pitch matching uses the unbent MIDI note number; pitch bend remains an expression value for guide playback and MIDI export. This is equal-tempered matching; the converter does not estimate the physical flute's calibration or infer a school-specific note table.

The note sequence is mapped by dynamic programming over candidate note/register pairs. This keeps the pitch contour while assigning playable app fingerings. Its internal cost has distinct terms:

| Cost term | Current rule |
|---|---|
| Absolute pitch error | `100 × absolute MIDI-semitone error` for each note, measured against the unbent MIDI note number; pitch bend remains a playback/export expression. |
| Note/register fingering cost | Otsu 0, Kan 6, Dai-kan 40; add 4 for meri or 12 for dai-meri. |
| Transition cost | Add 2 per changed hole state, 1 for each partially closed state in the adjacent fingerings, and 6 for a register change. |
| Sequence complexity | Average per-note penalty: Kan register changes 5, Dai-kan 100, meri 3, dai-meri 15; rounded to an integer. |

These are implementation weights, not measured physical effort or a musician-validated difficulty scale. The path cost selects a note sequence for one length. The reported `fitScore` sums only absolute pitch error. **Best fit across flute lengths** selects the length with the lowest `fitScore`, preferring 1.8 shaku on ties; the import UI can instead use the selected Shakuhachi Length. No minimum event count or pitch variation is required, though a track still needs a supported shakuhachi pitch fit.

## Monophonic extraction and event cleanup

Each candidate track/channel can be polyphonic. The converter sweeps note-on and note-off boundaries and chooses one active note for each segment. The choice is ordered by higher velocity, then longer note duration, then closeness to the previously selected pitch, then higher MIDI pitch. When the same source note spans an event boundary, adjacent segments are joined. By default, touching same-pitch MIDI events remain separate notes so each reattack is retained. The explicit **Merge touching repeated notes** option combines those events; overlapping same-pitch spans are still merged to keep the output monophonic.

Overlaps are shortened at the next selected note's onset so the output line does not overlap. A positive gap between selected notes becomes a REST event. The converter does not reconstruct a multi-instrument arrangement or choose a separate simultaneous line for each instrument.

## Tempo and duration conversion

The MIDI parser accepts PPQ (ticks per quarter note) timing. It integrates tempo events in tick order to calculate note start/end milliseconds, including a tempo change inside a note; SMPTE time division is rejected. The file's tempo map is retained as song tempo changes, with a default of 120 BPM when no tempo event is present. Meter and meter changes are also retained; absent meter defaults to 4/4.

For quantized note values, one quarter note is four sixteenth units. Each note duration is rounded to the nearest supported value: 1, 2, 3, 4, 6, 8, 12, 16, or 24 units; a sub-unit event occupies at least one unit. If every converted note is shorter than four units, all note values are repeatedly doubled until at least one reaches four units. This is a notation-scale normalization, not a tempo change.

The converter separately retains each event's onset and duration on an integer sixteenth-unit source grid in `KinkoScoreTiming`. Tick positions not on that grid are rounded. This source timing, tempo map, and meter metadata are distinct from the simplified note-duration value; the MIDI renderer can therefore preserve source event spacing even when displayed note values are quantized. MIDI-imported beat points are derived from meter and note onsets for Kinko-style display; they are a display grid, not source-authored Kinko timing.

## Candidate ranking and output

Eligible tracks are retained as separate candidates, ordered by instrument family (Shakuhachi; Shamisen or Koto; brass, reed, pipe, or harmonica; synth; then other eligible instruments), pitch-fit score, and source order. The app shows track/channel labels, recommendation rationale, fit score, and the selected flute length. Its MIDI options preserve attacks or explicitly merge touching repeats, and choose best-fit or the selected Shakuhachi Length; changing an option re-converts the current file for preview. The app lets users audition candidates and reports why unsuitable tracks were skipped. The desktop CLI lists candidates with `--list-tracks` and exports the recommended first candidate by default; `--track <number>` selects a 1-based candidate from that list. MIDI output is readable notation by default; `--lossless` writes `@ShakuHeroSong/1`, preserving the selected candidate's tempo/meter maps, source-grid timing, and expression in authoritative JSON. The generated bundled-song catalog intentionally keeps only candidates from the highest-priority instrument family. See [command-line interfaces](cli.md#end-user-audio-and-midi-transcription-cli).

MIDI conversion can retain velocity and selected expression data. The `disableVolume` CLI option omits starting-volume and fade/crescendo transcription; it does not disable every independent MIDI control such as pitch bend or vibrato. See [notation text syntax](shakuhachi-notation.md#text-input-grammar) for which dynamics can be represented in the text format.

For guide playback, a zero MIDI release velocity uses the normal release envelope. Low positive velocities can lengthen the release, but its nominal duration is capped at 300 ms so it cannot ring for seconds through a rest.

The result is a playable monophonic approximation, not preservation of source instrument fingerings, all polyphonic parts, or arbitrary MIDI expression. For WAV/MP3-to-notation behavior, see [offline audio-to-notation conversion](audio-to-notation-conversion.md).

## Time signature and measures

MIDI time-signature metadata is stored with the imported song and shown in the song settings. The Western view uses the stored measure length to draw measure lines and tie note segments across boundaries. Imported MIDI also derives Kinko-style beat points from that meter: the first point is a downbeat at time zero, mid-beat points are upbeats, and a point is marked silent when no playable note begins there. Meter changes restart the derived grid at their event positions. This is a rhythmic inference for display, not evidence that the MIDI author intended Kinko marks. Text-entered songs use 4/4. See [Time signatures](time-signatures.md) for the internal unit and limitations.

## Built-in MIDI resources

Bundled MIDI source files are converted into a serialized `ShakuhachiSong` catalog by the `generateBundledSongs` Gradle task. Only the generated catalog is packaged in Android and desktop apps; source MIDI files remain build/test inputs. User-selected MIDI imports still use the runtime parser and converter; they do not require copying a file into a special folder.
