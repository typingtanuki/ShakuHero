# Time signatures and measure structure

## Overview

Time signatures describe a notated measure; playback durations in ShakuHero are stored independently as sixteenth-note units. Keeping those concepts separate lets a song retain meter metadata while the same note model drives playback and several display styles.

## Duration and meter

A note's duration is stored in sixteenth-note units: 4 units correspond to a quarter note, 2 to an eighth, and 1 to a sixteenth. At tempo `BPM`, the playback duration of one unit is `60,000 / BPM / 4` milliseconds.

For a time signature with numerator `n` and denominator `d`, the implementation derives a measure size in these units as:

```text
unitsPerMeasure = n × (16 / d)
```

Thus 4/4 has 16 units per measure; 3/4 and 6/8 each have 12. The value expresses a measure's total duration, not necessarily how a musician groups its beats.

## Rendering measures

The Western staff renderer accumulates note/rest durations to locate measure boundaries. A note that crosses a boundary is displayed in multiple tied segments, but each segment retains the original note index so playback, progress, and click navigation remain associated with the source note.

Kinko- and Chikuho-style card views show their own timing marks but do not currently draw equivalent measure boundaries. Phrase separators in text notation are explicit content, separate from meter-derived bar lines.

## MIDI and text songs

MIDI files may include time-signature metadata, which is retained with the imported song; absent metadata defaults to 4/4. Text-imported songs use 4/4. The BPM setting controls Hero playback; it is not a full tempo-map editor. MIDI tempo maps are parsed for MIDI timing conversion, but that behavior is distinct from the displayed meter.

The measure calculation uses integer sixteenth-note units and is intended for conventional meters representable by that unit. MIDI-imported meter changes are retained and applied when calculating measure boundaries and tied segments. The system does not implement arbitrary denominator values, beat grouping, or full notation engraving. See the [time-signature reference](../reference/time-signatures.md) for current data behavior.
