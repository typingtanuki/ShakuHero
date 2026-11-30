package com.shaku.hero.audio

import com.shaku.hero.data.MeriLevel
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiPitchDatabase
import com.shaku.hero.data.ShakuhachiPitchWithRegister
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.roundToLong

private const val NON_MERI_PREFERENCE_CENTS = 5.0
private const val MAX_UNARTICULATED_SAME_PITCH_EXCURSION_MS = 140.0
private const val MAX_QUIET_ISOLATED_PITCH_DURATION_MS = 350.0
private const val QUIET_ISOLATED_PITCH_MAX_NEIGHBOR_RMS_RATIO = 0.1f
private const val RMS_ENVELOPE_DECAY_FACTOR = 0.98f
private const val RELEASE_ENVELOPE_DROP_RATIO = 0.95f
private const val RELEASE_ENVELOPE_CONFIRMATION_FRAMES = 3

private fun isTranscribablePitch(note: ShakuhachiNoteWithRegister): Boolean =
  note.note != ShakuhachiNote.REST && note.note != ShakuhachiNote.PHRASE_END

internal fun removeQuietPitchedIslandsBetweenRests(
  notes: List<ShakuhachiNoteWithRegister>,
  meanRmsByEvent: FloatArray,
  msPer16th: Double,
): List<ShakuhachiNoteWithRegister> {
  if (notes.size < 3) return notes

  val previousPitchRms = FloatArray(notes.size)
  var nearestPreviousPitchRms = 0f
  for (index in notes.indices) {
    previousPitchRms[index] = nearestPreviousPitchRms
    if (isTranscribablePitch(notes[index]) && meanRmsByEvent[index] > 0f) {
      nearestPreviousPitchRms = meanRmsByEvent[index]
    }
  }
  val nextPitchRms = FloatArray(notes.size)
  var nearestNextPitchRms = 0f
  for (index in notes.lastIndex downTo 0) {
    nextPitchRms[index] = nearestNextPitchRms
    if (isTranscribablePitch(notes[index]) && meanRmsByEvent[index] > 0f) {
      nearestNextPitchRms = meanRmsByEvent[index]
    }
  }

  var filtered: ArrayList<ShakuhachiNoteWithRegister>? = null
  for (index in notes.indices) {
    val note = notes[index]
    val previous = notes.getOrNull(index - 1)
    val next = notes.getOrNull(index + 1)
    val durationMs = note.measuredDurationMs?.toDouble() ?: note.noteDuration * msPer16th
    // A short, quiet resonance bracketed by rests can be an inhale rather than a played note.
    val neighboringRms = minOf(previousPitchRms[index], nextPitchRms[index])
    val isQuietPitchedIsland =
      isTranscribablePitch(note) &&
        previous?.note == ShakuhachiNote.REST &&
        next?.note == ShakuhachiNote.REST &&
        durationMs <= MAX_QUIET_ISOLATED_PITCH_DURATION_MS &&
        neighboringRms > 0f &&
        meanRmsByEvent[index] <= neighboringRms * QUIET_ISOLATED_PITCH_MAX_NEIGHBOR_RMS_RATIO
    if (isQuietPitchedIsland && filtered == null) {
      filtered = ArrayList(notes.size)
      for (previousIndex in 0 until index) filtered.add(notes[previousIndex])
    }
    val output =
      if (isQuietPitchedIsland) {
        ShakuhachiNoteWithRegister(
          note = ShakuhachiNote.REST,
          register = ShakuhachiRegister.OTSU,
          noteDuration = note.noteDuration,
          measuredDurationMs = note.measuredDurationMs,
        )
      } else {
        note
      }
    filtered?.let { result ->
      val previousOutput = result.lastOrNull()
      if (previousOutput?.note == ShakuhachiNote.REST && output.note == ShakuhachiNote.REST) {
        result[result.lastIndex] =
          previousOutput.copy(
            noteDuration = previousOutput.noteDuration + output.noteDuration,
            measuredDurationMs =
              if (previousOutput.measuredDurationMs != null && output.measuredDurationMs != null) {
                previousOutput.measuredDurationMs + output.measuredDurationMs
              } else {
                null
              },
          )
      } else {
        result.add(output)
      }
    }
  }
  return filtered ?: notes
}

// Deep meri can fall more than one semitone below the equal-tempered pitch-table target.
private const val MAX_DOWNWARD_MERI_DEVIATION_CENTS = 160.0
private const val REFERENCE_SAMPLE_RATE = 48_000
private const val MIN_FRAME_SIZE = 256

private fun scaleSamples(
  samples: Int,
  sampleRate: Int,
): Int = (samples * sampleRate.toDouble() / REFERENCE_SAMPLE_RATE).roundToInt()

