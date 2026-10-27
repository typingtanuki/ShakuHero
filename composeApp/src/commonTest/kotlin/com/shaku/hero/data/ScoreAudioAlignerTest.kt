package com.shaku.hero.data

import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlin.test.Test
import kotlin.test.assertEquals

class ScoreAudioAlignerTest {
  @Test
  fun alignsPitchSequenceAcrossAnExtraAudioEvent() {
    val scoreNotes = listOf(note(ShakuhachiNote.RO), note(ShakuhachiNote.RE), note(ShakuhachiNote.CHI))
    val audioNotes = listOf(note(ShakuhachiNote.RO), note(ShakuhachiNote.TSU), note(ShakuhachiNote.RE), note(ShakuhachiNote.CHI))

    val alignment = ScoreAudioAligner.align(scoreNotes, audioNotes)

    assertEquals(listOf(0, 2, 3), alignment.map { it.audioIndex })
    assertEquals(listOf(1f, 1f, 1f), alignment.map { it.confidence })
  }

  @Test
  fun leavesScoreEventsUnmatchedWhenRecordingIsEmpty() {
    val alignment = ScoreAudioAligner.align(listOf(note(ShakuhachiNote.RO)), emptyList())

    assertEquals(listOf(null), alignment.map { it.audioIndex })
  }

  @Test
  fun doesNotApplyDurationsFromUnconfidentMatchesUnlessManuallyCorrected() {
    val scoreNote = note(ShakuhachiNote.RO)
    val audioNote = note(ShakuhachiNote.CHI, noteDuration = 12, measuredDurationMs = 800)
    val uncertainMatch = ScoreAudioAlignment(scoreIndex = 0, audioIndex = 0, confidence = 0f)

    val unchanged = applyScoreAudioDurations(listOf(scoreNote), listOf(audioNote), listOf(uncertainMatch))
    val manuallyConfirmed =
      applyScoreAudioDurations(
        listOf(scoreNote),
        listOf(audioNote),
        listOf(uncertainMatch.copy(manuallyCorrected = true)),
      )

    assertEquals(4, unchanged.single().noteDuration)
    assertEquals(null, unchanged.single().measuredDurationMs)
    assertEquals(12, manuallyConfirmed.single().noteDuration)
    assertEquals(800L, manuallyConfirmed.single().measuredDurationMs)
  }

  private fun note(
    note: ShakuhachiNote,
    noteDuration: Int = 4,
    measuredDurationMs: Long? = null,
  ) = ShakuhachiNoteWithRegister(
    note = note,
    register = ShakuhachiRegister.OTSU,
    noteDuration = noteDuration,
    measuredDurationMs = measuredDurationMs,
  )
}
