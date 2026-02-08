# Hero mode

## Layout

The screen is split into 2 rows.

At the top, the user settings.
On the bottom the song.

### User settings

* Shakuhachi length (in shaku)
* Song to play
* Start/stop button

### The song

An horizontal list of the notes to play.
The current and next notes are displayed bigger than the others.
Each time a note is played, that note disappears and all the notes slide to the left.

The notes are displayed until they fill the screen, the UI does not need to be scrollable.

When there is a register change, the corresponding register kanji is displayed next to the first note in that register.

Under each note, the status of the each of the holes is displayed vertically.
* A circle for open
* A filled circle for closed
* A partially filled circle for partially closed holes (meri, ...)

At the very bottom, a progress bar fills the entire width of the screen and displays the progress through the whole song.
