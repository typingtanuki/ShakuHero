package com.shaku.hero.audio

import com.shaku.hero.data.NoteExpressionPoint
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.ShakuhachiSong
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlinx.coroutines.runBlocking
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.TimeSource

class TonePlayerExpressionTest {
  @Test
  fun playbackWaitsForTheFinalToneSegment() =
    runBlocking {
      val note =
        ShakuhachiNoteWithRegister(
          note = ShakuhachiNote.RO,
          register = ShakuhachiRegister.OTSU,
          noteDuration = 1,
        )
      val player = RecordingTonePlayer()
      val song = ShakuhachiSong(id = "song", title = "Song", notes = listOf(note))
      val startedAt = TimeSource.Monotonic.markNow()

      player.playNoteWithExpressionCurve(
        frequency = 293.66f,
        note = note,
        song = song,
        noteStartInSixteenths = 0.0,
        bpm = 80,
        durationMs = 50,
        startProgress = 0f,
        waitScale = 1f,
        style = SongToneStyle.NEUTRAL,
      )

      assertTrue(startedAt.elapsedNow().inWholeMilliseconds >= 40, "Playback returned before its note duration elapsed.")
      assertEquals(50L, player.calls.single().durationMs)
    }

  @Test
  fun notationVolumeFadeRendersAsLinearAmplitudeRamp() =
    runBlocking {
      val note =
        ShakuhachiNoteWithRegister(
          note = ShakuhachiNote.RO,
          register = ShakuhachiRegister.OTSU,
          noteDuration = 8,
          volumeFadeCount = 2,
        )
      val faded = RenderingTonePlayer()
      val baseline = RenderingTonePlayer()
      val song = ShakuhachiSong(id = "fade", title = "Fade", notes = listOf(note))

      faded.playNoteWithExpressionCurve(
        frequency = 293.66f,
        note = note,
        song = song,
        noteStartInSixteenths = 0.0,
        bpm = 80,
        durationMs = 300,
        startProgress = 0f,
        waitScale = 0f,
      )
      baseline.playNoteWithExpressionCurve(
        frequency = 293.66f,
        note = note.copy(volumeFadeCount = 0),
        song = song,
        noteStartInSixteenths = 0.0,
        bpm = 80,
        durationMs = 300,
        startProgress = 0f,
        waitScale = 0f,
      )

      for (startMs in listOf(50, 150, 250)) {
        val endMs = startMs + 10
        val startSample = (startMs * RenderingTonePlayer.SAMPLE_RATE / 1000f).toInt()
        val endSample = (endMs * RenderingTonePlayer.SAMPLE_RATE / 1000f).toInt()
        val fadedRms =
          sqrt(faded.samples.subList(startSample, endSample).sumOf { it * it } / (endSample - startSample))
        val baselineRms =
          sqrt(baseline.samples.subList(startSample, endSample).sumOf { it * it } / (endSample - startSample))
        val expected = 1.0 - 0.5 * ((startMs + endMs) / 2.0 / 300.0)
        assertEquals(expected, fadedRms / baselineRms, 0.03)
      }
    }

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

      val interpretivePlayer = RecordingTonePlayer()
      interpretivePlayer.playNoteWithExpressionCurve(
        frequency = 293.66f,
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
      assertTrue(interpretivePlayer.calls.any { it.vibrato == 0.14f })
      assertTrue(interpretivePlayer.calls.any { it.pitchBend == 0.08f })
      assertTrue(interpretivePlayer.calls.any { it.pitchBend == -0.05f })

      val resumedPlayer = RecordingTonePlayer()
      resumedPlayer.playNoteWithExpressionCurve(
        frequency = 293.66f,
        note = note,
        song = song,
        noteStartInSixteenths = 0.0,
        bpm = 80,
        durationMs = 1000,
        startProgress = 0.5f,
        waitScale = 0f,
        style = SongToneStyle.INTERPRETIVE,
      )
      assertTrue(resumedPlayer.calls.isNotEmpty())
    }

  @Test
  fun repeatedNoteUsesAQuietBreak() =
    runBlocking {
      val note =
        ShakuhachiNoteWithRegister(
          note = ShakuhachiNote.RO,
          register = ShakuhachiRegister.OTSU,
          noteDuration = 4,
          repeatArticulation = true,
        )
      val player = RecordingTonePlayer()

      player.playNoteWithExpressionCurve(
        frequency = 293.66f,
        note = note,
        song = ShakuhachiSong(id = "song", title = "Song", notes = listOf(note)),
        noteStartInSixteenths = 0.0,
        bpm = 80,
        durationMs = 500,
        startProgress = 0f,
        waitScale = 0f,
        style = SongToneStyle.INTERPRETIVE,
      )

      assertTrue(player.calls.first().repeatArticulation)
    }

