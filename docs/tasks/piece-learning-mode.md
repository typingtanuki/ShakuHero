# Piece Learning mode

## Goal

Add a focused song-practice mode based on Play Along. The learner chooses a starting note in the song; the default is its first playable note. Playback and pitch matching begin from that position.

When the learner plays the wrong note, repeat the affected written target three times. Then wait five seconds and restart the piece-learning run from the selected starting note.

## Acceptance criteria

- Let the learner select a starting note in the current song, defaulting to the first playable note; starting from that note must not alter the saved song or the ordinary Play Along mode.
- Reuse the existing tempo, pitch-matching and notation settings where possible.
- On a detected mistake, identify and repeat the corresponding written target exactly three times, wait five seconds, then restart from the selected starting note.
- Keep the recovery sequence bounded if a mistake occurs during the repeats; specify and test how that case is handled so recovery cannot loop indefinitely.
- Keep playback, pause, stop, song changes, and microphone cleanup safe during the recovery wait and restart.
- Add tests for selected start positions, default start, mistake recovery count and delay, and stop/navigation during recovery.

## Mistake and recovery behavior

Use the existing pitch-match precision setting. A mistake is three consecutive confident detections outside the expected pitch range. During recovery, microphone matching pauses while the target is sounded three times; the app then waits five seconds and resumes at the selected start note. Input during repeats and the wait is ignored, so another mistake cannot recursively trigger recovery. Stop, navigation, or turning off Piece Learning cancels the recovery job.
