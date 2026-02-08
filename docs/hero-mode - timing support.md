# Hero mode - Timing support

## Goal

For song loaded from midi files, add support for timing in the hero mode.
The user can choose the speed of the song in the settings.

Duration of the current and next note will be shown as a circular progress around the note.
A full circle corresponding to 4 beats.
Longer notes will be displayed as 4 beats.
Notes of 1/2 beat will not have a length.

One the current note, the circular progress will fill as time is passing.

Pause between notes will also be displayed using the same circular progress around a '.'.
