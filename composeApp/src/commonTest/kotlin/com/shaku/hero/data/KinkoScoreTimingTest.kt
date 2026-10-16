package com.shaku.hero.data

import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class KinkoScoreTimingTest {
  @Test
  fun yuyakeKoyakeFigureKeepsTheSilentBeatAndDottedEighthOnset() {
    val song = yuyakeKoyakeFigure()

    assertEquals(3.0, song.noteStartInSixteenths(1))
    assertEquals(1.0, song.noteDurationInSixteenths(1))
    assertEquals(4.0, song.noteStartInSixteenths(2))
    assertEquals(562L, song.durationMsAt(0.0, 3.0, 80f))
    assertEquals(281L, song.durationMsAt(0.0, 3.0, 160f))
    assertEquals(187L, song.durationMsAt(3.0, 1.0, 80f))
    assertEquals(
      listOf(
        KinkoBeatPoint(0, KinkoBeatSide.DOWNBEAT),
        KinkoBeatPoint(2, KinkoBeatSide.UPBEAT, silent = true),
      ),
      song.kinkoBeatPointsForNote(0),
    )
  }

  @Test
  fun kimigayoFigureKeepsTheSameSyncopatedOnsetAndQuickStroke() {
    val song = kimigayoFigure()

    assertEquals(3.0, song.noteStartInSixteenths(1))
    assertEquals(1.0, song.noteDurationInSixteenths(1))
    assertEquals(4.0, song.noteStartInSixteenths(2))
    assertEquals(187L, song.durationMsAt(3.0, 1.0, 80f))
    assertTrue(song.kinkoBeatPointsForNote(0).any { it.positionInSixteenths == 2 && it.silent })
  }

  @Test
  fun explicitOnsetsPreserveGapsWithoutAddingRestEvents() {
    val notes = exampleNotes()
    val song =
      ShakuhachiSong(
        id = "independent-onsets",
        title = "Independent onsets",
        notes = notes,
        kinkoScoreTiming =
          KinkoScoreTiming(
            noteTimings = listOf(KinkoNoteTiming(0, 2), KinkoNoteTiming(4, 1), KinkoNoteTiming(5, 1)),
            beatPoints = listOf(KinkoBeatPoint(2, KinkoBeatSide.DOWNBEAT, silent = true)),
          ),
      )

    assertEquals(3, song.notes.size)
    assertTrue(song.notes.none { it.note == ShakuhachiNote.REST })
    assertEquals(listOf(0.0, 4.0, 5.0), song.notes.indices.map { song.noteStartInSixteenths(it) })
    assertEquals(187L, song.durationMsAt(4.0, song.noteDurationInSixteenths(1), 80f))
    val timeline = createSongTimeline(song)
    assertEquals(listOf(0L, 4L, 5L), timeline.events.map { it.time })
    assertEquals(listOf(0, 1, 2), timeline.events.map { it.noteIndex })
    assertEquals(6L, timeline.totalDuration)
  }

  @Test
  fun midiMeterChangesRestartDerivedBeatGridAndMarkUnattackedPointsSilent() {
    val notes = exampleNotes()
    val timing =
      KinkoScoreTiming.fromMidiEvents(
        notes,
        listOf(KinkoNoteTiming(0, 4), KinkoNoteTiming(4, 4), KinkoNoteTiming(8, 4)),
        TimeSignature.COMMON_TIME,
        listOf(SongTimeSignatureChange(4.0, TimeSignature.SIX_EIGHT)),
      )

    assertEquals(
      listOf(
        KinkoBeatPoint(0, KinkoBeatSide.DOWNBEAT),
        KinkoBeatPoint(2, KinkoBeatSide.UPBEAT, silent = true),
        KinkoBeatPoint(4, KinkoBeatSide.DOWNBEAT),
        KinkoBeatPoint(5, KinkoBeatSide.UPBEAT, silent = true),
        KinkoBeatPoint(6, KinkoBeatSide.DOWNBEAT, silent = true),
        KinkoBeatPoint(7, KinkoBeatSide.UPBEAT, silent = true),
        KinkoBeatPoint(8, KinkoBeatSide.DOWNBEAT),
        KinkoBeatPoint(9, KinkoBeatSide.UPBEAT, silent = true),
        KinkoBeatPoint(10, KinkoBeatSide.DOWNBEAT, silent = true),
        KinkoBeatPoint(11, KinkoBeatSide.UPBEAT, silent = true),
        KinkoBeatPoint(12, KinkoBeatSide.DOWNBEAT, silent = true),
      ),
      timing.beatPoints,
    )
  }

  @Test
  fun songTextRoundTripPreservesKinkoSourceTiming() {
    val song = yuyakeKoyakeFigure()

    assertEquals(song, SongNotationParser.parseSongText(SongNotationParser.toSongText(song)))
  }

  @Test
  fun kinkoTimingRejectsOverlappingEventsAndUnsortedBeatPoints() {
    assertFailsWith<IllegalArgumentException> {
      KinkoScoreTiming(
        noteTimings = listOf(KinkoNoteTiming(0, 4), KinkoNoteTiming(3, 2)),
        beatPoints = emptyList(),
      )
    }
    assertFailsWith<IllegalArgumentException> {
      KinkoScoreTiming(
        noteTimings = emptyList(),
        beatPoints =
          listOf(
            KinkoBeatPoint(4, KinkoBeatSide.DOWNBEAT),
            KinkoBeatPoint(2, KinkoBeatSide.UPBEAT),
          ),
      )
    }
  }

  private fun yuyakeKoyakeFigure() =
    ShakuhachiSong(
      id = "yuyake-syncopation",
      title = "Yuyake koyake figure (Guhe, pp. 47–49)",
      notes = exampleNotes(),
      kinkoScoreTiming =
        KinkoScoreTiming(
          noteTimings = listOf(KinkoNoteTiming(0, 3), KinkoNoteTiming(3, 1), KinkoNoteTiming(4, 4)),
          beatPoints = exampleBeatPoints(),
        ),
    )

  private fun kimigayoFigure() =
    ShakuhachiSong(
      id = "kimigayo-syncopation",
      title = "Kimigayo figure (Guhe, pp. 49–51)",
      notes = exampleNotes(),
      kinkoScoreTiming =
        KinkoScoreTiming(
          noteTimings = listOf(KinkoNoteTiming(0, 3), KinkoNoteTiming(3, 1), KinkoNoteTiming(4, 4)),
          beatPoints = exampleBeatPoints(),
        ),
    )

  private fun exampleNotes() =
    listOf(
      ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, 4),
      ShakuhachiNoteWithRegister(ShakuhachiNote.TSU, ShakuhachiRegister.OTSU, 4),
      ShakuhachiNoteWithRegister(ShakuhachiNote.RE, ShakuhachiRegister.OTSU, 4),
    )

  private fun exampleBeatPoints() =
    listOf(
      KinkoBeatPoint(0, KinkoBeatSide.DOWNBEAT),
      KinkoBeatPoint(2, KinkoBeatSide.UPBEAT, silent = true),
      KinkoBeatPoint(4, KinkoBeatSide.DOWNBEAT),
      KinkoBeatPoint(6, KinkoBeatSide.UPBEAT),
      KinkoBeatPoint(8, KinkoBeatSide.DOWNBEAT),
    )
}
