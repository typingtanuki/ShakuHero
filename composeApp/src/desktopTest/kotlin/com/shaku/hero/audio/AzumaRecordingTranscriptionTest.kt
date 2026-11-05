package com.shaku.hero.audio

import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiPitchDatabase
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import java.io.File
import javax.sound.sampled.AudioSystem
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertTrue

class AzumaRecordingTranscriptionTest {
  private companion object {
    const val BASELINE_FRAME_SIZE = 2048
    const val BASELINE_HOP_SIZE = 512
    const val MINIMUM_WINDOW_RELIABILITY_PERCENT = 94f
    const val MAX_PITCH_ERROR_CENTS = 100f
    const val MAX_VOLUME_ERROR_DB = 6f
    const val MIN_POWER_THRESHOLD = 0.005f
  }

  @Test
  fun transcriptionToneRenderingMatchesPitchAndVolumeInShortWindows() {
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
    val rendered = ToneGeneratorTestRenderer.renderNotes(transcription, length, bpm, recording.sampleRate)
    val flatRendered =
      ToneGeneratorTestRenderer.renderNotes(
        transcription.map { note -> note.copy(volume = 1f, volumeFadeCount = 0, volumeCrescendoCount = 0) },
        length,
        bpm,
        recording.sampleRate,
      )
    val startingVolumeRendered =
      ToneGeneratorTestRenderer.renderNotes(
        transcription.map { note -> note.copy(volumeFadeCount = 0, volumeCrescendoCount = 0) },
        length,
        bpm,
        recording.sampleRate,
      )
    val sourceStart =
      firstVoicedSample(recording.samples, recording.sampleRate)
        ?: error("No voiced start was detected in the Azuma recording.")
    val renderedStart =
      firstVoicedSample(rendered, recording.sampleRate)
        ?: error("No voiced start was detected in the rendered transcription.")

    val sourceFromOnset = recording.samples.copyOfRange(sourceStart, recording.samples.size)
    val renderedFromOnset = rendered.copyOfRange(renderedStart, rendered.size)
    val windowSelection = selectShortestReliableWindow(sourceFromOnset, renderedFromOnset, recording.sampleRate)
    val sourceTrailingSilenceMs =
      trailingLowVolumeMs(windowSelection.sourceWindows, sourceFromOnset.size, windowSelection.windowSize, recording.sampleRate)
    val renderedTrailingSilenceMs =
      trailingLowVolumeMs(windowSelection.renderedWindows, renderedFromOnset.size, windowSelection.windowSize, recording.sampleRate)
    val comparison =
      compareWindows(
        windowSelection.sourceWindows,
        windowSelection.renderedWindows,
        windowSelection.hopSize,
        recording.sampleRate,
      )
    val flatRenderedStart =
      firstVoicedSample(flatRendered, recording.sampleRate)
        ?: error("No voiced start was detected in the flat-volume transcription.")
    val flatRenderedFromOnset = flatRendered.copyOfRange(flatRenderedStart, flatRendered.size)
    val flatWindows =
      pitchWindows(
        flatRenderedFromOnset,
        recording.sampleRate,
        windowSelection.windowSize,
        windowSelection.hopSize,
      )
    val flatComparison =
      compareWindows(
        windowSelection.sourceWindows,
        flatWindows,
        windowSelection.hopSize,
        recording.sampleRate,
      )
    val startingVolumeStart =
      firstVoicedSample(startingVolumeRendered, recording.sampleRate)
        ?: error("No voiced start was detected in the starting-volume transcription.")
    val startingVolumeFromOnset = startingVolumeRendered.copyOfRange(startingVolumeStart, startingVolumeRendered.size)
    val startingVolumeWindows =
      pitchWindows(
        startingVolumeFromOnset,
        recording.sampleRate,
        windowSelection.windowSize,
        windowSelection.hopSize,
      )
    val startingVolumeComparison =
      compareWindows(
        windowSelection.sourceWindows,
        startingVolumeWindows,
        windowSelection.hopSize,
        recording.sampleRate,
      )
    val gapStartMs = comparison.longestPitchGapStartSample * 1000.0 / recording.sampleRate
    val gapEndMs = gapStartMs + comparison.longestPitchGapMs
    val gapEvents = transcriptionEventsOverlapping(transcription, gapStartMs, gapEndMs, bpm)
    val baselineGapWindows =
      pitchWindows(sourceFromOnset, recording.sampleRate, BASELINE_FRAME_SIZE, BASELINE_HOP_SIZE)
    val baselineGapIndex =
      (comparison.longestPitchGapStartSample.toFloat() / BASELINE_HOP_SIZE).roundToInt()
    val baselineGapPitch = baselineGapWindows.getOrNull(baselineGapIndex)?.pitch
    val closestGapTarget =
      ShakuhachiPitchDatabase
        .findClosestPitchWithRegister(comparison.longestPitchGapSourcePitch, length)
        ?.pitch
    val closestGapTargetDescription =
      closestGapTarget?.let { pitch ->
        "${pitch.note}/${pitch.register} @ ${"%.1f".format(pitch.frequency)} Hz " +
          "(${"%.0f".format(centsDifference(comparison.longestPitchGapSourcePitch, pitch.frequency))}c)"
      } ?: "none"
    val gapWindowEndSample =
      comparison.longestPitchGapStartSample +
        comparison.longestPitchGapMs * recording.sampleRate / 1000
    val sourceGapRms =
      median(
        windowSelection.sourceWindows
          .filter { window ->
            window.startSample >= comparison.longestPitchGapStartSample &&
              window.startSample < gapWindowEndSample
          }.map { window -> window.rms },
      )
    val medianSourcePitchRms =
      median(windowSelection.sourceWindows.filter { window -> window.pitch != null }.map { window -> window.rms })
    val gapLevelVsMedianPitchDb = 20f * log10(sourceGapRms / medianSourcePitchRms)
    val noteCount =
      transcription.count { note ->
        note.note != ShakuhachiNote.REST && note.note != ShakuhachiNote.PHRASE_END
      }
    println(
      "Azuma window comparison: recordingDuration=${"%.1f".format(recording.samples.size.toDouble() / recording.sampleRate)}s, " +
        "renderedDuration=${"%.1f".format(rendered.size.toDouble() / recording.sampleRate)}s, " +
        "skippedLeadingSilence=${sourceStart * 1000 / recording.sampleRate}ms/" +
        "${renderedStart * 1000 / recording.sampleRate}ms, " +
        "trailingLowVolume=${sourceTrailingSilenceMs}ms/${renderedTrailingSilenceMs}ms, notes=$noteCount, " +
        "window=${windowSelection.windowSize} samples (${windowSelection.windowSize * 1000 / recording.sampleRate}ms), " +
        "hop=${windowSelection.hopSize * 1000 / recording.sampleRate}ms, " +
        "testedWindows=${windowSelection.testedCandidates.joinToString()}, " +
        "baselinePitchReliability=${"%.1f".format(windowSelection.reliabilityPercent)}%, " +
        "sourcePitchWindows=${comparison.sourcePitchWindows}, " +
        "generatedPitchWindows=${comparison.generatedPitchWindows}, " +
        "pitchCoverage=${"%.1f".format(comparison.pitchCoveragePercent)}%, " +
        "pitchMatch=${"%.1f".format(comparison.pitchMatchPercent)}%, " +
        "volumeMatch=${"%.1f".format(comparison.volumeMatchPercent)}% " +
        "(starting-volume=${"%.1f".format(startingVolumeComparison.volumeMatchPercent)}%, " +
        "flat-volume=${"%.1f".format(flatComparison.volumeMatchPercent)}%), " +
        "longestPitchGap=${comparison.longestPitchGapMs}ms at ${gapStartMs.roundToInt()}ms after onset, " +
        "sourcePitch=${"%.1f".format(comparison.longestPitchGapSourcePitch)}Hz, events=$gapEvents, " +
        "baselineGapPitch=${baselineGapPitch?.let { pitch -> "%.1f".format(pitch) } ?: "none"}, " +
        "closestGapTarget=$closestGapTargetDescription, " +
        "gapLevel=${"%.1f".format(gapLevelVsMedianPitchDb)}dB vs median pitched window, " +
        "worstPitchError=${"%.0f".format(comparison.worstPitchErrorCents)}c, " +
        "worstVolumeError=${"%.1f".format(comparison.worstVolumeErrorDb)}dB",
    )
    assertTrue(transcription.isNotEmpty(), "The engine detected no notes from the Azuma recording.")
    assertTrue(rendered.isNotEmpty(), "The transcription generated no audio.")
    assertTrue(comparison.pitchCoveragePercent >= 90f, "Too many source pitch windows have no generated tone: $comparison")
    assertTrue(comparison.pitchMatchPercent >= 75f, "Too many local pitch windows differ from the recording: $comparison")
    assertTrue(comparison.volumeMatchPercent >= 60f, "Too many local volume windows differ from the recording: $comparison")
    assertTrue(comparison.longestPitchGapMs <= 275, "The rendered tune has an excessively long pitch gap: $comparison")
  }

