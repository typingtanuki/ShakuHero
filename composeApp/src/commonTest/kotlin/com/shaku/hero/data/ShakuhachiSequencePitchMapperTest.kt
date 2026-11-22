package com.shaku.hero.data

import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class ShakuhachiSequencePitchMapperTest {
  @Test
  fun silenceResetsFingeringMovementWithoutChangingPitch() {
    val kanRo = ShakuhachiPitchSequenceCandidate(ShakuhachiNote.RO, ShakuhachiRegister.KAN, 12.0)
    val otsuHi = ShakuhachiPitchSequenceCandidate(ShakuhachiNote.HI, ShakuhachiRegister.OTSU, 12.0)
    val candidates = listOf(listOf(kanRo), listOf(kanRo, otsuHi))
    val connected = assertNotNull(ShakuhachiSequencePitchMapper.mapSequence(listOf(12.0, 12.0), candidates))
    val separated =
      assertNotNull(
        ShakuhachiSequencePitchMapper.mapSequence(
          listOf(12.0, 12.0),
          candidates,
          transitionBreaks = booleanArrayOf(false, true),
        ),
      )
    assertEquals(listOf(kanRo, kanRo), connected)
    assertEquals(listOf(kanRo, otsuHi), separated)
  }

  @Test
  fun transposesMeriMelodyToSimplerFingeringsWithoutChangingIntervals() {
    val source =
      listOf(ShakuhachiNote.TSU_M, ShakuhachiNote.RE_M, ShakuhachiNote.CHI_M, ShakuhachiNote.RI_M)
        .map { note -> ShakuhachiNoteWithRegister(note = note, register = ShakuhachiRegister.OTSU, noteDuration = 4) }
    val optimized = ShakuhachiSequencePitchMapper.simplifyNotation(source)
    val simplified = optimized.notes
    assertEquals(1, optimized.transpositionSemitones)

    assertEquals(listOf(ShakuhachiNote.TSU, ShakuhachiNote.RE, ShakuhachiNote.CHI, ShakuhachiNote.RI), simplified.map { note -> note.note })
    assertEquals(listOf(1, 1, 1, 1), simplified.indices.map { index -> interval(simplified[index]) - interval(source[index]) })
    assertEquals(simplified, ShakuhachiSequencePitchMapper.simplifyNotation(simplified).notes)
  }

  @Test
  fun keepsOneTranspositionAcrossRestsAndPhraseBoundariesAndPreservesEventMetadata() {
    val source =
      listOf(
        ShakuhachiNote.TSU_M,
        ShakuhachiNote.REST,
        ShakuhachiNote.RE_M,
        ShakuhachiNote.PHRASE_END,
        ShakuhachiNote.CHI_M,
        ShakuhachiNote.RI_M,
      ).map { note ->
        ShakuhachiNoteWithRegister(
          note = note,
          register = ShakuhachiRegister.OTSU,
          noteDuration = 3,
          measuredDurationMs = 517L,
          volume = 0.6f,
          transcriptionConfidence = 0.35f,
        )
      }
    val simplified = ShakuhachiSequencePitchMapper.simplifyNotation(source).notes
    assertEquals(source.size, simplified.size)
    source.indices.forEach { index ->
      val original = source[index]
      val result = simplified[index]
      if (original.note == ShakuhachiNote.REST || original.note == ShakuhachiNote.PHRASE_END) {
        assertEquals(original, result)
      } else {
        assertEquals(1, interval(result) - interval(original))
        assertEquals(original, result.copy(note = original.note, register = original.register))
      }
    }
  }

  @Test
  fun preservesFullRangeMelodicIntervalsWithoutClipping() {
    val source =
      listOf(
        ShakuhachiNoteWithRegister(note = ShakuhachiNote.RO_M, register = ShakuhachiRegister.OTSU, noteDuration = 4),
        ShakuhachiNoteWithRegister(note = ShakuhachiNote.HI, register = ShakuhachiRegister.DAI_KAN, noteDuration = 4),
      )
    val simplified = ShakuhachiSequencePitchMapper.simplifyNotation(source).notes
    assertEquals(source.map(::interval), simplified.map(::interval))
    assertTrue(simplified.none { note -> note.note == ShakuhachiNote.REST })
  }

  private fun interval(note: ShakuhachiNoteWithRegister): Int = note.note.intervalFromRo + note.register.registerShift

  @Test
  fun breaksEqualPitchIdentityTieUsingNeighborTransitions() {
    val options =
      listOf(
        listOf(ShakuhachiPitchSequenceCandidate(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, 60.0)),
        listOf(
          ShakuhachiPitchSequenceCandidate(ShakuhachiNote.RO_M, ShakuhachiRegister.OTSU, 61.0),
          ShakuhachiPitchSequenceCandidate(ShakuhachiNote.RE, ShakuhachiRegister.OTSU, 61.0),
        ),
        listOf(ShakuhachiPitchSequenceCandidate(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, 60.0)),
      )

    val mapped =
      assertNotNull(
        ShakuhachiSequencePitchMapper.mapSequence(
          observedMidiPositions = listOf(60.0, 61.0, 60.0),
          candidatesByEvent = options,
        ),
      )

    assertEquals(listOf(ShakuhachiNote.RO, ShakuhachiNote.RE, ShakuhachiNote.RO), mapped.map { candidate -> candidate.note })
  }
}
