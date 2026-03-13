# Playback Logic

This document explains the internal state management for song playback in Hero Mode.

## State Machine

The playback follows a simple state machine with three primary variables: `currentNoteIndex`, `isPlaying`, and `isPaused`.

### 1. Initial State
*   `currentNoteIndex = 0`
*   `isPlaying = false`
*   `isPaused = false`

### 2. Starting Playback
When the user clicks "Play":
*   The `playSongByMachine()` process starts.
*   If `isPaused` is false, `currentNoteIndex` is reset to 0.
*   The system iterates through the notes, updating `currentNoteIndex` as each note is played or detected.

### 3. Pausing
When the user clicks "Pause":
*   `pausePlaying()` is called.
*   The active playback job is cancelled.
*   `isPaused` is set to `true`.
*   `currentNoteIndex` remains at the position of the last attempted note.

### 4. Resuming
When the user clicks "Play" while `isPaused` is true:
*   `isPaused` is set to `false`.
*   Playback resumes from `currentNoteIndex` onwards, without resetting.

### 5. Stopping
When the user clicks "Stop":
*   `stopPlaying()` is called.
*   The active job is cancelled.
*   `isPaused` is set to `false`.
*   `currentNoteIndex` is reset to 0.
