package com.shaku.hero.audio

import com.shaku.hero.data.NoteExpressionPoint
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.ShakuhachiSong
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlinx.coroutines.runBlocking
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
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
  fun parsedNotationVolumeFadeRendersAsLinearAmplitudeRamp() {
    val sampleRate = 22_050
    val bpm = 200
    val faded =
      ToneGeneratorTestRenderer.renderNotation(
        "乙ロvv",
        ShakuhachiLength.L_1_8,
        bpm,
        sampleRate,
      )
    val baseline =
      ToneGeneratorTestRenderer.renderNotation(
        "乙ロ",
        ShakuhachiLength.L_1_8,
        bpm,
        sampleRate,
      )

    for (startMs in listOf(50, 150, 250)) {
      val endMs = startMs + 10
      val startSample = startMs * sampleRate / 1000
      val endSample = endMs * sampleRate / 1000
      val fadedRms =
        sqrt(
          (startSample until endSample).sumOf { index -> faded[index].toDouble() * faded[index] } /
            (endSample - startSample),
        )
      val baselineRms =
        sqrt(
          (startSample until endSample).sumOf { index -> baseline[index].toDouble() * baseline[index] } /
            (endSample - startSample),
        )
      val expected = 1.0 - 0.5 * ((startMs + endMs) / 2.0 / 300.0)
      assertEquals(expected, fadedRms / baselineRms, 0.03)
    }
  }

  @Test
  fun numericVolumeAndCrescendoNotationReachTheToneGenerator() {
    val sampleRate = 22_050
    val bpm = 200
    val baseline =
      ToneGeneratorTestRenderer.renderNotation(
        "乙ロ",
        ShakuhachiLength.L_1_8,
        bpm,
        sampleRate,
      )
    val quiet =
      ToneGeneratorTestRenderer.renderNotation(
        "9乙ロ",
        ShakuhachiLength.L_1_8,
        bpm,
        sampleRate,
      )
    val crescendo =
      ToneGeneratorTestRenderer.renderNotation(
        "1乙ロ^^",
        ShakuhachiLength.L_1_8,
        bpm,
        sampleRate,
      )
    val partialFade =
      ToneGeneratorTestRenderer.renderNotation(
        "5乙ロv",
        ShakuhachiLength.L_1_8,
        bpm,
        sampleRate,
      )

    for (startMs in listOf(50, 150, 250)) {
      val endMs = startMs + 10
      val startSample = startMs * sampleRate / 1000
      val endSample = endMs * sampleRate / 1000
      val baselineRms =
        sqrt(
          (startSample until endSample).sumOf { index -> baseline[index].toDouble() * baseline[index] } /
            (endSample - startSample),
        )
      val quietRms =
        sqrt(
          (startSample until endSample).sumOf { index -> quiet[index].toDouble() * quiet[index] } /
            (endSample - startSample),
        )
      val crescendoRms =
        sqrt(
          (startSample until endSample).sumOf { index -> crescendo[index].toDouble() * crescendo[index] } /
            (endSample - startSample),
        )
      val partialFadeRms =
        sqrt(
          (startSample until endSample).sumOf { index -> partialFade[index].toDouble() * partialFade[index] } /
            (endSample - startSample),
        )
      val midpointProgress = (startMs + endMs) / 2.0 / 300.0

      assertEquals(0.9, quietRms / baselineRms, 0.03)
      assertEquals(0.1 + 0.5 * midpointProgress, crescendoRms / baselineRms, 0.03)
      assertEquals(0.5 * (1.0 - 0.25 * midpointProgress), partialFadeRms / baselineRms, 0.03)
    }
  }

  @Test
  fun explicitVolumeEndpointsReachToneGeneratorForShortSegments() =
    runBlocking {
      val source =
        ShakuhachiNoteWithRegister(
          ShakuhachiNote.RO,
          ShakuhachiRegister.OTSU,
          noteDuration = 4,
          volumeFadeCount = 2,
        )
      val firstHalf = source.volumeSegment(0.0, 0.5).copy(noteDuration = 2)
      val secondHalf = source.volumeSegment(0.5, 1.0).copy(noteDuration = 2)
      val firstPlayer = RecordingTonePlayer()
      val secondPlayer = RecordingTonePlayer()

      firstPlayer.playNoteWithExpressionCurve(
        frequency = 293.66f,
        note = firstHalf,
        song = ShakuhachiSong(id = "first", title = "First", notes = listOf(firstHalf)),
        noteStartInSixteenths = 0.0,
        bpm = 80,
        durationMs = 500,
        startProgress = 0f,
        waitScale = 0f,
      )
      secondPlayer.playNoteWithExpressionCurve(
        frequency = 293.66f,
        note = secondHalf,
        song = ShakuhachiSong(id = "second", title = "Second", notes = listOf(secondHalf)),
        noteStartInSixteenths = 0.0,
        bpm = 80,
        durationMs = 500,
        startProgress = 0f,
        waitScale = 0f,
      )

      assertEquals(0.75f, firstPlayer.calls.single().endVolume)
      assertEquals(0.75f, secondPlayer.calls.single().startVolume)
      assertEquals(0.5f, secondPlayer.calls.single().endVolume)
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
  fun appliesBendAndModulationAtTheSameExpressionTime() =
    runBlocking {
      val note =
        ShakuhachiNoteWithRegister(
          ShakuhachiNote.RO,
          ShakuhachiRegister.OTSU,
          noteDuration = 8,
          repeatArticulation = true,
          expressionCurve =
            listOf(
              NoteExpressionPoint(0.0, pitchBend = 0f, vibrato = 0f),
              NoteExpressionPoint(4.0, pitchBend = 0.5f),
              NoteExpressionPoint(4.0, vibrato = 0.75f),
            ),
        )
      val player = RecordingTonePlayer()

      player.playNoteWithExpressionCurve(
        frequency = 293.66f,
        note = note,
        song = ShakuhachiSong(id = "song", title = "Song", notes = listOf(note)),
        noteStartInSixteenths = 0.0,
        bpm = 120,
        durationMs = 1000,
        startProgress = 0f,
        waitScale = 0f,
      )

      assertEquals(2, player.calls.size)
      assertEquals(500L, player.calls[0].durationMs)
      assertEquals(0.5f, player.calls[1].pitchBend)
      assertEquals(0.75f, player.calls[1].vibrato)
      assertEquals(listOf(true, false), player.calls.map { call -> call.repeatArticulation })
    }

  @Test
  fun expressionSegmentsAreScheduledOnExactSampleFrames() =
    runBlocking {
      val note =
        ShakuhachiNoteWithRegister(
          note = ShakuhachiNote.RO,
          register = ShakuhachiRegister.OTSU,
          noteDuration = 8,
          repeatArticulation = true,
          expressionCurve =
            listOf(
              NoteExpressionPoint(0.0, pitchBend = 0f, vibrato = 0f),
              NoteExpressionPoint(4.0, pitchBend = 0.5f),
              NoteExpressionPoint(4.0, vibrato = 0.75f),
            ),
        )
      val player = SampleClockRecordingTonePlayer()

      player.playNoteWithExpressionCurve(
        frequency = 293.66f,
        note = note,
        song = ShakuhachiSong(id = "song", title = "Song", notes = listOf(note)),
        noteStartInSixteenths = 0.0,
        bpm = 120,
        durationMs = 1_000,
        startProgress = 0f,
      )

      val scheduledNotes = player.events.filterIsInstance<TonePlaybackEvent.Note>()
      assertEquals(2, scheduledNotes.size)
      assertEquals(listOf(0L, 500L), scheduledNotes.map { event -> event.samplePosition })
      assertEquals(listOf(500L, 500L), scheduledNotes.map { event -> event.durationSamples })
      assertEquals(0.5f, scheduledNotes[1].pitchBend)
      assertEquals(0.75f, scheduledNotes[1].vibrato)
      assertTrue(scheduledNotes[0].retrigger)
      assertFalse(scheduledNotes[1].retrigger)
    }

  @Test
  fun restoresExpressionAndVolumeBeforeResumedPlayback() =
    runBlocking {
      val note =
        ShakuhachiNoteWithRegister(
          ShakuhachiNote.RO,
          ShakuhachiRegister.OTSU,
          noteDuration = 8,
          vibrato = 0f,
          pitchBend = 0f,
          expression = 0.25f,
          repeatArticulation = true,
          expressionCurve =
            listOf(
              NoteExpressionPoint(0.0, pitchBend = 0f, vibrato = 0f, expression = 0.25f),
              NoteExpressionPoint(4.0, pitchBend = 0.5f),
              NoteExpressionPoint(4.0, vibrato = 0.75f),
              NoteExpressionPoint(4.0, expression = 0.75f),
            ),
          volume = 0.8f,
          endVolume = 0.2f,
        )
      val player = RecordingTonePlayer()

      player.playNoteWithExpressionCurve(
        frequency = 293.66f,
        note = note,
        song = ShakuhachiSong(id = "song", title = "Song", notes = listOf(note)),
        noteStartInSixteenths = 0.0,
        bpm = 120,
        durationMs = 1000,
        startProgress = 0.5f,
        waitScale = 0f,
      )

      val resumedCall = player.calls.single()
      assertEquals(500L, resumedCall.durationMs)
      assertEquals(0.5f, resumedCall.startVolume)
      assertEquals(0.2f, resumedCall.endVolume, 0.0001f)
      assertEquals(0.5f, resumedCall.pitchBend)
      assertEquals(0.75f, resumedCall.vibrato)
      assertEquals(0.75f, resumedCall.expression)
      assertFalse(resumedCall.repeatArticulation)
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

  private class SampleClockRecordingTonePlayer : SampleClockTonePlayer {
    override val sampleRateHz: Int = 1_000
    val events = mutableListOf<TonePlaybackEvent>()
    private var position = 0L
    private var generation = 0L

    override fun currentSamplePosition(): Long = position

    override fun beginScheduledPlayback(): Long {
      generation++
      return generation
    }

    override fun schedule(event: TonePlaybackEvent): Boolean {
      events.add(event)
      position =
        when (event) {
          is TonePlaybackEvent.Note -> maxOf(position, event.samplePosition + event.durationSamples)
          is TonePlaybackEvent.Stop -> maxOf(position, event.samplePosition)
        }
      return true
    }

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
      error("Sample-clock playback should schedule events directly.")
    }

    override fun stopTone() = Unit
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
