package com.shaku.hero

import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiPitchDatabase
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.notation.NoteGlyphSet
import com.shaku.hero.data.notation.ShakuhachiNoteNotationConverter

fun main() {
  println("=== Debugging Shakuhachi Pitches ===")

  // Test the frequencies that are failing
  val testLengths =
    listOf(
      ShakuhachiLength.L_1_3,
      ShakuhachiLength.L_1_8,
      ShakuhachiLength.L_2_4,
      ShakuhachiLength.L_2_8,
    )

  for (length in testLengths) {
    println("\n--- ${length.value} ---")
    val pitches = ShakuhachiPitchDatabase.getPitches(length, ShakuhachiRegister.OTSU)
    for (pitch in pitches) {
      println(
        "${ShakuhachiNoteNotationConverter.getLabel(pitch.note, NoteGlyphSet.KINKO_ROMAJI)}: ${pitch.frequency} Hz (${pitch.westernNote})",
      )
    }
  }

  // Test findClosestPitch for the failing case
  println("\n=== Testing findClosestPitch for 311Hz ===")
  val length18 = ShakuhachiLength.L_1_8
  val result = ShakuhachiPitchDatabase.findClosestPitch(311.0f, length18, ShakuhachiRegister.OTSU)
  if (result != null) {
    println(
      "Found: ${ShakuhachiNoteNotationConverter.getLabel(
        result.pitch.note,
        NoteGlyphSet.KINKO_ROMAJI,
      )} at ${result.pitch.frequency} Hz (proximity: ${result.proximity})",
    )
  } else {
    println("No pitch found")
  }

  // Test all pitches for 1.8 Shaku to see what's available
  println("\n=== All pitches for 1.8 Shaku Otsu ===")
  val allPitches = ShakuhachiPitchDatabase.getPitches(length18, ShakuhachiRegister.OTSU)
  allPitches.forEach { pitch ->
    println(
      "${ShakuhachiNoteNotationConverter.getLabel(pitch.note, NoteGlyphSet.KINKO_ROMAJI)}: ${pitch.frequency} Hz (${pitch.westernNote})",
    )
  }
}
