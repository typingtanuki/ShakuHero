# Notation Conversion Technical Reference

This document explains how Shakuhachi notes are converted into visual notation (Kinko-like, Western-like, and Dynamic).

## 1. Kinko-like and Dynamic Notation
The Kinko-like and Dynamic notations are the primary ways Shakuhachi music is represented in the app.

### Card Display Styles
In both Kinko and Dynamic modes, the text displayed on the note cards can be configured by the user via the `CardStyle` setting:

*   **Kana (Default)**: Uses traditional Japanese characters.
    *   **Notes**: mapped to their traditional Japanese labels (ロ, ツ, レ, チ, リ, ヒ).
    *   **Meri**: Appends `メ` (e.g., `ロメ`).
    *   **Dai Meri**: Appends `大メ` (e.g., `リ大メ`).
    *   **Registers**: 乙 (Otsu), 甲 (Kan), 大甲 (Dai Kan).
*   **English**: Uses 2-character Romanized labels for both notes and registers.
    *   **Notes**: Ro, rm (Ro Meri), Ts, tm (Tsu Meri), td (Tsu Dai Meri), etc.
    *   **Registers**: Ot (Otsu), Ka (Kan), DK (Dai Kan).
*   **Number**: Represents notes by the number of open holes.
    *   **Notes**: 0 (Ro), 1 (Tsu), 2 (Re), 3 (Chi), 4 (Ri), 5 (Hi).
    *   **Meri**: Appends `m` (e.g., `1m`).
    *   **Dai Meri**: Appends `d` (e.g., `1d`).
    *   **Registers**: Uses English labels (Ot, Ka, DK).

### Layout and Proportions
*   **Proportional Scaling**: Each note and pause card's height is scaled proportionally to its duration. For example, a quarter note (duration 4) is twice as tall as an eighth note (duration 2).
*   **Pause Representation**: Pauses are shown as thin circles in Kinko mode or empty pill backgrounds in Dynamic mode.
*   **Phrase Breaks (Kinko only)**: Long pauses (half-note/8 units or longer) trigger a column break. To keep the notation compact, these "end of phrase" pauses are displayed with a fixed quarter-note height regardless of their actual length.

## 2. Western-like Notation
When the user selects the Western notation style, Shakuhachi notes are translated into standard Western musical staff elements.

### Frequency to MIDI Mapping
The conversion follows these steps:
1.  The app looks up the theoretical frequency of the Shakuhachi note (e.g., 1.8 Shaku Ro = 294Hz) using `ShakuhachiPitchDatabase`.
2.  The frequency is converted to a MIDI note number using the standard formula in `NoteFrequencyConverter`:
    `midi = round(12 * log2(frequency / 440.0) + 69)`
3.  The MIDI note is then mapped to a position on a musical staff (e.g., MIDI 62 = D4).

### Staff Rendering (`WesternNoteSheet.kt`)
*   **Staff Position**: The `getStaffPosition(midiNote)` function calculates the vertical offset from the center line of a standard treble clef.
*   **Accidentals**: Sharp (#) markers are derived from the MIDI note number.
*   **Note Heads**: 
    *   Hollow heads for half notes (duration >= 8) and whole notes.
    *   Filled heads for quarter notes and shorter.
*   **Duration/Flags**: Stems and flags are added based on the quantized duration (e.g., 16th notes get 2 flags).
*   **Pitch Bend**: Small diagonal lines are drawn near the note head to indicate `pitchBend` techniques.

## 3. Register Optimization for Notation
To make reading easier, the app performs "Register Optimization":
*   If a song consists primarily of Otsu notes but includes "Kan Ro" (the first note of the second octave), it is often displayed as "Hi" (an Otsu fingering that produces the same pitch) to avoid unnecessary register change markers.
