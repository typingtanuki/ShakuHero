package com.shaku.hero.audio

import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiPitchDatabase
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import java.io.File
import javax.sound.sampled.AudioSystem
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertTrue

class AzumaRecordingTranscriptionTest {
  @Test
  fun transcriptionToneRenderingMatchesTheRecordingPitchTrack() {
    val recordingFile = File(javaClass.classLoader.getResource("audio/AzumaKikyoGensokyoku.wav")!!.toURI())
    val recording = readMonoPcm16(recordingFile)
    val length = ShakuhachiLength.L_1_8
    val bpm = 80
    val transcription =
      FluteTranscriptionEngine().transcribe(
        recording.samples,
        recording.sampleRate,
        FluteTranscriptionEngine.TranscriptionConfig(length, bpm),
      )
    val rendered = renderWithToneGenerator(transcription, length, bpm, recording.sampleRate)
    val sourcePitchTrack = pitchTrack(recording.samples, recording.sampleRate)
    val renderedPitchTrack = pitchTrack(rendered, recording.sampleRate)
    val comparison = comparePitchTracks(sourcePitchTrack, renderedPitchTrack, recording.sampleRate)

    val noteCount =
      transcription.count { note ->
        note.note != ShakuhachiNote.REST && note.note != ShakuhachiNote.PHRASE_END
      }
    println(
      "Azuma recording transcription: duration=${"%.1f".format(recording.samples.size.toDouble() / recording.sampleRate)}s, " +
        "events=${transcription.size}, notes=$noteCount, " +
        "renderedDuration=${"%.1f".format(rendered.size.toDouble() / recording.sampleRate)}s, " +
        "sourceVoiced=${comparison.sourceVoicedFrames}, " +
        "generatedTone=${comparison.generatedToneFrames}, " +
        "toneCoverage=${"%.1f".format(comparison.toneCoveragePercent)}%, " +
        "matched=${comparison.matchedFrames}/${comparison.generatedToneFrames}, " +
        "pitchMatch=${"%.1f".format(comparison.pitchMatchPercent)}%, " +
        "toneGapRuns=${comparison.toneGapRuns}, " +
        "longestToneGap=${comparison.longestToneGapFrames * 512 * 1000 / recording.sampleRate}ms, " +
        "bestLag=${comparison.lagFrames * 512 * 1000 / recording.sampleRate}ms",
    )
    assertTrue(transcription.isNotEmpty(), "The engine detected no notes from the Azuma recording.")
    assertTrue(rendered.isNotEmpty(), "The transcription generated no audio.")
    assertTrue(comparison.toneCoveragePercent >= 98f, "Too much source tone is missing from the rendered transcription: $comparison")
    assertTrue(comparison.pitchMatchPercent >= 85f, "The rendered pitch track diverged from the recording: $comparison")
    assertTrue(
      comparison.longestToneGapFrames * 512 * 1000 / recording.sampleRate <= 250,
      "The rendered transcription has an excessively long tone gap: $comparison",
    )
  }

  private fun comparePitchTracks(
    source: FloatArray,
    rendered: FloatArray,
    sampleRate: Int,
  ): PitchTrackComparison {
    val maxLagFrames = sampleRate * 5 / 512
    var bestLag = 0
    var bestMatchedFrames = -1
    var bestGeneratedToneFrames = 0
    var bestSourceVoicedFrames = 0
    var bestToneGapRuns = 0
    var bestLongestToneGapFrames = 0
    for (lag in -maxLagFrames..0) {
      var matchedFrames = 0
      var generatedToneFrames = 0
      var sourceVoicedFrames = 0
      var toneGapRuns = 0
      var currentToneGapFrames = 0
      var longestToneGapFrames = 0
      for (sourceIndex in source.indices) {
        val renderedIndex = sourceIndex + lag
        if (!source[sourceIndex].isFinite()) {
          longestToneGapFrames = maxOf(longestToneGapFrames, currentToneGapFrames)
          currentToneGapFrames = 0
          continue
        }
        sourceVoicedFrames++
        val renderedPitch = rendered.getOrNull(renderedIndex)
        if (renderedPitch != null && renderedPitch.isFinite()) {
          generatedToneFrames++
          currentToneGapFrames = 0
          if (centsDifference(source[sourceIndex], renderedPitch) <= 100f) matchedFrames++
        } else {
          if (currentToneGapFrames == 0) toneGapRuns++
          currentToneGapFrames++
          longestToneGapFrames = maxOf(longestToneGapFrames, currentToneGapFrames)
        }
      }
      longestToneGapFrames = maxOf(longestToneGapFrames, currentToneGapFrames)
      if (matchedFrames > bestMatchedFrames) {
        bestLag = lag
        bestMatchedFrames = matchedFrames
        bestGeneratedToneFrames = generatedToneFrames
        bestSourceVoicedFrames = sourceVoicedFrames
        bestToneGapRuns = toneGapRuns
        bestLongestToneGapFrames = longestToneGapFrames
      }
    }
    return PitchTrackComparison(
      bestLag,
      bestMatchedFrames,
      bestGeneratedToneFrames,
      bestSourceVoicedFrames,
      bestToneGapRuns,
      bestLongestToneGapFrames,
    )
  }

