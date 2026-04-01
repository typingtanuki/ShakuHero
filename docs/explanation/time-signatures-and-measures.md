# Time Signatures and Measure Structure

This document explains how time signatures and measures work in ShakuHero's musical notation system.

## What is a Time Signature?

A time signature is a musical notation that indicates:

1. **How many beats** are in each measure (numerator)
2. **Which note value** receives one beat (denominator)

For example, 4/4 means "4 quarter-note beats per measure."

## How Time Signatures Work

### Beat Units

The denominator tells you which note value equals one beat:

| Denominator | Note Value     | Example |
|-------------|----------------|---------|
| 1           | Whole note     | 𝅝      |
| 2           | Half note      | 𝅗𝅥    |
| 4           | Quarter note   | ♩       |
| 8           | Eighth note    | ♪       |
| 16          | Sixteenth note | ♬       |

### Measure Duration

The total duration of a measure in sixteenth notes is:

```
measure_duration = numerator × (16 / denominator)
```

For example:
- **4/4**: 4 × 4 = 16 sixteenth notes
- **3/4**: 3 × 4 = 12 sixteenth notes
- **6/8**: 6 × 2 = 12 sixteenth notes

## Measure Boundaries

A measure boundary (bar line) occurs when the cumulative duration reaches a multiple of the measure duration.

### Example: 6/8 Time

With 6 eighth notes per measure (12 sixteenth notes):

| Note | Duration    | Cumulative | Measure End? |
|------|-------------|------------|--------------|
| 1    | 2 (eighth)  | 2          | No           |
| 2    | 4 (quarter) | 6          | No           |
| 3    | 2 (eighth)  | 8          | No           |
| 4    | 4 (quarter) | 12         | **Yes**      |
| 5    | 2 (eighth)  | 14         | No           |
| 6    | 4 (quarter) | 18         | **Yes**      |

## Tied Notes

When a note is longer than the remaining space in a measure, it crosses the bar line. In Western notation:

1. The note is **split** into two (or more) segments
2. A **tie** connects the segments
3. You play the combined duration without stopping

### Example

In 3/4 time (12 sixteenth notes), a half note (8 sixteenths) starting at beat 3:

- First segment: 4 sixteenths (fills remaining space in measure)
- Second segment: 4 sixteenths (begins next measure)
- Tied together

## Notation Style Differences

### Western Notation

- **Bar lines**: Vertical lines separating measures
- **Tied notes**: Split at boundaries with tie symbols
- **Visual**: Traditional Western staff notation

### Kinko/Chikuho Notation

- **Measure lines**: Horizontal lines between notes
- **No splitting**: Notes stay whole at boundaries
- **Visual**: Traditional Japanese character-based

## Internal Representation

ShakuHero uses sixteenth notes as the internal duration unit:

- Quarter note = 4 sixteenths
- Eighth note = 2 sixteenths
- Sixteenth note = 1 sixteenth

This allows consistent duration calculation across different time signatures.

## See Also

- [Time Signature Reference](../reference/time-signatures.md)
- [Reading Bar Lines in Western Notation](../how-to/reading-bar-lines.md)
- [Measure Lines in Kinko and Chikuho](../how-to/measure-lines-kinko-chikuho.md)
