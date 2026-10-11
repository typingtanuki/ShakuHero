package com.shaku.hero.data

import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister

/**
 * Information about a processed MIDI track
 */
data class TrackInfo(
  val track: MidiTrack,
  val notes: List<ShakuhachiNoteWithRegister>,
  val trackName: String?,
  val instrumentName: String?,
  val recommendedLength: ShakuhachiLength,
  val recommendedToneMapping: com.shaku.hero.data.notation.ToneMapping,
)
