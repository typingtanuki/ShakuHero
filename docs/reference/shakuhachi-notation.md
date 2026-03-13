# Shakuhachi Notation Reference

ShakuHero supports two primary notation styles for displaying and practicing songs.

## Notation Styles

### 1. Kinko-like Notation
This is a traditional-style notation based on the Kinko school. It uses Japanese kanji to represent notes and registers.

*   **Notes**: 
    *   ロ (Ro)
    *   ツ (Tsu)
    *   レ (Re)
    *   チ (Chi)
    *   リ (Ri)
    *   ヒ (Hi)
*   **Meri (Lowered Pitches)**:
    *   メ (Meri): Indicated by appending "メ" to the note name (e.g., ツメ).
    *   大メ (Dai Meri): Deeply lowered pitch (e.g., ツ大メ).
*   **Registers**:
    *   乙 (Otsu): Fundamental register.
    *   甲 (Kan): Higher register.
    *   大甲 (Dai Kan): Highest register.

### 2. Western-like Notation
This style displays the equivalent Western musical notes (e.g., D4, F#5) instead of traditional Japanese characters. This is useful for players more familiar with Western music theory.

## Notation Parser Syntax
The internal `SongNotationParser` can read strings in a specific format to generate songs:

`NoteName[RegisterMarker](Duration,Pause,Vibrato,Attack,Release)`

*   **NoteName**: One of the Kinko-like characters.
*   **RegisterMarker**: `乙`, `甲`, or `大甲`. If omitted, `乙` is assumed.
*   **Parameters (optional)**:
    *   **Duration**: Note length in 16th notes (default 4).
    *   **Pause**: Silence after the note in 16th notes (default 0).
    *   **Vibrato**: 0.0 to 1.0.
    *   **Attack/Release**: Strength of note start/end (0.0 to 1.0).

**Example**: `ロ甲(8,0)ツ(4,4)`
(A Ro note in Kan register for 2 beats, followed by a Tsu note for 1 beat with a 1 beat rest).

## Visual Elements in Hero Mode
Regardless of the selected style, the following visual aids are provided:
*   **Hole Indicators**: A vertical diagram under each note showing which holes to close (**●**), open (**○**), or partially cover (**◐**).
*   **Register Change Marker**: When the register changes, the corresponding marker (乙, 甲, 大甲) is displayed next to the first note of the new register.
