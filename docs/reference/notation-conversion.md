# Notation Conversion Technical Reference

This document explains how Shakuhachi notes are converted into visual notation (Kinko-like and Western-like).

## 1. Kinko-like Notation
The Kinko-like notation is the primary way Shakuhachi music is represented in the app.

### Character Mapping
Notes are mapped to their traditional Japanese labels defined in `ShakuhachiNote.kt`:
*   **Fundamental notes**: ロ, ツ, レ, チ, リ, ヒ
*   **Meri (Lowered)**: Appends `メ` (e.g., `ロメ`)
*   **Dai Meri (Deeply Lowered)**: Appends `大メ` (e.g., `リ大メ`)

### Register Markers
Register changes are handled by the `SongNotationParser` and displayed in the UI:
*   **Otsu (乙)**: The default register. No marker is shown for individual notes unless it's the start of an Otsu section.
*   **Kan (甲)**: Displayed as a prefix or marker for the second octave.
*   **Dai Kan (大甲)**: Displayed for the third octave.

### Layout and Proportions
*   **Proportional Scaling**: Each note and pause card's height is scaled proportionally to its duration. For example, a quarter note (duration 4) is twice as tall as an eighth note (duration 2).
*   **Pause Representation**: Pauses are shown as thin circles.
*   **Phrase Breaks**: Long pauses (half-note/8 units or longer) trigger a column break. To keep the notation compact, these "end of phrase" pauses are displayed with a fixed quarter-note height regardless of their actual length.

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
*   **Accidentals**: Sharp (#) and Flat (b) markers are derived from the MIDI note number.
*   **Note Heads**: 
    *   Hollow heads for half notes (duration >= 8) and whole notes.
    *   Filled heads for quarter notes and shorter.
*   **Duration/Flags**: Stems and flags are added based on the quantized duration (e.g., 16th notes get 2 flags).
*   **Meri/Pitch Bend**: Small diagonal lines are drawn near the note head to indicate `pitchBend` or `meri` techniques that don't align perfectly with Western semi-tones.

## 3. Register Optimization for Notation
To make reading easier, the app performs "Register Optimization":
*   If a song consists primarily of Otsu notes but includes "Kan Ro" (the first note of the second octave), it is often displayed as "Hi" (an Otsu fingering that produces the same pitch) to avoid unnecessary register change markers.
