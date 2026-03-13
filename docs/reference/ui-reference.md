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
    *   **Notation Toggle**: Switch between **Kinko-like** and **Western-like** styles.
    *   **Playback Controls**: Play, Pause, and Stop buttons.
    *   **Microphone Toggle**: Enables real-time pitch detection for play-along practice.
*   **Main Display (Notation Area)**:
    *   **Kinko Notation**: A traditional right-to-left layout where notes are organized into vertical columns.
    *   **Western Notation**: A scrolling staff based on standard Western musical theory.
*   **Fingering Reference (Right Sidebar)**:
    *   **Current Note**: Shows the fingering chart for the target note.
    *   **Next Note**: Shows a faded (low-opacity) chart for the upcoming note to assist with transitions.
    *   **Note Labels**: Traditional labels are displayed beneath each chart.

### Playback & Visual Feedback
*   **Progress Indicators**:
    *   **Playback (Blue)**: A blue background overlay fills the note/pause card from top to bottom (Kinko) or left to right (Western) to show machine playback progress.
    *   **Play-Along (Green)**: A green background overlay shows the user's progress during active practice.
*   **Auto-Scrolling**:
    *   In **Kinko mode**, the view automatically scrolls horizontally to keep the column containing the current note visible.
    *   In **Western mode**, the view scrolls vertically to follow the active row on the staff.
*   **Interactive Navigation**: Users can click any note in the notation area to jump to that position, stop playback, and view the corresponding fingering.

### Notation Layout & Proportions
#### Kinko Notation
*   **Proportional Height**: Note and pause cards are scaled vertically based on duration (e.g., a quarter note is twice as tall as an eighth note).
*   **Pause Symbols**: Represented by thin circles.
*   **Phrase Breaks**: Pauses of a half-note or longer trigger a column break. These "long" pauses are displayed with a fixed quarter-note height for layout efficiency.
*   **Centering**: Main characters are always horizontally centered. Meri (メ) and Dai (大) markers are positioned as overlapping offsets to maintain column alignment.

#### Western Notation
*   **Proportional Width**: The horizontal space allocated to each note on the staff is determined by its duration.
*   **Clef**: A standard Treble Clef (𝄞) marks the start of the first staff.
*   **Accidentals**: Chromatic notes are preceded by a sharp (#) symbol drawn on the staff.
*   **Ledger Lines**: Automatically generated for notes extending above or below the primary five-staff lines.
