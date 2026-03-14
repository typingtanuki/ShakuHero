# UI Reference

This document describes the layout and components of the primary modes in ShakuHero.

## Tuner Mode

The Tuner Mode is designed for real-time pitch analysis and scale practice.

### Layout
The screen is split into two columns:
*   **Left Column (Settings)**:
    *   **Instrument Settings**: Selection for Shakuhachi length and target register (Otsu, Kan, Daikan).
    *   **Controls**: Start/Stop button for audio capture.
    *   **Status**: Displays system messages and connection state.
*   **Right Column (Scale)**:
    *   **Vertical Pitch Scale**: A linear scale with semi-tone ticks. RO is positioned at the base.
    *   **Note Markers**: Traditional notes (RO, TSU, RE, CHI, RI, RO') are highlighted with labels.
    *   **Dynamic Pitch Indicator**: A horizontal marker that moves vertically based on detected frequency.
    *   **Feedback**: The indicator and labels transition from red to green as the detected pitch approaches the target semi-tone.

### Information Display
Details for the detected sound:
*   **Contextual Notes**: Displays the next higher and lower notes relative to the current pitch.
*   **Pitch Data**: Shows the name and exact frequency (Hz) of the detected sound.

## Hero Mode

Hero Mode provides an interactive environment for song practice with real-time feedback.

### Layout
*   **Header (Settings & Controls)**:
    *   **Instrument Context**: Shakuhachi length selection.
    *   **Song Navigation**: Selector for available songs and difficulty filters.
    *   **Notation Toggle**: Switch between **Kinko**, **Western**, and **Dynamic** styles.
    *   **Card Style Toggle**: Switch between **Kana**, **English**, and **Number** styles (visible in playback/dynamic mode).
    *   **Playback Controls**: Play, Pause, and Stop buttons.
    *   **Microphone Toggle**: Enables real-time pitch detection (hidden in Dynamic mode).
*   **Main Display (Notation Area)**:
    *   **Kinko Notation**: A traditional right-to-left layout where notes are organized into vertical columns.
    *   **Western Notation**: A scrolling staff based on standard Western musical theory.
    *   **Dynamic Notation**: A single-column pill-style view that scrolls vertically at uniform speed.
*   **Fingering & Feedback Area (Right Sidebar)**:
    *   **Current Note**: Shows the fingering chart for the target note.
    *   **Next Note**: Shows a faded chart for the upcoming note.
    *   **Pitch Feedback**: A mini circular indicator under the charts showing detected pitch and accuracy.

### Playback & Visual Feedback
*   **Progress Indicators**:
    *   **Standard Styles (Kinko/Western)**: Blue background fills the card for playback; green for user pitch match.
    *   **Dynamic Style**: Note cards are filled top-to-bottom with matching progress based on pitch detection (or silence for pauses).
*   **Auto-Scrolling**:
    *   **Kinko**: Scrolls horizontally by column.
    *   **Western**: Scrolls vertically by staff row.
    *   **Dynamic**: Scrolls vertically towards a fixed horizontal "play line".
*   **Interactive Navigation**: Click any note to jump to its position and view fingering.

### Card Styles
*   **Kana**: Traditional Japanese notation (ロ, ツ, 乙, 甲...).
*   **English**: 2-character Romanized labels (Ro, Ts, Ot, Ka...).
*   **Number**: Hole count representation (0-5) with meri/dai-meri suffixes (m/d).

### Notation Layout & Proportions
#### Kinko Notation
*   **Proportional Height**: Note cards scaled vertically based on duration.
*   **Phrase Breaks**: Half-note pauses trigger a new column.

#### Dynamic Notation
*   **Pill Appearance**: Rounded box background for each note.
*   **Lead-in**: Automatic 1-bar pause at the start.
*   **Auto-Microphone**: Pitch detection starts/stops automatically with playback.
*   **Match Threshold**: Progress snaps to full if matching duration exceeds 90%.
