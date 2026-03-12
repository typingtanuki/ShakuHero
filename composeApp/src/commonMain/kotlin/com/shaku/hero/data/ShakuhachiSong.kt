package com.shaku.hero.data

import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister

/**
 * Data class representing a Shakuhachi song
 */
data class ShakuhachiSong(
  val id: String,
  val title: String,
  val notes: List<ShakuhachiNoteWithRegister>,
  // 1-5 scale
  val difficulty: Int = 1,
)
