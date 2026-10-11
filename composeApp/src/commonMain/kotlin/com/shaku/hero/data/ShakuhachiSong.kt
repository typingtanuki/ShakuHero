package com.shaku.hero.data

import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister

/**
 * Data class representing a Shakuhachi song.
 *
 * @property id Unique identifier for the song.
 * @property title Display title of the song.
 * @property notes List of Shakuhachi notes with their durations and expression.
 * @property difficulty Song difficulty on a 1-5 scale.
 * @property timeSignature The time signature defining the musical meter (default: 4/4).
 */
data class ShakuhachiSong(
  val id: String,
  val title: String,
  val notes: List<ShakuhachiNoteWithRegister>,
  val difficulty: Int = 1,
  val timeSignature: TimeSignature = TimeSignature.COMMON_TIME,
  val practiceTip: String? = null,
  val recommendedLength: ShakuhachiLength? = null,
  val recommendedToneMapping: com.shaku.hero.data.notation.ToneMapping? = null,
)
