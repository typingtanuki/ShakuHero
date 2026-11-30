package com.shaku.hero.audio

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SampleClockPlaybackTest {
  @Test
  fun scheduledNoteAndRestEventsTakeEffectAtTheirSampleFrames() {
    val generator = ToneGenerator(1_000f)
    val generation = generator.beginScheduledPlayback()

    assertTrue(generator.schedule(noteEvent(generation, startSample = 3L, durationSamples = 100L)))
    assertTrue(generator.schedule(TonePlaybackEvent.Stop(generation, samplePosition = 7L)))

    repeat(3) {
      assertEquals(0.0, generator.nextSample())
      assertFalse(generator.isNoteActive)
    }
    generator.nextSample()
    assertTrue(generator.isNoteActive)
    assertEquals(440f, generator.renderedFrequencyHz)

    repeat(3) { generator.nextSample() }
    assertTrue(generator.isNoteActive)
    generator.nextSample()
    assertFalse(generator.isNoteActive)
    assertEquals(8L, generator.currentSamplePosition)
  }

  @Test
  fun shortNoteStopsOnItsScheduledEndFrame() {
    val generator = ToneGenerator(1_000f)
    val generation = generator.beginScheduledPlayback()
    assertTrue(generator.schedule(noteEvent(generation, startSample = 2L, durationSamples = 3L)))

    repeat(2) { generator.nextSample() }
    generator.nextSample()
    assertTrue(generator.isNoteActive)
    repeat(2) { generator.nextSample() }
    assertTrue(generator.isNoteActive)
    generator.nextSample()

    assertFalse(generator.isNoteActive)
    assertEquals(6L, generator.currentSamplePosition)
  }

  @Test
  fun simultaneousControlsApplyOnTheirScheduledFrame() {
    val generator = ToneGenerator(1_000f)
    val generation = generator.beginScheduledPlayback()
    assertTrue(
      generator.schedule(
        noteEvent(
          generation = generation,
          startSample = 4L,
          durationSamples = 20L,
          vibrato = 0.4f,
          pitchBend = 2f,
        ),
      ),
    )

    repeat(4) { generator.nextSample() }
    assertEquals(0f, generator.vibratoDepth)
    generator.nextSample()

    assertEquals(0.4f, generator.vibratoDepth)
    assertEquals(2f, generator.pitchBendSemitones)
  }

  @Test
  fun scheduledPcmIsDeterministic() {
    fun render(): DoubleArray {
      val generator = ToneGenerator(8_000f)
      val generation = generator.beginScheduledPlayback()
      assertTrue(generator.schedule(noteEvent(generation, startSample = 0L, durationSamples = 96L)))
      return DoubleArray(128) { generator.nextSample() }
    }

    val firstRender = render()
    val secondRender = render()

    assertContentEquals(firstRender, secondRender)
    assertTrue(firstRender.any { sample -> sample != 0.0 })
  }

  @Test
  fun transportTracksSpeedSeekPauseResumeAndLoop() {
    val transport = SampleClockTransport(sampleRateHz = 1_000)
    transport.start(positionMs = 100L, samplePosition = 500L, speed = 2f)
    assertEquals(200L, transport.currentPositionMs(samplePosition = 550L))
    assertEquals(600L, transport.sampleForPosition(positionMs = 300L, samplePosition = 550L))

    transport.setSpeed(speed = 1f, samplePosition = 600L)
    assertEquals(400L, transport.currentPositionMs(samplePosition = 700L))
    assertEquals(400L, transport.pause(samplePosition = 700L))
    assertEquals(400L, transport.currentPositionMs(samplePosition = 900L))

    transport.resume(samplePosition = 1_000L)
    assertEquals(500L, transport.currentPositionMs(samplePosition = 1_100L))
    transport.seek(positionMs = 250L, samplePosition = 1_100L)
    assertEquals(300L, transport.currentPositionMs(samplePosition = 1_150L))
    assertEquals(1_150L, transport.sampleForPosition(positionMs = 300L, samplePosition = 1_150L))

    transport.start(positionMs = 0L, samplePosition = 0L, speed = 1f, loopStart = 100L, loopEnd = 200L)
    assertEquals(150L, transport.currentPositionMs(samplePosition = 250L))
    val fractionalTransport = SampleClockTransport(sampleRateHz = 44_100)
    fractionalTransport.start(positionMs = 0L, samplePosition = 0L)
    assertEquals(45L, fractionalTransport.sampleForPosition(positionMs = 1L, samplePosition = 1L))
    fractionalTransport.pause(samplePosition = 1L)
    fractionalTransport.startOrResume(positionMs = 0L, samplePosition = 100L, speed = 1f)
    assertEquals(1L, fractionalTransport.currentPositionMs(samplePosition = 144L))
  }

  private fun noteEvent(
    generation: Long,
    startSample: Long,
    durationSamples: Long,
    vibrato: Float = 0f,
    pitchBend: Float = 0f,
  ): TonePlaybackEvent.Note =
    TonePlaybackEvent.Note(
      generation = generation,
      samplePosition = startSample,
      durationSamples = durationSamples,
      frequency = 440f,
      volume = 0.5f,
      endVolume = 0.5f,
      attackStrength = 1f,
      releaseStrength = 0.5f,
      vibrato = vibrato,
      tremoloAmplitude = 0f,
      pitchBend = pitchBend,
      decay = 0f,
      expression = 1f,
      brightness = 0.5f,
      aftertouch = 0f,
      portamento = false,
      repeatArticulation = false,
    )
}
