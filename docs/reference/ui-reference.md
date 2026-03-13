# UI Reference

This document describes the layout and components of the two primary modes in ShakuHero.

## Tuner View

The Tuner View is designed for real-time pitch analysis.

### Layout
The screen is split into two columns:
*   **Left Column (Settings)**:
    *   **Shakuhachi length**: Selection for instrument length.
    *   **Register**: Selection between Otsu, Kan, and Daikan.
    *   **Start/Stop button**: Toggles audio capture.
    *   **Status messages**: Displays current system state.
*   **Right Column (Scale)**:
    *   **Vertical Scale**: A line with ticks for semi-tones. RO is at the bottom.
    *   **Highlighted Ticks**: RO, TSU, RE, CHI, RI, and RO' have highlighted ticks and labels.
    *   **Pitch Mark**: A horizontal tick that moves up and down based on detected frequency.
    *   **Color Coding**: The pitch mark and labels change from red to green based on proximity to the target semi-tone.

### Bottom Information Display
Displays details for the current sound:
*   **Upper note**: The next higher note and its frequency.
*   **Current note**: The name and frequency of the detected pitch.
*   **Lower note**: The next lower note and its frequency.

## Hero Mode

The Hero Mode is designed for interactive song practice.

### Layout
The screen is split into two rows:
*   **Top Row (User Settings)**:
    *   Shakuhachi length selection.
    *   Song selector.
    *   Notation Style: Toggle between **Kinko-like** and **Western-like**.
    *   Start/Stop/Pause buttons.
*   **Bottom Row (Song Practice)**:
    *   **Song Display Area**: 
        *   **Notation**:
            *   **Kinko-like**: A horizontal list of Kanji notes. The current and next notes are enlarged.
            *   **Western-like**: A scrolling musical staff with standard notes.
        *   **Target Fingering Chart**: A fixed-width column on the right showing the fingering for the target note.
            *   Shows the currently played note during machine playback.
            *   Shows the next required note during play-along/microphone mode.
    *   **Register Markers**: Kanji (乙, 甲, 大甲) displayed next to the first note of a register change.
    *   **Hole Indicators**: A vertical diagram showing which holes to close (●), open (○), or partially cover (◐).
    *   **Progress Bar**: A full-width bar at the bottom showing overall song completion.

### Practice Mechanics
*   The song advances only when the player sustains the correct pitch for the current note.
*   Successfully played notes slide to the left (in Kinko style) or highlight as completed (in Western style).
