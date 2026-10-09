# Notation conversion reference

All views render the same internal note sequence. Selecting a view changes glyphs and layout; it does not change the song's pitches or fingering model.

## Traditional-style cards

The Kinko preset uses Kinko-kana labels, kanji register marks, dot-based timing marks, and semi-proportional cards. The Chikuho preset selects the app's Fuhou glyph mapping, kanji register marks, tick-based timing marks, and fixed-size cards. These are simplified practice layouts rather than complete score engravings.

The app's note vocabulary includes Ro, Tsu, Re, Chi, Ri, Hi, selected meri/dai-meri variants, rests, and phrase separators. Register labels indicate Otsu, Kan, or Dai-kan. See [Shakuhachi notation](shakuhachi-notation.md) for labels and input syntax.

## Western staff view

The Western view looks up a note's frequency from the selected instrument length and register, converts that frequency to the nearest equal-tempered MIDI pitch, and draws the pitch on a treble-staff-inspired display. The renderer uses sharp accidentals; it does not preserve source enharmonic spelling or key signatures.

Durations are expressed in sixteenth-note units. The view lays notes out across staff rows, draws measure lines using the song's time signature, and splits notes that cross measure boundaries into tied segments. Those visual segments still refer to the original note for interaction and playback.

This is a practice visualization, not a full Western engraving system: it does not preserve every source rhythm, articulation, spelling, or notation convention. See [Notation fidelity](notation-fidelity.md).

## Dynamic view

The dynamic view is a vertical practice display with progress filled through each note card. It is a playback-oriented visualization, not a traditional notation system. The exact display is driven by playback and pitch-match progress.
