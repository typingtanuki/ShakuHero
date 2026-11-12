package com.shaku.hero.audio

import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiPitchDatabase
import com.shaku.hero.data.ShakuhachiSong
import com.shaku.hero.data.SongNotationParser
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlinx.coroutines.runBlocking
import kotlin.math.roundToInt

internal object ToneGeneratorTestRenderer {
  fun renderNotation(
    notation: String,
    length: ShakuhachiLength,
    bpm: Int,
    sampleRate: Int,
  ): FloatArray = renderNotes(SongNotationParser.parseNotation(notation).second, length, bpm, sampleRate)

  fun renderNotes(
    notes: List<ShakuhachiNoteWithRegister>,
    length: ShakuhachiLength,
    bpm: Int,
    sampleRate: Int,
  ): FloatArray =
    runBlocking {
      require(bpm > 0)
      val song =
        ShakuhachiSong(
          id = "tone-generator-test",
          title = "Tone generator test",
          notes = notes,
          initialTempoBpm = bpm.toFloat(),
        )
      val durationsMs =
        notes.map { note ->
          note.measuredDurationMs ?: (note.noteDuration * 15_000.0 / bpm).toLong()
        }
      val expectedSamples =
        durationsMs.sumOf { durationMs -> (durationMs * sampleRate / 1000.0).roundToInt().coerceAtLeast(0) }
      val segmentAllowance = notes.sumOf { it.expressionCurve.size + 1 }
      val player = GeneratorBackedTonePlayer(sampleRate, FloatArray(expectedSamples + segmentAllowance))

      notes.forEachIndexed { index, note ->
        val durationMs = durationsMs[index]
        when (note.note) {
          ShakuhachiNote.REST -> player.renderSilence(durationMs)
          ShakuhachiNote.PHRASE_END -> player.stopTone()
          else -> {
            val pitch =
              ShakuhachiPitchDatabase
                .getPitches(length, note.register)
                .firstOrNull { it.note == note.note }
                ?: error("No pitch for ${note.note}/${note.register} at $length")
            player.playNoteWithExpressionCurve(
              frequency = pitch.frequency,
              note = note,
              song = song,
              noteStartInSixteenths = song.noteStartInSixteenths(index),
              bpm = bpm,
              durationMs = durationMs,
              startProgress = 0f,
              waitScale = 0f,
              style = SongToneStyle.NEUTRAL,
              repeatArticulation = note.hasRepeatArticulationAfter(notes.getOrNull(index - 1)),
            )
          }
        }
      }
      player.samples()
    }

  private class GeneratorBackedTonePlayer(
    private val sampleRate: Int,
    private val output: FloatArray,
  ) : TonePlayer {
    private val generator = ToneGenerator(sampleRate.toFloat())
    private var offset = 0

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
      if (repeatArticulation) generator.triggerRepeatArticulation()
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
      generator.isNoteActive = true
      renderSamples(durationMs)
    }

    override fun stopTone() {
      generator.isNoteActive = false
    }

    fun renderSilence(durationMs: Long) {
      stopTone()
      renderSamples(durationMs)
    }

    fun samples(): FloatArray = output.copyOf(offset)

    private fun renderSamples(durationMs: Long) {
      val sampleCount = (durationMs * sampleRate / 1000f).roundToInt().coerceAtLeast(0)
      repeat(sampleCount) {
        output[offset++] = generator.nextSample().toFloat()
      }
    }
  }
}