  private fun readMonoPcm16(file: File): Recording {
    val stream = AudioSystem.getAudioInputStream(file)
    val format = stream.format
    require(format.channels == 1 && format.sampleSizeInBits == 16) { "Expected decoded mono PCM16: $format" }
    val bytes = stream.use { it.readAllBytes() }
    val samples =
      FloatArray(bytes.size / 2) { index ->
        val low = bytes[index * 2].toInt() and 0xff
        val high = bytes[index * 2 + 1].toInt()
        ((high shl 8) or low).toShort() / 32768f
      }
    return Recording(samples, format.sampleRate.toInt())
  }

  private fun renderWithToneGenerator(
    notes: List<ShakuhachiNoteWithRegister>,
    length: ShakuhachiLength,
    bpm: Int,
    sampleRate: Int,
  ): FloatArray {
    val msPerSixteenth = 15_000.0 / bpm
    val totalDurationMs = notes.sumOf { note -> note.measuredDurationMs ?: (note.noteDuration * msPerSixteenth).toLong() }
    val output = FloatArray((totalDurationMs * sampleRate / 1000.0).roundToInt())
    val generator = ToneGenerator(sampleRate.toFloat())
    var offset = 0

    for (note in notes) {
      val durationMs = note.measuredDurationMs?.toDouble() ?: note.noteDuration * msPerSixteenth
      val sampleCount = (durationMs * sampleRate / 1000.0).roundToInt().coerceAtMost(output.size - offset)
      val pitch =
        if (note.note == ShakuhachiNote.REST || note.note == ShakuhachiNote.PHRASE_END) {
          null
        } else {
          ShakuhachiPitchDatabase
            .getPitches(
              length,
              note.register,
              includeKskSpecificNotes = true,
            ).firstOrNull { candidate -> candidate.note == note.note }
        }

      generator.targetFrequency = pitch?.frequency ?: 0f
      generator.targetVolume = if (pitch == null) 0f else 1f
      generator.attackStrength = note.attackStrength
      generator.releaseStrength = note.releaseStrength
      generator.vibratoDepth = note.vibrato
      generator.tremoloAmplitude = note.tremoloAmplitude
      generator.pitchBendSemitones = note.pitchBend
      generator.decayRate = note.decay
      generator.expression = note.expression
      generator.brightness = note.brightness
      generator.aftertouch = note.aftertouch
      generator.portamentoEnabled = note.portamento
      generator.isNoteActive = pitch != null
      repeat(sampleCount) {
        output[offset++] = generator.nextSample().toFloat()
      }
    }
    return output.copyOf(offset)
  }

  private fun pitchTrack(
    samples: FloatArray,
    sampleRate: Int,
  ): FloatArray {
    val detector = YinPitchDetector()
    val frameSize = 2048
    val hopSize = 512
    val track = FloatArray((samples.size - frameSize).coerceAtLeast(0) / hopSize + 1) { Float.NaN }
    for (frameIndex in track.indices) {
      val start = frameIndex * hopSize
      val result = detector.detectPitch(samples.copyOfRange(start, start + frameSize), sampleRate)
      if (result.confidence >= 0.35f) track[frameIndex] = result.pitch ?: Float.NaN
    }
    return track
  }

  private fun centsDifference(
    first: Float,
    second: Float,
  ): Float = abs(1200f * kotlin.math.log2(first / second))

  private data class Recording(
    val samples: FloatArray,
    val sampleRate: Int,
  )

  private data class PitchTrackComparison(
    val lagFrames: Int,
    val matchedFrames: Int,
    val generatedToneFrames: Int,
    val sourceVoicedFrames: Int,
    val toneGapRuns: Int,
    val longestToneGapFrames: Int,
  ) {
    val toneCoveragePercent: Float
      get() = if (sourceVoicedFrames == 0) 0f else generatedToneFrames * 100f / sourceVoicedFrames

    val pitchMatchPercent: Float
      get() = if (generatedToneFrames == 0) 0f else matchedFrames * 100f / generatedToneFrames
  }
}
