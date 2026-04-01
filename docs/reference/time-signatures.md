# Time Signature Support

This reference documents ShakuHero's time signature support for developers and advanced users.

## Overview

ShakuHero supports musical time signatures for both imported MIDI files and string notation songs. The implementation automatically detects, stores, and displays time signature information.

## Supported Time Signatures

| Signature | Name           | Description                      |
|-----------|----------------|----------------------------------|
| 4/4       | Common Time    | 4 quarter-note beats per measure |
| 3/4       | Waltz Time     | 3 quarter-note beats per measure |
| 6/8       | Compound Duple | 6 eighth-note beats per measure  |
| 2/2       | Cut Time       | 2 half-note beats per measure    |

## Data Model

### TimeSignature Class

```kotlin
data class TimeSignature(
  val numerator: Int,           // Beats per measure
  val denominator: Int,         // Note value (4=quarter, 8=eighth, etc.)
  val sixteenthNotesPerMeasure: Int  // Internal duration unit
)
```

### Properties

- **numerator**: The top number of the time signature (e.g., 4 in 4/4)
- **denominator**: The bottom number (e.g., 4 = quarter note)
- **sixteenthNotesPerMeasure**: Total duration of a measure in sixteenth notes

### Methods

- **format()**: Returns formatted string (e.g., "4/4", "6/8")

### Presets

```kotlin
TimeSignature.COMMON_TIME  // 4/4
TimeSignature.WALTZ_TIME   // 3/4
TimeSignature.CUT_TIME     // 2/2
TimeSignature.SIX_EIGHT    // 6/8
```

## MIDI Import

Time signatures are parsed from MIDI meta event 0x58 (Time Signature):

```kotlin
fun fromMidiBytes(nn: Int, dd: Int, mm: Int = 8): TimeSignature
```

- `nn`: Numerator (from MIDI byte 0)
- `dd`: Denominator power (from MIDI byte 1, where 2^dd = denominator)
- `mm`: MIDI clocks per metronome click (not used for display)

## Song Data Flow

```
MIDI File → MidiTrackParser → TrackParseResult → MidiShakuConverter → ShakuhachiSong
                    ↓
              TimeSignature (stored in TrackParseResult)
                    ↓
              ShakuhachiSong.timeSignature
                    ↓
              UI (WesternNoteSheet, KinkoNotation, etc.)
```

## Measure Calculation

The `MeasureCalculator` object handles:

1. **calculateBoundaries()**: Find all measure boundaries
2. **getMeasureEndPositions()**: Get note indices where measures end
3. **getRenderInfo()**: Determine which elements need bar lines
4. **getTiedNoteSegments()**: Split notes crossing measure boundaries

## Default Behavior

| Source                      | Default Time Signature |
|-----------------------------|------------------------|
| MIDI with time signature    | Parsed from file       |
| MIDI without time signature | 4/4 (Common Time)      |
| String notation             | 4/4 (Common Time)      |

## Challenge Mode

In Challenge Mode, time signature display can be toggled:

- **Hidden** (default): Tests rhythmic awareness
- **Visible**: Shows time signature marker in settings
