# MIDI Technical Reference

This document details how ShakuHero handles MIDI files, from low-level message parsing to Shakuhachi note conversion.

## Handled MIDI Messages

The `MidiTrackParser` processes the following MIDI events:

### Note Events
*   **Note On (0x90)**: Starts a note. If velocity is 0, it is treated as Note Off.
*   **Note Off (0x80)**: Ends a note.
*   **Polyphonic Key Pressure (0xA0)**: Mapped to `aftertouch`.
*   **Channel Pressure (0xD0)**: Mapped to `aftertouch`.

### Control Change (0xB0)
The following controllers are mapped to note properties:
*   **0x01 (Modulation)**: Mapped to `vibrato`.
*   **0x07 / 0x0B (Volume/Expression)**: Mapped to `expression`.
*   **0x41 (Portamento)**: Mapped to `portamento` (boolean, On if value >= 64).
*   **0x4A (Brightness)**: Mapped to `brightness`.
*   **0x4B (Decay Time)**: Mapped to `decay`.
*   **0x5C (Tremolo Level)**: Mapped to `tremolo`.

### Other Events
*   **Program Change (0xC0)**: Used to identify the instrument name for track labeling.
*   **Pitch Bend (0xE0)**: Mapped to `pitchBend` (normalized to ±2 semitones).
*   **Meta Events (0xFF)**:
    *   `0x03` (Track Name) & `0x04` (Instrument Name): Used for track identification.
    *   `0x51` (Set Tempo): Used to calculate absolute time in milliseconds.

## MIDI to Shakuhachi Conversion

The `MidiShakuConverter` performs the conversion using the following logic:

### 1. Pre-processing
*   **Quantization**: Note and pause durations are quantized to the nearest 16th note value from a set of valid durations (1, 2, 3, 4, 6, 8, 12, 16, 24).
*   **Note Merging**: Consecutive identical MIDI notes with no gap are merged into a single long note.

### 2. Transposition and Mapping
The converter assumes the MIDI is written for a **1.8 Shaku** instrument. It attempts to find the best mapping by:
1.  Iterating through every possible starting Shakuhachi note (across all registers).
2.  Calculating subsequent notes based on the semi-tone intervals found in the MIDI track.
3.  Validating if the resulting intervals stay within the playable range of a Shakuhachi (from RO Otsu to HI Dai Kan).

### 3. Fitness and Scoring (Complexity)
Multiple valid conversion candidates may exist. The "best" candidate is selected based on a **Complexity Score**. A lower score is considered a better fit:

| Feature              | Penalty (Score)          |
|:---------------------|:-------------------------|
| **Kan Register**     | +5 per register change   |
| **Dai Kan Register** | +100 per register change |
| **Meri Note**        | +3 per note              |
| **Dai Meri Note**    | +15 per note             |

The final score is normalized by the total number of notes: `Score = TotalComplexity / NoteCount`. The candidate with the minimum score is chosen.

### 4. Register Optimization
If a song contains only Otsu notes and "Kan Ro" (the first note of the second octave), the converter automatically optimizes "Kan Ro" to "Hi" in the Otsu register to simplify the fingering for the player.
