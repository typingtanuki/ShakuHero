package com.shaku.hero.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ShakuhachiAtariTest {
  @Test
  fun testBaseNoteAtariMappings() {
    assertEquals(ShakuhachiNote.TSU, ShakuhachiNote.RO.atariNote())
    assertEquals(ShakuhachiNote.RE, ShakuhachiNote.TSU.atariNote())
    assertEquals(ShakuhachiNote.TSU, ShakuhachiNote.CHI.atariNote())
    assertEquals(ShakuhachiNote.CHI, ShakuhachiNote.RI.atariNote())
    assertEquals(ShakuhachiNote.RI, ShakuhachiNote.HI.atariNote())
  }

  @Test
  fun testMeriNoteAtariMappings() {
    assertEquals(ShakuhachiNote.TSU_M, ShakuhachiNote.RO_M.atariNote())
    assertEquals(ShakuhachiNote.RE_M, ShakuhachiNote.TSU_M.atariNote())
    assertEquals(ShakuhachiNote.TSU_M, ShakuhachiNote.CHI_M.atariNote())
    assertEquals(ShakuhachiNote.CHI_M, ShakuhachiNote.RI_M.atariNote())
    assertEquals(ShakuhachiNote.RI_M, ShakuhachiNote.HI_M.atariNote())
  }

  @Test
  fun testDaiMeriNoteAtariMappings() {
    // Dai-Meri notes should strike the Meri equivalent of the target
    assertEquals(ShakuhachiNote.RE_M, ShakuhachiNote.TSU_DM.atariNote())
    assertEquals(ShakuhachiNote.CHI_M, ShakuhachiNote.RI_DM.atariNote())
  }

  @Test
  fun testAtariFrequencyCalculation() {
    val length = ShakuhachiLength.L_1_8
    val register = ShakuhachiRegister.OTSU
    val pitches = ShakuhachiPitchDatabase.getPitches(length, register)
    
    val roPitch = pitches.find { it.note == ShakuhachiNote.RO }!!
    val tsuPitch = pitches.find { it.note == ShakuhachiNote.TSU }!!
    
    // RO atari frequency should match TSU's base frequency
    assertEquals(tsuPitch.frequency, roPitch.atariFrequency, 0.1f)
  }
}