  private fun firstVoicedSample(
    samples: FloatArray,
    sampleRate: Int,
  ): Int? =
    pitchWindows(samples, sampleRate, BASELINE_FRAME_SIZE, BASELINE_HOP_SIZE)
      .firstOrNull { window -> window.pitch != null }
      ?.startSample

  private fun trailingLowVolumeMs(
    windows: List<PitchWindow>,
    sampleCount: Int,
    frameSize: Int,
    sampleRate: Int,
  ): Int {
    val lastAudibleWindow =
      windows.lastOrNull { window -> window.rms >= MIN_POWER_THRESHOLD }
        ?: return sampleCount * 1000 / sampleRate
    val lastAudibleSample = lastAudibleWindow.startSample + frameSize
    return (sampleCount - lastAudibleSample) * 1000 / sampleRate
  }

  private fun transcriptionEventsOverlapping(
    notes: List<ShakuhachiNoteWithRegister>,
    startMs: Double,
    endMs: Double,
    bpm: Int,
  ): String {
    var elapsedMs = 0.0
    val overlappingEvents = mutableListOf<String>()
    for (index in notes.indices) {
      val note = notes[index]
      val durationMs = note.measuredDurationMs?.toDouble() ?: note.noteDuration * 15_000.0 / bpm
      val noteEndMs = elapsedMs + durationMs
      if (elapsedMs < endMs && noteEndMs > startMs) {
        overlappingEvents.add("$index:${note.note}/${note.register}(${durationMs.roundToInt()}ms)")
      }
      elapsedMs = noteEndMs
    }
    return overlappingEvents.joinToString()
  }

