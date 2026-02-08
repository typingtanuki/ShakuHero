# Hero mode - Midi support

## Goal

Handle songs loaded from midi files.
When loading the notes from a midi file, consider the notes to be for a 1.8 shakuhachi.
If the user has a different size instrument, shift the tones so the expected pitch is the same shakuhachi note as the 1.8 equivalent (a RO stays a RO, ...)

If the file has multiple instrument tracks, display a list of tracks for the user to select.

The songs to be loaded will be located in the folder `midi`.
If the midi files contains a song title, use that in the selector otherwise use the file name without extension.

The midi files will be displayed in the same selector as other songs, but at the bottom.

Note: Timing information is not necessary, only the notes in order.
