package com.shaku.hero.cli

import com.shaku.hero.audio.TonePlayer
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiPitchDatabase
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.SongNotationParser
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class NotationSongPlayerTest {
  @Test
  fun selectedLengthSetsPitchAndRestsRemainSilent() =
    runBlocking {
      val song = SongNotationParser.parseSongText("ロ|0|")
      val shortLengthPlayer = RecordingTonePlayer()
      val longLengthPlayer = RecordingTonePlayer()

      NotationSongPlayer.play(song, ShakuhachiLength.L_1_8, shortLengthPlayer)
      NotationSongPlayer.play(song, ShakuhachiLength.L_2_0, longLengthPlayer)

      val shortPitch =
        ShakuhachiPitchDatabase
          .getPitches(ShakuhachiLength.L_1_8, ShakuhachiRegister.OTSU)
          .first { pitch -> pitch.note == ShakuhachiNote.RO }
      val longPitch =
        ShakuhachiPitchDatabase
          .getPitches(ShakuhachiLength.L_2_0, ShakuhachiRegister.OTSU)
          .first { pitch -> pitch.note == ShakuhachiNote.RO }

      assertEquals(1, shortLengthPlayer.tones.size)
      assertEquals(1, longLengthPlayer.tones.size)
      assertEquals(shortPitch.frequency, shortLengthPlayer.tones.single().frequency)
      assertEquals(longPitch.frequency, longLengthPlayer.tones.single().frequency)
      assertEquals(375L, shortLengthPlayer.tones.single().durationMs)
      assertTrue(shortLengthPlayer.stopCount >= 2)
      assertTrue(longLengthPlayer.stopCount >= 2)
      assertTrue(shortLengthPlayer.tones.single().frequency != longLengthPlayer.tones.single().frequency)
    }

  private class RecordingTonePlayer : TonePlayer {
    val tones = mutableListOf<PlayedTone>()
    var stopCount = 0

    override fun playTone(
      frequency: Float,
      durationMs: Long,
      volume: Float,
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
      repeatArticulation: Boolean,
      endVolume: Float,
    ) {
      tones.add(PlayedTone(frequency, durationMs))
    }

    override fun stopTone() {
      stopCount++
    }
  }

  private data class PlayedTone(
    val frequency: Float,
    val durationMs: Long,
  )
}
