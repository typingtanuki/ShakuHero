package com.shaku.hero.data

import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister

/**
 * Result of converting MIDI notes to Shakuhachi notes
 */
data class MidiToShakuConversionResult(
  val error: String?,
  val notes: List<ShakuhachiNoteWithRegister>,
  val fitScore: Int? = null,
  val noteTimings: List<KinkoNoteTiming> = emptyList(),
)