  private fun selectShortestReliableWindow(
    source: FloatArray,
    rendered: FloatArray,
    sampleRate: Int,
  ): WindowSelection {
    val sourceBaseline = pitchWindows(source, sampleRate, BASELINE_FRAME_SIZE, BASELINE_HOP_SIZE)
    val renderedBaseline = pitchWindows(rendered, sampleRate, BASELINE_FRAME_SIZE, BASELINE_HOP_SIZE)
    val candidates =
      listOf(128, 192, 256, 320, 384, 512, 768, 1024, 1536, BASELINE_FRAME_SIZE)

    val candidateReliabilities = mutableListOf<String>()
    for (windowSize in candidates) {
      val hopSize = minOf(windowSize / 2, BASELINE_HOP_SIZE)
      val sourceWindows = pitchWindows(source, sampleRate, windowSize, hopSize)
      val renderedWindows = pitchWindows(rendered, sampleRate, windowSize, hopSize)
      val sourceReliability = pitchReliability(sourceBaseline, sourceWindows, windowSize, hopSize)
      val renderedReliability = pitchReliability(renderedBaseline, renderedWindows, windowSize, hopSize)
      val reliabilityPercent = minOf(sourceReliability, renderedReliability)
      candidateReliabilities.add(
        "$windowSize samples: source=${"%.1f".format(sourceReliability)}%, " +
          "generated=${"%.1f".format(renderedReliability)}%",
      )
      if (reliabilityPercent >= MINIMUM_WINDOW_RELIABILITY_PERCENT) {
        return WindowSelection(
          windowSize,
          hopSize,
          sourceWindows,
          renderedWindows,
          reliabilityPercent,
          candidateReliabilities,
        )
      }
    }
    error("No candidate window matched the 2048-sample baseline reliably: ${candidateReliabilities.joinToString()}")
  }

