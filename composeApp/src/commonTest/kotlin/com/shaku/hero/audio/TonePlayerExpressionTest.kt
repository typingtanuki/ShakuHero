package com.shaku.hero.audio

import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.ShakuhachiSong
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TonePlayerExpressionTest {
  @Test
  fun neutralAndInterpretiveSongRenderingAreDistinct() =
    runBlocking {
      val note =
        ShakuhachiNoteWithRegister(
          ShakuhachiNote.RO,
          ShakuhachiRegister.OTSU,
          noteDuration = 8,
          measuredDurationMs = 1000L,
        )
      val song = ShakuhachiSong(id = "song", title = "Song", notes = listOf(note))
      val neutralPlayer = RecordingTonePlayer()
      neutralPlayer.playNoteWithExpressionCurve(
        frequency = 293.66f,
        atariFrequency = 349.23f,
        note = note,
        song = song,
        noteStartInSixteenths = 0.0,
        bpm = 80,
        durationMs = 1000,
        startProgress = 0f,
        waitScale = 0f,
        style = SongToneStyle.NEUTRAL,
      )
      assertEquals(1, neutralPlayer.calls.size)
      assertFalse(neutralPlayer.calls.first().atariOnAttack)

      val interpretivePlayer = RecordingTonePlayer()
      interpretivePlayer.playNoteWithExpressionCurve(
        frequency = 293.66f,
        atariFrequency = 349.23f,
        note = note,
        song = song,
        noteStartInSixteenths = 0.0,
        bpm = 80,
        durationMs = 1000,
        startProgress = 0f,
        waitScale = 0f,
        style = SongToneStyle.INTERPRETIVE,
      )

      assertTrue(interpretivePlayer.calls.size > neutralPlayer.calls.size)
      assertEquals(1000L, interpretivePlayer.calls.sumOf { it.durationMs })
      assertTrue(interpretivePlayer.calls.first().atariOnAttack)
      assertTrue(interpretivePlayer.calls.any { it.vibrato == 0.14f })
      assertTrue(interpretivePlayer.calls.any { it.pitchBend == 0.08f })
      assertTrue(interpretivePlayer.calls.any { it.pitchBend == -0.05f })

      val resumedPlayer = RecordingTonePlayer()
      resumedPlayer.playNoteWithExpressionCurve(
        frequency = 293.66f,
        atariFrequency = 349.23f,
        note = note,
        song = song,
        noteStartInSixteenths = 0.0,
        bpm = 80,
        durationMs = 1000,
        startProgress = 0.5f,
        waitScale = 0f,
        style = SongToneStyle.INTERPRETIVE,
      )
      assertFalse(resumedPlayer.calls.first().atariOnAttack)
    }

  private class RecordingTonePlayer : TonePlayer {
    val calls = mutableListOf<ToneCall>()

    override fun playTone(
      frequency: Float,
      durationMs: Long,
      volume: Float,
      atariFrequency: Float?,
      attackStrength: Float,
      releaseStrength: Float,
      vibrato: Float,
      tremoloAmplitude: Float,
      pitchBend: Float,
      decay: Float,
      expression: Float,
      brightness: Float,
      aftertouch: Float,
      portamento: Boolean,
      atariOnAttack: Boolean,
    ) {
      calls.add(ToneCall(durationMs, vibrato, pitchBend, atariOnAttack))
    }

    override fun stopTone() = Unit
  }

  private data class ToneCall(
    val durationMs: Long,
    val vibrato: Float,
    val pitchBend: Float,
    val atariOnAttack: Boolean,
  )
}