  @Test
  fun midiVolumeCurveChangesPlaybackAmplitude() =
    runBlocking {
      val note =
        ShakuhachiNoteWithRegister(
          ShakuhachiNote.RO,
          ShakuhachiRegister.OTSU,
          noteDuration = 8,
          expression = 0.25f,
          expressionCurve =
            listOf(
              NoteExpressionPoint(0.0, expression = 0.25f),
              NoteExpressionPoint(4.0, expression = 0.75f),
            ),
        )
      val player = RecordingTonePlayer()

      player.playNoteWithExpressionCurve(
        frequency = 293.66f,
        note = note,
        song = ShakuhachiSong(id = "song", title = "Song", notes = listOf(note)),
        noteStartInSixteenths = 0.0,
        bpm = 80,
        durationMs = 1000,
        startProgress = 0f,
        waitScale = 0f,
      )

      assertEquals(listOf(0.25f, 0.75f), player.calls.map { it.expression })
    }

  @Test
  fun interpretiveSustainedNotesTaperByOneThirdAcrossFourWholeNotes() =
    runBlocking {
      val player = RecordingTonePlayer()
      val note =
        ShakuhachiNoteWithRegister(
          note = ShakuhachiNote.RO,
          register = ShakuhachiRegister.OTSU,
          noteDuration = 64,
          measuredDurationMs = 1000L,
        )
      player.playNoteWithExpressionCurve(
        frequency = 293.66f,
        note = note,
        song = ShakuhachiSong(id = "song", title = "Song", notes = listOf(note)),
        noteStartInSixteenths = 0.0,
        bpm = 80,
        durationMs = 1000,
        startProgress = 0f,
        waitScale = 0f,
        style = SongToneStyle.INTERPRETIVE,
      )
      assertEquals(1f, player.calls.first().startVolume)
      assertEquals(2f / 3f, player.calls.last().endVolume, 0.001f)

      val wholeNote = note.copy(noteDuration = 16)
      val wholeNotePlayer = RecordingTonePlayer()
      wholeNotePlayer.playNoteWithExpressionCurve(
        frequency = 293.66f,
        note = wholeNote,
        song = ShakuhachiSong(id = "song", title = "Song", notes = listOf(wholeNote)),
        noteStartInSixteenths = 0.0,
        bpm = 80,
        durationMs = 1000,
        startProgress = 0f,
        waitScale = 0f,
        style = SongToneStyle.INTERPRETIVE,
      )
      assertTrue(wholeNotePlayer.calls.all { it.startVolume == 1f && it.endVolume == 1f })
    }

  private class RecordingTonePlayer : TonePlayer {
    val calls = mutableListOf<ToneCall>()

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
      calls.add(ToneCall(durationMs, vibrato, pitchBend, repeatArticulation, volume, endVolume, expression))
    }

    override fun stopTone() = Unit
  }

  private class RenderingTonePlayer : TonePlayer {
    private val generator = ToneGenerator(SAMPLE_RATE)
    val samples = mutableListOf<Double>()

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
      generator.targetFrequency = frequency
      generator.setVolumeRamp(volume, endVolume, durationMs)
      generator.attackStrength = attackStrength
      generator.releaseStrength = releaseStrength
      generator.vibratoDepth = vibrato
      generator.tremoloAmplitude = tremoloAmplitude
      generator.pitchBendSemitones = pitchBend
      generator.decayRate = decay
      generator.expression = expression
      generator.brightness = brightness
      generator.aftertouch = aftertouch
      generator.portamentoEnabled = portamento
      if (repeatArticulation) generator.triggerRepeatArticulation()
      generator.isNoteActive = true
      val sampleCount = (durationMs * SAMPLE_RATE / 1000f).toInt()
      repeat(sampleCount) { samples.add(generator.nextSample()) }
      generator.isNoteActive = false
    }

    override fun stopTone() = Unit

    companion object {
      const val SAMPLE_RATE = 22_050f
    }
  }

  private data class ToneCall(
    val durationMs: Long,
    val vibrato: Float,
    val pitchBend: Float,
    val repeatArticulation: Boolean,
    val startVolume: Float,
    val endVolume: Float,
    val expression: Float,
  )
}