  private fun pitchReliability(
    baseline: List<PitchWindow>,
    candidate: List<PitchWindow>,
    windowSize: Int,
    hopSize: Int,
  ): Float {
    var baselinePitchedWindows = 0
    var reliableWindows = 0
    for (baselineWindow in baseline) {
      val baselinePitch = baselineWindow.pitch ?: continue
      baselinePitchedWindows++
      val baselineCenterSample = baselineWindow.startSample + BASELINE_FRAME_SIZE / 2
      val candidateStartSample = baselineCenterSample - windowSize / 2
      val candidateIndex = (candidateStartSample.toFloat() / hopSize).roundToInt()
      val candidatePitch = candidate.getOrNull(candidateIndex)?.pitch
      if (candidatePitch != null && centsDifference(baselinePitch, candidatePitch) <= MAX_PITCH_ERROR_CENTS) {
        reliableWindows++
      }
    }
    return if (baselinePitchedWindows == 0) {
      0f
    } else {
      reliableWindows * 100f / baselinePitchedWindows
    }
  }

  private fun compareWindows(
    source: List<PitchWindow>,
    rendered: List<PitchWindow>,
    hopSize: Int,
    sampleRate: Int,
  ): WindowComparison {
    val pairedVolumeRatios =
      source.indices.mapNotNull { index ->
        val sourceWindow = source[index]
        val renderedWindow = rendered.getOrNull(index) ?: return@mapNotNull null
        if (sourceWindow.pitch == null || renderedWindow.pitch == null || renderedWindow.rms <= 0f) {
          null
        } else {
          sourceWindow.rms / renderedWindow.rms
        }
      }
    val volumeScale = median(pairedVolumeRatios)
    var sourcePitchWindows = 0
    var generatedPitchWindows = 0
    var pairedPitchWindows = 0
    var matchedPitchWindows = 0
    var comparedVolumeWindows = 0
    var matchedVolumeWindows = 0
    var longestPitchGapWindows = 0
    var currentPitchGapWindows = 0
    var currentPitchGapStartSample = 0
    var longestPitchGapStartSample = 0
    var longestPitchGapSourcePitch = 0f
    var worstPitchErrorCents = 0f
    var worstVolumeErrorDb = 0f
    val windowCount = maxOf(source.size, rendered.size)

    for (index in 0 until windowCount) {
      val sourceWindow = source.getOrNull(index)
      val renderedWindow = rendered.getOrNull(index)
      val sourcePitch = sourceWindow?.pitch
      val renderedPitch = renderedWindow?.pitch
      val sourceIsPitched = sourcePitch != null
      val renderedIsPitched = renderedPitch != null
      if (sourceIsPitched) sourcePitchWindows++
      if (renderedIsPitched) generatedPitchWindows++

      if (sourceIsPitched && renderedIsPitched) {
        pairedPitchWindows++
        val pitchError = centsDifference(sourcePitch, renderedPitch)
        worstPitchErrorCents = maxOf(worstPitchErrorCents, pitchError)
        if (pitchError <= MAX_PITCH_ERROR_CENTS) matchedPitchWindows++
      }

      if (sourceIsPitched && !renderedIsPitched) {
        if (currentPitchGapWindows == 0) {
          currentPitchGapStartSample = sourceWindow.startSample
        }
        currentPitchGapWindows++
        if (currentPitchGapWindows > longestPitchGapWindows) {
          longestPitchGapWindows = currentPitchGapWindows
          longestPitchGapStartSample = currentPitchGapStartSample
          longestPitchGapSourcePitch = sourcePitch
        }
      } else {
        currentPitchGapWindows = 0
      }

      if (sourceIsPitched || renderedIsPitched) {
        comparedVolumeWindows++
        if (sourceIsPitched && renderedIsPitched && volumeScale > 0f) {
          val sourceVolume = sourceWindow.rms
          val renderedVolume = renderedWindow.rms * volumeScale
          val volumeErrorDb = abs(20f * log10(sourceVolume / renderedVolume))
          worstVolumeErrorDb = maxOf(worstVolumeErrorDb, volumeErrorDb)
          if (volumeErrorDb <= MAX_VOLUME_ERROR_DB) matchedVolumeWindows++
        }
      }
    }

    return WindowComparison(
      sourcePitchWindows = sourcePitchWindows,
      pairedPitchWindows = pairedPitchWindows,
      generatedPitchWindows = generatedPitchWindows,
      matchedPitchWindows = matchedPitchWindows,
      comparedVolumeWindows = comparedVolumeWindows,
      matchedVolumeWindows = matchedVolumeWindows,
      longestPitchGapMs = longestPitchGapWindows * hopSize * 1000 / sampleRate,
      longestPitchGapStartSample = longestPitchGapStartSample,
      longestPitchGapSourcePitch = longestPitchGapSourcePitch,
      worstPitchErrorCents = worstPitchErrorCents,
      worstVolumeErrorDb = worstVolumeErrorDb,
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

  private fun pitchWindows(
    samples: FloatArray,
    sampleRate: Int,
    frameSize: Int,
    hopSize: Int,
  ): List<PitchWindow> {
    if (samples.size < frameSize) return emptyList()
    val detector = YinPitchDetector()
    val windows = mutableListOf<PitchWindow>()
    val lastStart = samples.size - frameSize
    for (startSample in 0..lastStart step hopSize) {
      val frame = samples.copyOfRange(startSample, startSample + frameSize)
      val result = detector.detectPitch(frame, sampleRate)
      val pitch = if (result.confidence >= 0.35f) result.pitch else null
      windows.add(PitchWindow(startSample, pitch, rootMeanSquare(frame)))
    }
    return windows
  }

  private fun rootMeanSquare(samples: FloatArray): Float {
    var sumSquares = 0.0
    for (sample in samples) {
      sumSquares += sample * sample
    }
    return sqrt(sumSquares / samples.size).toFloat()
  }

  private fun median(values: List<Float>): Float {
    if (values.isEmpty()) return 0f
    val sorted = values.sorted()
    return sorted[sorted.size / 2]
  }

  private fun centsDifference(
    first: Float,
    second: Float,
  ): Float = abs(1200f * kotlin.math.log2(first / second))

  private data class Recording(
    val samples: FloatArray,
    val sampleRate: Int,
  )

  private data class PitchWindow(
    val startSample: Int,
    val pitch: Float?,
    val rms: Float,
  )

  private data class WindowSelection(
    val windowSize: Int,
    val hopSize: Int,
    val sourceWindows: List<PitchWindow>,
    val renderedWindows: List<PitchWindow>,
    val reliabilityPercent: Float,
    val testedCandidates: List<String>,
  )

  private data class WindowComparison(
    val sourcePitchWindows: Int,
    val pairedPitchWindows: Int,
    val generatedPitchWindows: Int,
    val matchedPitchWindows: Int,
    val comparedVolumeWindows: Int,
    val matchedVolumeWindows: Int,
    val longestPitchGapMs: Int,
    val longestPitchGapStartSample: Int,
    val longestPitchGapSourcePitch: Float,
    val worstPitchErrorCents: Float,
    val worstVolumeErrorDb: Float,
  ) {
    val pitchCoveragePercent: Float
      get() = if (sourcePitchWindows == 0) 0f else pairedPitchWindows * 100f / sourcePitchWindows

    val pitchMatchPercent: Float
      get() = if (pairedPitchWindows == 0) 0f else matchedPitchWindows * 100f / pairedPitchWindows

    val volumeMatchPercent: Float
      get() = if (comparedVolumeWindows == 0) 0f else matchedVolumeWindows * 100f / comparedVolumeWindows
  }
}
