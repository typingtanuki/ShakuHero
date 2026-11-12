# Time-signature reference

A `TimeSignature` stores a numerator, denominator, and measure length in sixteenth-note units. The app uses this metadata primarily for display and measure layout; it does not provide a full rhythm editor.

## Defaults and sources

| Song source | Default or source of meter |
|---|---|
| MIDI import | Parsed MIDI time-signature metadata; 4/4 if absent |
| Notation-string import | 4/4 |
| Built-in song | Song's configured meter, generally 4/4 |

The meter is shown in the Hero playback settings. The current Challenge screen hides the marker; this does not change the song's meter.

## Internal duration unit

Note durations use sixteenth-note units. The measure size is calculated as:

```text
sixteenthNotesPerMeasure = numerator × (16 / denominator)
```

Examples: 4/4 = 16 units, 3/4 = 12 units, and 6/8 = 12 units. Playback interprets four duration units as a quarter-note duration at the selected BPM. MIDI tempo changes affect conversion from MIDI ticks to time, but Hero's playback tempo is controlled by the BPM setting.

## Rendering

The Western staff view places measure bars at boundaries derived from cumulative note and rest durations. Notes that cross a boundary are drawn as tied segments while still interacting as one source note. The app's Kinko- and Chikuho-style card views do not render equivalent measure-bar notation. Phrase-end markers are a separate notation element and should not be confused with calculated meter boundaries.

The model derives measure units with integer arithmetic and is intended for conventional denominators representable in sixteenth-note units. MIDI-imported meter changes are retained and applied by measure-boundary calculations; this is not a complete notation engine for arbitrary denominator values or beat grouping. MIDI tempo maps are handled separately from time signatures.
