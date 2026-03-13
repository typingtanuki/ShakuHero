# Shakuhachi Notation Reference

ShakuHero supports three primary notation styles for displaying and practicing songs.

## Notation Styles

### 1. Kinko-like Notation
A traditional-style notation based on the Kinko school. It uses Japanese kanji to represent notes and registers.

*   **Notes**: ロ (Ro), ツ (Tsu), レ (Re), チ (Chi), リ (Ri), ヒ (Hi).
*   **Meri (Lowered Pitches)**: Append "メ" (e.g., ツメ) or "大メ" (e.g., ツ大メ).
*   **Registers**: 乙 (Otsu), 甲 (Kan), 大甲 (Dai Kan).
*   **Layout**: Traditional right-to-left vertical columns.

### 2. Western-like Notation
Displays equivalent Western musical notes (e.g., D4, F#5). Useful for players familiar with Western music theory.

### 3. Dynamic Notation (Pill Style)
A modern, simplified view designed for intuitive practice.

*   **Visual Representation**: Notes are displayed as vertical "pills" (rounded boxes).
*   **Single Column**: Notes are organized in a single, centered vertical column.
*   **Lead-in**: Starts with a 1-bar (full note) silent pause to allow the player to prepare.
*   **Uniform Speed**: Notes scroll vertically at a constant speed towards a fixed "play line".

## Notation Parser Syntax
The internal `SongNotationParser` reads strings in the format:

`NoteName[RegisterMarker](Duration,Pause,Vibrato,Attack,Release)`

*   **NoteName**: Kinko-like character.
*   **RegisterMarker**: `乙`, `甲`, or `大甲` (default `乙`).
*   **Duration**: Note length in 16th notes (default 4).
*   **Pause**: Silence after the note in 16th notes (default 0).

**Example**: `ロ甲(8,0)ツ(4,4)`
(2-beat Ro in Kan, followed by 1-beat Tsu and a 1-beat rest).

## Visual Elements in Hero Mode
*   **Hole Indicators**: Vertical diagram showing closed (●), open (○), or partially covered (◐) holes.
*   **Register Change Marker**: Displayed next to the first note when the register transitions.
