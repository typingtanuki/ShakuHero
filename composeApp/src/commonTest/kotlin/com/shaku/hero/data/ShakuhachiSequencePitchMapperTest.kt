package com.shaku.hero.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class ShakuhachiSequencePitchMapperTest {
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
