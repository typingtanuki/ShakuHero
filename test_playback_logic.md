# Playback Logic Test

## Expected Behavior:

1. **Initial State**: currentNoteIndex = 0, isPlaying = false, isPaused = false

2. **Click Play**: 
   - playSongByMachine() starts
   - Resets currentNoteIndex to 0 (if not paused)
   - Iterates through notes starting from index 0
   - Updates currentNoteIndex as it plays each note

3. **Click Pause at Note N**:
   - pausePlaying() is called
   - playJob is cancelled
   - isPaused = true
   - currentNoteIndex remains at N (last played note)

4. **Click Play again** (when paused):
   - playSongByMachine() is called
   - Detects isPaused = true, so sets isPaused = false but does NOT reset currentNoteIndex
   - Iterates through notes starting from currentNoteIndex (N) onwards
   - Continues playback from note N+1

5. **Click Stop**:
   - stopPlaying() is called
   - playJob is cancelled
   - isPaused = false
   - currentNoteIndex is reset to 0
   - Ready to start over from beginning