class FluteTranscriptionEngine(
  private val pitchDetector: PitchDetector = YinPitchDetector(),
  private val frameSize: Int = 2048,
  private val hopSize: Int = 512,
  private val minConfidence: Float = 0.35f,
  private val maxCentsDeviation: Float = 80f,
  private val preserveBriefPitchExcursions: Boolean = true,
  private val filterPlayerArticulations: Boolean = false,
  private val enableVolumeDynamics: Boolean = true,
  private val includeTranscriptionConfidence: Boolean = false,
) {
  private val minimumStableFrames = 6

  data class TranscriptionConfig(
    val length: ShakuhachiLength,
    val bpm: Int,
    val multiPass: Boolean = false,
  ) {
    init {
      require(bpm in MIN_BPM..MAX_BPM) { "BPM must be between $MIN_BPM and $MAX_BPM" }
    }

    companion object {
      const val MIN_BPM = 40
      const val MAX_BPM = 120
    }
  }

  fun transcribe(
    samples: FloatArray,
    sampleRate: Int,
    config: TranscriptionConfig,
    onProgress: (Float) -> Unit = {},
  ): List<ShakuhachiNoteWithRegister> {
    if (samples.isEmpty() || sampleRate <= 0) return emptyList()
    val totalMs = (samples.size * 1000.0 / sampleRate.toDouble()).toLong()
    val session = createSession(config, sampleRate, totalMs)
    session.addSamples(samples)
    onProgress(1.0f)
    return session.finish()
  }

  fun createSession(
    config: TranscriptionConfig,
    sampleRate: Int,
    totalDurationMs: Long? = null,
    ensureActive: () -> Unit = {},
  ): TranscriptionSession = TranscriptionSession(config, sampleRate, totalDurationMs, ensureActive)

  inner class TranscriptionSession(
    private val config: TranscriptionConfig,
    private val sampleRate: Int,
    private val totalDurationMs: Long?,
    private val ensureActive: () -> Unit = {},
  ) {
    private val safeFrameSize = scaleSamples(frameSize, sampleRate).coerceAtLeast(MIN_FRAME_SIZE)
    private val safeHopSize = scaleSamples(hopSize, sampleRate).coerceAtLeast(1).coerceAtMost(safeFrameSize)
    private val refinementFrameSize = (safeFrameSize / 2).coerceAtLeast(MIN_FRAME_SIZE)
    private val pitchRange = ShakuhachiPitchDatabase.getPitchesWithRegister(config.length)
    private val minimumPitchFrequency = pitchRange.minOf { it.frequency }
    private val maximumPitchFrequency = pitchRange.maxOf { it.frequency }
    private val pitchToleranceRatio = 2.0.pow(maxCentsDeviation.toDouble() / 1200.0).toFloat()
    private val minimumDetectionFrequency = minimumPitchFrequency / pitchToleranceRatio
    private val maximumDetectionFrequency = maximumPitchFrequency * pitchToleranceRatio
    private val msPer16th = 60000.0 / config.bpm.toDouble() / 4.0
    private val observations = mutableListOf<Observation>()
    private var totalSamples: Long = 0L
    private var processedSamples: Long = 0L
    private var recentPeakRms = 0f
    private var quietHopCount = 0
    private var onsetPending = false
    private var releaseReferenceNote: BlockNote? = null
    private var releaseReferenceRms = 0f
    private var releaseStartSample = -1L
    private var releaseDropFrameCount = 0

    private var buffer = FloatArray(safeFrameSize * 2)
    private val frame = FloatArray(safeFrameSize)
    private var head = 0
    private var count = 0
    private var detectedPitchConfidenceTotal = 0.0
    private var detectedPitchFrameCount = 0

    private val refinementSession =
      if (config.multiPass) {
        FluteTranscriptionEngine(
          frameSize = (frameSize / 2).coerceAtLeast(MIN_FRAME_SIZE),
          hopSize = (hopSize / 2).coerceAtLeast(1),
          minConfidence = 0.55f,
          maxCentsDeviation = maxCentsDeviation,
          preserveBriefPitchExcursions = true,
          enableVolumeDynamics = enableVolumeDynamics,
        ).createSession(config.copy(multiPass = false), sampleRate, totalDurationMs, ensureActive)
      } else {
        null
      }
    val leadingSilenceMs: Long
      get() = leadingSilenceDurationMs
    private var leadingSilenceDurationMs: Long = 0L

    val meanDetectedPitchConfidence: Float
      get() =
        if (detectedPitchFrameCount == 0) {
          0f
        } else {
          (detectedPitchConfidenceTotal / detectedPitchFrameCount).toFloat()
        }

    init {
      pitchDetector.reset()
    }

    fun addSamples(
      samples: FloatArray,
      sampleCount: Int = samples.size,
    ) {
      require(sampleCount in 0..samples.size)
      if (sampleCount == 0) return
      ensureActive()
      refinementSession?.addSamples(samples, sampleCount)
      totalSamples += sampleCount
      ensureCapacity(count + sampleCount)
      appendSamples(samples, sampleCount)
      processFrames()
    }

    fun finish(): List<ShakuhachiNoteWithRegister> {
      ensureActive()
      processFrames(includePartialTail = true)
      val fineNotes = refinementSession?.finish().orEmpty()
      val fineLeadingSilenceMs = refinementSession?.leadingSilenceMs ?: 0L
      if (observations.isEmpty()) {
        leadingSilenceDurationMs = fineLeadingSilenceMs
        return finalizeNotes(fineNotes)
      }
      val merged = mergeObservations(totalDurationMs?.toDouble() ?: totalSamples * 1000.0 / sampleRate)
      val filtered =
        if (preserveBriefPitchExcursions) {
          mergeUnarticulatedSamePitchExcursions(merged)
        } else {
          mergeBriefPitchExcursions(merged, msPer16th)
        }
      leadingSilenceDurationMs =
        merged
          .takeWhile { note -> note.note == ShakuhachiNote.REST }
          .sumOf { note -> note.measuredDurationMs ?: note.noteDuration * 60_000L / (config.bpm * 4L) }
      val trimmed = trimRests(filtered)
      val volumeAdjusted = if (enableVolumeDynamics) applyAudioVolumeDynamics(filtered, trimmed) else trimmed
      val notes =
        if (fineNotes.isEmpty()) {
          volumeAdjusted
        } else {
          restoreBriefExcursions(
            coarseNotes = volumeAdjusted,
            fineNotes = fineNotes,
            coarseLeadingSilenceMs = leadingSilenceDurationMs,
            fineLeadingSilenceMs = fineLeadingSilenceMs,
          )
        }
      val finalizedNotes = finalizeNotes(notes)
      ensureActive()
      return if (includeTranscriptionConfidence) removeQuietPitchedIslandsBetweenRests(finalizedNotes) else finalizedNotes
    }

    private fun mergeUnarticulatedSamePitchExcursions(notes: List<ShakuhachiNoteWithRegister>): List<ShakuhachiNoteWithRegister> {
      val filtered = ArrayList<ShakuhachiNoteWithRegister>(notes.size)
      var index = 0
      var cursorMs = 0.0
      var firstObservationAtOrAfterCursor = 0
      while (index < notes.size) {
        val transient = notes[index]
        val durationMs = transient.measuredDurationMs?.toDouble() ?: transient.noteDuration * msPer16th
        val endMs = cursorMs + durationMs
        while (
          firstObservationAtOrAfterCursor < observations.size &&
          observations[firstObservationAtOrAfterCursor].timeMs < cursorMs
        ) {
          firstObservationAtOrAfterCursor++
        }
        var hasOnset = false
        var excursionConfidenceTotal = 0.0
        var excursionObservationCount = 0
        var observationIndex = firstObservationAtOrAfterCursor
        while (observationIndex < observations.size && observations[observationIndex].timeMs < endMs) {
          val observation = observations[observationIndex]
          val onsetTimeMs = observation.onsetTimeMs
          if (onsetTimeMs != null && onsetTimeMs in cursorMs..endMs) {
            hasOnset = true
          }
          excursionConfidenceTotal += observation.confidence.coerceIn(0f, 1f)
          excursionObservationCount++
          observationIndex++
        }
        val hasStrongPitchEvidence =
          excursionObservationCount > 0 && excursionConfidenceTotal / excursionObservationCount >= 0.55
        val previous = filtered.lastOrNull()
        val next = notes.getOrNull(index + 1)
        if (
          previous != null &&
          next != null &&
          durationMs <= MAX_UNARTICULATED_SAME_PITCH_EXCURSION_MS &&
          !hasOnset &&
          !hasStrongPitchEvidence &&
          isTranscribablePitch(previous) &&
          isTranscribablePitch(transient) &&
          previous.note == next.note &&
          previous.register == next.register
        ) {
          val nextDurationMs = next.measuredDurationMs?.toDouble() ?: next.noteDuration * msPer16th
          val measuredDurationMs =
            if (previous.measuredDurationMs != null && transient.measuredDurationMs != null && next.measuredDurationMs != null) {
              previous.measuredDurationMs + transient.measuredDurationMs + next.measuredDurationMs
            } else {
              null
            }
          filtered[filtered.lastIndex] =
            previous.copy(
              noteDuration = previous.noteDuration + transient.noteDuration + next.noteDuration,
              measuredDurationMs = measuredDurationMs,
            )
          cursorMs += durationMs + nextDurationMs
          index += 2
        } else {
          filtered.add(transient)
          cursorMs = endMs
          index++
        }
      }
      return filtered
    }

    private fun removeQuietPitchedIslandsBetweenRests(notes: List<ShakuhachiNoteWithRegister>): List<ShakuhachiNoteWithRegister> {
      if (notes.size < 3) return notes

      val meanRmsByEvent = FloatArray(notes.size)
      var observationIndex = 0
      var cursorMs = leadingSilenceDurationMs.toDouble()
      for (index in notes.indices) {
        val note = notes[index]
        val endMs = cursorMs + (note.measuredDurationMs?.toDouble() ?: note.noteDuration * msPer16th)
        while (observationIndex < observations.size && observations[observationIndex].timeMs < cursorMs) {
          observationIndex++
        }
        var rmsTotal = 0.0
        var eventObservationCount = 0
        while (observationIndex < observations.size && observations[observationIndex].timeMs < endMs) {
          rmsTotal += observations[observationIndex].rms
          eventObservationCount++
          observationIndex++
        }
        if (eventObservationCount > 0) {
          meanRmsByEvent[index] = (rmsTotal / eventObservationCount).toFloat()
        }
        cursorMs = endMs
      }
      return removeQuietPitchedIslandsBetweenRests(notes, meanRmsByEvent, msPer16th)
    }

    private fun finalizeNotes(notes: List<ShakuhachiNoteWithRegister>): List<ShakuhachiNoteWithRegister> {
      val atariFiltered = if (filterPlayerArticulations) mergeBriefPitchExcursions(notes, msPer16th) else notes
      val transitionFiltered =
        if (filterPlayerArticulations) {
          removeShortTransitionOrnaments(atariFiltered, msPer16th * 4.0)
        } else {
          atariFiltered
        }
      val ornamentFiltered =
        if (config.multiPass && !preserveBriefPitchExcursions) {
          removeSubSixteenthOrnaments(
            transitionFiltered,
            msPer16th * 4.0,
            refinementFrameSize * 1000.0 / sampleRate,
          )
        } else {
          transitionFiltered
        }
      if (!filterPlayerArticulations) return ornamentFiltered
      val pitchArtifactFiltered = filterShortPitchArtifacts(ornamentFiltered, msPer16th)
      return mergeShortPauses(
        pitchArtifactFiltered,
        msPer16th * 4.0,
        timingUncertaintyMs = (safeFrameSize + safeHopSize) * 1000.0 / sampleRate,
      )
    }

    private fun restoreBriefExcursions(
      coarseNotes: List<ShakuhachiNoteWithRegister>,
      fineNotes: List<ShakuhachiNoteWithRegister>,
      coarseLeadingSilenceMs: Long,
      fineLeadingSilenceMs: Long,
    ): List<ShakuhachiNoteWithRegister> {
      if (coarseNotes.isEmpty() || fineNotes.size < 3) return coarseNotes

      data class TimedNote(
        val note: ShakuhachiNoteWithRegister,
        val startMs: Double,
        val endMs: Double,
      )

      data class Excursion(
        val event: TimedNote,
        val surroundingNote: ShakuhachiNoteWithRegister,
      )

      fun timed(
        notes: List<ShakuhachiNoteWithRegister>,
        leadingSilenceMs: Long,
      ): List<TimedNote> {
        var startMs = leadingSilenceMs.toDouble()
        return notes.map { note ->
          val durationMs = note.measuredDurationMs?.toDouble() ?: note.noteDuration * msPer16th
          TimedNote(note, startMs, startMs + durationMs).also { startMs += durationMs }
        }
      }

      val fineEvents = timed(fineNotes, fineLeadingSilenceMs)
      val candidates =
        (1 until fineEvents.lastIndex).mapNotNull { index ->
          val previous = fineEvents[index - 1]
          val current = fineEvents[index]
          val next = fineEvents[index + 1]
          val durationMs = current.endMs - current.startMs
          if (
            durationMs < 100.0 ||
            durationMs > 200.0 ||
            previous.endMs - previous.startMs <= 200.0 ||
            next.endMs - next.startMs <= 200.0 ||
            previous.note.note != next.note.note ||
            previous.note.register != next.note.register ||
            (current.note.note == previous.note.note && current.note.register == previous.note.register) ||
            current.note.note == ShakuhachiNote.REST ||
            current.note.note == ShakuhachiNote.PHRASE_END
          ) {
            null
          } else {
            Excursion(current, previous.note)
          }
        }
      if (candidates.isEmpty()) return coarseNotes

      val result = ArrayList<ShakuhachiNoteWithRegister>(coarseNotes.size + candidates.size * 2)
      var coarseStartMs = coarseLeadingSilenceMs.toDouble()
      coarseNotes.forEach { coarseNote ->
        val coarseDurationMs = coarseNote.measuredDurationMs?.toDouble() ?: coarseNote.noteDuration * msPer16th
        val coarseEndMs = coarseStartMs + coarseDurationMs
        val matchingCandidates =
          candidates
            .filter { candidate ->
              val midpointMs = (candidate.event.startMs + candidate.event.endMs) / 2.0
              midpointMs >= coarseStartMs &&
                midpointMs < coarseEndMs &&
                candidate.surroundingNote.note == coarseNote.note &&
                candidate.surroundingNote.register == coarseNote.register &&
                candidate.event.startMs >= coarseStartMs + 50.0 &&
                candidate.event.endMs <= coarseEndMs - 50.0
            }.sortedBy { candidate -> candidate.event.startMs }

        var cursorMs = coarseStartMs
        var split = false
        matchingCandidates.forEach { candidate ->
          if (candidate.event.startMs >= cursorMs) {
            if (candidate.event.startMs > cursorMs) {
              result.add(
                withDuration(
                  coarseNote,
                  candidate.event.startMs - cursorMs,
                  ((cursorMs - coarseStartMs) / coarseDurationMs.coerceAtLeast(1.0)).coerceIn(0.0, 1.0),
                  ((candidate.event.startMs - coarseStartMs) / coarseDurationMs.coerceAtLeast(1.0)).coerceIn(0.0, 1.0),
                ),
              )
            }
            result.add(withDuration(candidate.event.note, candidate.event.endMs - candidate.event.startMs))
            cursorMs = candidate.event.endMs
            split = true
          }
        }
        if (!split) {
          result.add(coarseNote)
        } else if (coarseEndMs > cursorMs) {
          result.add(
            withDuration(
              coarseNote,
              coarseEndMs - cursorMs,
              ((cursorMs - coarseStartMs) / coarseDurationMs.coerceAtLeast(1.0)).coerceIn(0.0, 1.0),
              1.0,
            ),
          )
        }
        coarseStartMs = coarseEndMs
      }
      return result
    }

    private fun withDuration(
      note: ShakuhachiNoteWithRegister,
      durationMs: Double,
      startProgress: Double = 0.0,
      endProgress: Double = 1.0,
    ): ShakuhachiNoteWithRegister =
      note
        .volumeSegment(startProgress, endProgress)
        .copy(
          noteDuration = (durationMs / msPer16th).roundToInt().coerceAtLeast(1),
          measuredDurationMs = durationMs.roundToLong().coerceAtLeast(1L),
        )

    private fun applyAudioVolumeDynamics(
      sourceNotes: List<ShakuhachiNoteWithRegister>,
      notes: List<ShakuhachiNoteWithRegister>,
    ): List<ShakuhachiNoteWithRegister> {
      if (notes.isEmpty()) return notes
      val firstNoteIndex = sourceNotes.indexOfFirst { it.note != ShakuhachiNote.REST }
      if (firstNoteIndex < 0) return notes

      var cursorMs =
        sourceNotes
          .take(firstNoteIndex)
          .sumOf { note -> note.measuredDurationMs?.toDouble() ?: note.noteDuration * msPer16th }
      val estimates = ArrayList<VolumeEstimate?>(notes.size)
      for (note in notes) {
        val durationMs = note.measuredDurationMs?.toDouble() ?: note.noteDuration * msPer16th
        estimates.add(
          if (note.note == ShakuhachiNote.REST || note.note == ShakuhachiNote.PHRASE_END) {
            null
          } else {
            estimateVolume(note, cursorMs, durationMs)
          },
        )
        cursorMs += durationMs
      }

      val loudestStart = estimates.filterNotNull().maxOfOrNull { it.startRms } ?: return notes
      if (loudestStart <= 0f) return notes
      return notes.mapIndexed { index, note ->
        val estimate = estimates[index] ?: return@mapIndexed note
        val startVolume = (estimate.startRms / loudestStart).coerceIn(0f, 1f)
        val absoluteVolumeChange = estimate.endRms - estimate.startRms
        // Fades scale with this note's starting volume; crescendo steps use 25% of peak volume.
        val volumeChange =
          when {
            absoluteVolumeChange < 0f && estimate.startRms > 0f -> absoluteVolumeChange / estimate.startRms
            else -> absoluteVolumeChange / loudestStart
          }
        val changeCount =
          if (note.noteDuration >= 4 && estimate.linearTrend && abs(volumeChange) >= 0.125f) {
            (abs(volumeChange) / 0.25f).roundToInt().coerceIn(1, 4)
          } else {
            0
          }
        note.copy(
          volume = startVolume,
          volumeFadeCount = if (changeCount > 0 && volumeChange < 0f) changeCount else 0,
          volumeCrescendoCount = if (changeCount > 0 && volumeChange > 0f) changeCount else 0,
        )
      }
    }

    private fun estimateVolume(
      note: ShakuhachiNoteWithRegister,
      startMs: Double,
      durationMs: Double,
    ): VolumeEstimate {
      var total = 0f
      var totalCount = 0
      var earlyTotal = 0f
      var earlyCount = 0
      var lateTotal = 0f
      var lateCount = 0
      val earlyStartMs = startMs + durationMs * 0.2
      val earlyEndMs = startMs + durationMs * 0.4
      val lateStartMs = startMs + durationMs * 0.6
      val lateEndMs = startMs + durationMs * 0.8
      for (observation in observations) {
        if (
          observation.timeMs < startMs ||
          observation.timeMs >= startMs + durationMs ||
          observation.note.note != note.note ||
          observation.note.register != note.register
        ) {
          continue
        }
        total += observation.rms
        totalCount++
        if (observation.timeMs in earlyStartMs..<earlyEndMs) {
          earlyTotal += observation.rms
          earlyCount++
        } else if (observation.timeMs in lateStartMs..<lateEndMs) {
          lateTotal += observation.rms
          lateCount++
        }
      }
      if (totalCount == 0) return VolumeEstimate(0f, 0f, false)

      val mean = total / totalCount
      if (durationMs < 300.0 || earlyCount == 0 || lateCount == 0) return VolumeEstimate(mean, mean, false)
      val early = earlyTotal / earlyCount
      val late = lateTotal / lateCount
      val earlyCenterMs = startMs + durationMs * 0.3
      val lateCenterMs = startMs + durationMs * 0.7
      val tolerance = maxOf(maxOf(early, late) * 0.15f, 0.015f)
      var linearTrend = true
      for (observation in observations) {
        if (
          observation.timeMs !in earlyStartMs..<lateEndMs ||
          observation.note.note != note.note ||
          observation.note.register != note.register
        ) {
          continue
        }
        val progress = ((observation.timeMs - earlyCenterMs) / (lateCenterMs - earlyCenterMs)).toFloat()
        val expected = early + (late - early) * progress
        if (abs(observation.rms - expected) > tolerance) {
          linearTrend = false
          break
        }
      }
      if (!linearTrend) return VolumeEstimate(mean, mean, false)
      val earlyToLateChange = late - early
      val estimatedStart = (early - earlyToLateChange * 0.75f).coerceAtLeast(0f)
      val estimatedEnd = (late + earlyToLateChange * 0.75f).coerceAtLeast(0f)
      return VolumeEstimate(estimatedStart, estimatedEnd, linearTrend)
    }

    private fun processFrames(includePartialTail: Boolean = false) {
      while (count >= safeFrameSize || (includePartialTail && count > 0 && processedSamples < totalSamples)) {
        ensureActive()
        val availableSamples = min(count, safeFrameSize)
        for (i in 0 until availableSamples) {
          frame[i] = buffer[(head + i) % buffer.size]
        }
        for (i in availableSamples until safeFrameSize) {
          frame[i] = 0f
        }

        val shortRms = calculateRms(frame, min(safeHopSize, availableSamples))
        val frameRms = calculateRms(frame, availableSamples)
        val quietThreshold = maxOf(0.005f, recentPeakRms * 0.2f)
        if (shortRms < quietThreshold) {
          quietHopCount++
        } else {
          if (quietHopCount >= 2) onsetPending = true
          quietHopCount = 0
        }
        recentPeakRms = maxOf(shortRms, recentPeakRms * RMS_ENVELOPE_DECAY_FACTOR)

        val result =
          pitchDetector.detectPitch(
            frame,
            sampleRate,
            minimumDetectionFrequency,
            maximumDetectionFrequency,
          )
        val timeMs =
          result.analysisTimeMs?.toDouble()
            ?: ((processedSamples + (safeFrameSize / 2)) * 1000.0) / sampleRate.toDouble()
        val confidentBlockNote = classifyPitch(result.pitch, result.confidence, pitchRange)
        val blockNote =
          if (confidentBlockNote.note == ShakuhachiNote.REST && result.confidence < minConfidence) {
            val continuationCandidate = classifyPitch(result.pitch, minConfidence, pitchRange)
            if (continuationCandidate == observations.lastOrNull()?.note) continuationCandidate else confidentBlockNote
          } else {
            confidentBlockNote
          }
        val previousNote = observations.lastOrNull()?.note
        val releaseBoundarySample = updateReleaseBoundarySample(blockNote, previousNote, shortRms)
        val observationTimeMs =
          if (releaseBoundarySample >= 0L) {
            releaseBoundarySample * 1000.0 / sampleRate.toDouble()
          } else {
            timeMs
          }
        if (blockNote.note != ShakuhachiNote.REST) {
          detectedPitchConfidenceTotal += result.confidence.coerceIn(0f, 1f).toDouble()
          detectedPitchFrameCount++
        }
        val onsetTimeMs =
          if (onsetPending && blockNote.note != ShakuhachiNote.REST) {
            onsetPending = false
            val observedOnsetMs = observedPitchOnsetAfterRecentRest(blockNote)
            if (result.continuesModulatedSustain && blockNote == observations.lastOrNull()?.note) {
              null
            } else {
              observedOnsetMs ?: processedSamples * 1000.0 / sampleRate.toDouble()
            }
          } else {
            null
          }
        observations.add(
          Observation(
            observationTimeMs,
            blockNote,
            onsetTimeMs,
            frameRms,
            result.confidence,
            result.pitch,
            result.continuesModulatedSustain,
          ),
        )
        head = (head + safeHopSize) % buffer.size
        val consumedSamples = min(safeHopSize, count)
        count -= consumedSamples
        processedSamples += safeHopSize.toLong()
      }
    }

    // A delayed RMS rise must use the first voiced observation after rest, not create a second attack.
    private fun observedPitchOnsetAfterRecentRest(note: BlockNote): Double? {
      var observedOnsetMs: Double? = null
      val lookbackCount = (safeFrameSize / safeHopSize + 2).coerceAtMost(32)
      val firstIndex = (observations.size - lookbackCount).coerceAtLeast(0)
      for (index in observations.lastIndex downTo firstIndex) {
        val observation = observations[index]
        if (observation.note.note == ShakuhachiNote.REST) return observedOnsetMs
        if (observation.note == note) observedOnsetMs = observation.timeMs
      }
      return null
    }

    // Backdate confirmed envelope releases to note-off, not the end of their audible tails.
    private fun updateReleaseBoundarySample(
      note: BlockNote,
      previousNote: BlockNote?,
      shortRms: Float,
    ): Long {
      val boundarySample =
        if (
          note.note == ShakuhachiNote.REST &&
          previousNote != null &&
          previousNote.note != ShakuhachiNote.REST &&
          releaseReferenceNote == previousNote &&
          releaseStartSample >= 0L &&
          releaseDropFrameCount >= RELEASE_ENVELOPE_CONFIRMATION_FRAMES
        ) {
          releaseStartSample
        } else {
          -1L
        }

      if (note == previousNote && note.note != ShakuhachiNote.REST) {
        if (releaseReferenceNote != note) {
          releaseReferenceNote = note
          releaseReferenceRms = shortRms
        }
        if (releaseReferenceRms > 0f && shortRms < releaseReferenceRms * RELEASE_ENVELOPE_DROP_RATIO) {
          if (releaseStartSample < 0L) releaseStartSample = processedSamples
          releaseDropFrameCount++
        } else {
          releaseStartSample = -1L
          releaseDropFrameCount = 0
        }
        releaseReferenceRms = maxOf(shortRms, releaseReferenceRms * RMS_ENVELOPE_DECAY_FACTOR)
      } else {
        releaseReferenceNote = if (note.note == ShakuhachiNote.REST) null else note
        releaseReferenceRms = if (note.note == ShakuhachiNote.REST) 0f else shortRms
        releaseStartSample = -1L
        releaseDropFrameCount = 0
      }
      return boundarySample
    }

    private fun meanObservedPitch(
      startIndex: Int,
      endIndex: Int,
    ): Float {
      var pitchTotal = 0.0
      var pitchCount = 0
      for (index in startIndex until endIndex) {
        val pitch = observations[index].pitch
        if (pitch != null && pitch > 0f) {
          pitchTotal += pitch
          pitchCount++
        }
      }
      return if (pitchCount == 0) Float.NaN else (pitchTotal / pitchCount).toFloat()
    }

    private fun mergeObservations(totalDurationMs: Double): List<ShakuhachiNoteWithRegister> {
      val merged = mutableListOf<ShakuhachiNoteWithRegister>()
      var current = observations.first().note
      var segmentStartMs = 0.0
      var segmentStartObservationIndex = 0
      var index = 1

      while (index < observations.size) {
        val candidate = observations[index].note
        if (candidate == current) {
          val onsetTimeMs = observations[index].onsetTimeMs
          if (onsetTimeMs != null && onsetTimeMs > segmentStartMs) {
            merged.add(toNote(current, onsetTimeMs - segmentStartMs, meanConfidence(segmentStartObservationIndex, index)))
            segmentStartMs = onsetTimeMs
            segmentStartObservationIndex = index
          }
          index++
          continue
        }

        var runEnd = index + 1
        while (runEnd < observations.size && observations[runEnd].note == candidate) runEnd++
        val runLength = runEnd - index
        var runHasOnset = false
        var modulatedFrameCount = 0
        for (runIndex in index until runEnd) {
          val observation = observations[runIndex]
          if (observation.onsetTimeMs != null) runHasOnset = true
          if (observation.continuesModulatedSustain) modulatedFrameCount++
        }
        val runDurationMs =
          observations[runEnd - 1].timeMs - observations[index].timeMs +
            safeHopSize * 1000.0 / sampleRate.toDouble()
        val runMeanPitch = meanObservedPitch(index, runEnd)
        if (
          modulatedFrameCount * 2 > runLength &&
          !runHasOnset &&
          current.note != ShakuhachiNote.REST &&
          candidate.note != ShakuhachiNote.REST
        ) {
          index = runEnd
          continue
        }
        val anchorPitch = meanObservedPitch(segmentStartObservationIndex, index)
        if (
          !runHasOnset &&
          runDurationMs <= 50.0 &&
          current.note != ShakuhachiNote.REST &&
          candidate.note != ShakuhachiNote.REST &&
          !anchorPitch.isNaN() &&
          runEnd < observations.size &&
          observations[runEnd].onsetTimeMs == null
        ) {
          var followingRunEnd = runEnd + 1
          val followingNote = observations[runEnd].note
          while (followingRunEnd < observations.size && observations[followingRunEnd].note == followingNote) followingRunEnd++
          val followingPitch = meanObservedPitch(runEnd, followingRunEnd)
          if (
            followingNote.note != ShakuhachiNote.REST &&
            !followingPitch.isNaN() &&
            abs(1200.0 * log2(followingPitch / anchorPitch)) <= 25.0
          ) {
            index = runEnd
            continue
          }
        }
        val previousPitch = anchorPitch
        if (
          current.note != ShakuhachiNote.REST &&
          candidate.note != ShakuhachiNote.REST &&
          !runHasOnset &&
          !runMeanPitch.isNaN() &&
          previousPitch > 0f &&
          abs(1200.0 * log2(runMeanPitch / previousPitch)) <= 25.0
        ) {
          current = candidate
          index = runEnd
          continue
        }
        if (
          current.note != ShakuhachiNote.REST &&
          candidate.note != ShakuhachiNote.REST &&
          runDurationMs <= MAX_UNARTICULATED_SAME_PITCH_EXCURSION_MS &&
          !runHasOnset &&
          runEnd < observations.size &&
          observations[runEnd].onsetTimeMs == null &&
          observations[runEnd].note == current &&
          observations[index - 1].note == current
        ) {
          val nextPitch = observations[runEnd].pitch ?: Float.NaN
          if (
            !runMeanPitch.isNaN() &&
            previousPitch > 0f &&
            nextPitch > 0f &&
            abs(1200.0 * log2(runMeanPitch / previousPitch)) <= 85.0 &&
            abs(1200.0 * log2(runMeanPitch / nextPitch)) <= 85.0
          ) {
            index = runEnd
            continue
          }
        }
        val hasStrongShortPitchEvidence =
          if (runLength >= minimumStableFrames) {
            false
          } else {
            var hasOnset = false
            var confidenceTotal = 0.0
            for (runIndex in index until runEnd) {
              val observation = observations[runIndex]
              if (observation.onsetTimeMs != null) hasOnset = true
              confidenceTotal += observation.confidence.coerceIn(0f, 1f)
            }
            val meanConfidence = confidenceTotal / runLength
            val articulatedPitch =
              runLength >= 2 && hasOnset && meanConfidence >= 0.55
            val supportedPassingPitch =
              runLength >= 3 &&
                !hasOnset &&
                meanConfidence >= 0.55 &&
                current.note != ShakuhachiNote.REST &&
                current.note != ShakuhachiNote.PHRASE_END &&
                candidate.note != ShakuhachiNote.REST &&
                candidate.note != ShakuhachiNote.PHRASE_END &&
                runEnd < observations.size &&
                observations[runEnd].note == current
            articulatedPitch || supportedPassingPitch
          }
        if (runLength >= minimumStableFrames || hasStrongShortPitchEvidence) {
          val boundaryMs = observations[index].onsetTimeMs ?: observations[index].timeMs
          merged.add(toNote(current, boundaryMs - segmentStartMs, meanConfidence(segmentStartObservationIndex, index)))
          current = candidate
          segmentStartMs = boundaryMs
          segmentStartObservationIndex = index
          index++
        } else {
          index = runEnd
        }
      }

      merged.add(toNote(current, totalDurationMs - segmentStartMs, meanConfidence(segmentStartObservationIndex, observations.size)))
      return merged
    }

    private fun meanConfidence(
      startIndex: Int,
      endIndex: Int,
    ): Float {
      var confidenceTotal = 0.0
      for (index in startIndex until endIndex) confidenceTotal += observations[index].confidence.coerceIn(0f, 1f)
      return (confidenceTotal / (endIndex - startIndex).coerceAtLeast(1)).toFloat()
    }

    private fun toNote(
      note: BlockNote,
      durationMs: Double,
      confidence: Float,
    ): ShakuhachiNoteWithRegister =
      ShakuhachiNoteWithRegister(
        note = note.note,
        register = note.register ?: ShakuhachiRegister.OTSU,
        noteDuration = (durationMs / msPer16th).roundToInt().coerceAtLeast(1),
        measuredDurationMs = durationMs.roundToLong().coerceAtLeast(1L),
        transcriptionConfidence = confidence.takeIf { includeTranscriptionConfidence },
      )

    private fun calculateRms(
      samples: FloatArray,
      count: Int,
    ): Float {
      var sum = 0.0f
      for (index in 0 until count) {
        sum += samples[index] * samples[index]
      }
      return kotlin.math.sqrt(sum / count)
    }

    private fun ensureCapacity(required: Int) {
      if (required <= buffer.size) return
      var newSize = buffer.size
      while (newSize < required) {
        newSize *= 2
      }
      val newBuffer = FloatArray(newSize)
      for (i in 0 until count) {
        newBuffer[i] = buffer[(head + i) % buffer.size]
      }
      buffer = newBuffer
      head = 0
    }

    private fun appendSamples(
      samples: FloatArray,
      sampleCount: Int,
    ) {
      var tail = (head + count) % buffer.size
      var src = 0
      var remaining = sampleCount
      while (remaining > 0) {
        val chunk = min(remaining, buffer.size - tail)
        samples.copyInto(buffer, tail, src, src + chunk)
        tail = (tail + chunk) % buffer.size
        src += chunk
        remaining -= chunk
      }
      count += sampleCount
    }
  }

  private fun classifyPitch(
    pitch: Float?,
    confidence: Float,
    pitches: List<ShakuhachiPitchWithRegister>,
  ): BlockNote {
    if (pitch == null || confidence < minConfidence) {
      return BlockNote(ShakuhachiNote.REST, null)
    }

    var closestPitch: ShakuhachiPitchWithRegister? = null
    var closestDifference = Float.MAX_VALUE
    var closestNonMeriPitch: ShakuhachiPitchWithRegister? = null
    var closestNonMeriDifference = Float.MAX_VALUE
    for (candidate in pitches) {
      val difference = abs(pitch - candidate.frequency)
      val isPreferredTie = isPreferredPitchTie(closestDifference, difference, closestPitch, candidate)
      if (difference < closestDifference || isPreferredTie) {
        closestPitch = candidate
        closestDifference = difference
      }
      if (candidate.note.meriLevel == MeriLevel.NONE) {
        val isPreferredNonMeriTie =
          isPreferredPitchTie(closestNonMeriDifference, difference, closestNonMeriPitch, candidate)
        if (difference < closestNonMeriDifference || isPreferredNonMeriTie) {
          closestNonMeriPitch = candidate
          closestNonMeriDifference = difference
        }
      }
    }

    val nearestPitch = closestPitch ?: return BlockNote(ShakuhachiNote.REST, null)
    val nearestPitchCents = 1200.0 * log2(pitch / nearestPitch.frequency)
    val nonMeriPitch = closestNonMeriPitch
    val nonMeriPitchCents =
      if (nonMeriPitch == null) {
        Double.MAX_VALUE
      } else {
        1200.0 * log2(pitch / nonMeriPitch.frequency)
      }
    val selectedPitch =
      if (nonMeriPitch != null &&
        abs(nonMeriPitchCents) <= maxCentsDeviation &&
        abs(nonMeriPitchCents) <= abs(nearestPitchCents) + NON_MERI_PREFERENCE_CENTS
      ) {
        nonMeriPitch
      } else {
        nearestPitch
      }
    val cents = if (selectedPitch === nonMeriPitch) nonMeriPitchCents else nearestPitchCents
    val maximumDeviation =
      if (selectedPitch.note.meriLevel != MeriLevel.NONE && cents < 0.0) {
        maxOf(maxCentsDeviation.toDouble(), MAX_DOWNWARD_MERI_DEVIATION_CENTS)
      } else {
        maxCentsDeviation.toDouble()
      }
    return if (abs(cents) > maximumDeviation) {
      BlockNote(ShakuhachiNote.REST, null)
    } else {
      BlockNote(selectedPitch.note, selectedPitch.register)
    }
  }

  private fun shouldPreferPitch(
    current: ShakuhachiPitchWithRegister?,
    candidate: ShakuhachiPitchWithRegister,
  ): Boolean =
    current != null &&
      candidate.note.intervalFromRo < current.note.intervalFromRo &&
      candidate.register.registerShift > current.register.registerShift

  private fun isPreferredPitchTie(
    currentDifference: Float,
    difference: Float,
    current: ShakuhachiPitchWithRegister?,
    candidate: ShakuhachiPitchWithRegister,
  ): Boolean {
    if (abs(difference - currentDifference) > 1e-6f) return false
    return shouldPreferPitch(current, candidate)
  }

  private fun trimRests(notes: List<ShakuhachiNoteWithRegister>): List<ShakuhachiNoteWithRegister> {
    val firstNonRest = notes.indexOfFirst { it.note != ShakuhachiNote.REST }
    if (firstNonRest == -1) return emptyList()
    return notes.subList(firstNonRest, notes.size)
  }

  private fun log2(value: Float): Double = ln(value.toDouble()) / ln(2.0)

  private data class Observation(
    val timeMs: Double,
    val note: BlockNote,
    val onsetTimeMs: Double?,
    val rms: Float,
    val confidence: Float,
    val pitch: Float?,
    val continuesModulatedSustain: Boolean,
  )

  private data class VolumeEstimate(
    val startRms: Float,
    val endRms: Float,
    val linearTrend: Boolean,
  )

  private data class BlockNote(
    val note: ShakuhachiNote,
    val register: ShakuhachiRegister?,
  )
}
