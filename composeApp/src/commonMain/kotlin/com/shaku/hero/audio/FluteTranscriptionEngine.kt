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
  ): TranscriptionSession = TranscriptionSession(config, sampleRate, totalDurationMs)

  inner class TranscriptionSession(
    private val config: TranscriptionConfig,
    private val sampleRate: Int,
    private val totalDurationMs: Long?,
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
        ).createSession(config.copy(multiPass = false), sampleRate, totalDurationMs)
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

    fun addSamples(samples: FloatArray) {
      if (samples.isEmpty()) return
      refinementSession?.addSamples(samples)
      totalSamples += samples.size
      ensureCapacity(count + samples.size)
      appendSamples(samples)
      processFrames()
    }

    fun finish(): List<ShakuhachiNoteWithRegister> {
      processFrames(includePartialTail = true)
      val fineNotes = refinementSession?.finish().orEmpty()
      if (observations.isEmpty()) return finalizeNotes(fineNotes)
      val merged = mergeObservations(totalDurationMs?.toDouble() ?: totalSamples * 1000.0 / sampleRate)
      val filtered = if (preserveBriefPitchExcursions) merged else mergeBriefPitchExcursions(merged, msPer16th)
      leadingSilenceDurationMs =
        merged
          .takeWhile { note -> note.note == ShakuhachiNote.REST }
          .sumOf { note -> note.measuredDurationMs ?: note.noteDuration * 60_000L / (config.bpm * 4L) }
      val trimmed = trimRests(filtered)
      val volumeAdjusted = if (enableVolumeDynamics) applyAudioVolumeDynamics(filtered, trimmed) else trimmed
      val notes = if (fineNotes.isEmpty()) volumeAdjusted else restoreBriefExcursions(volumeAdjusted, fineNotes)
      return finalizeNotes(notes)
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

      fun timed(notes: List<ShakuhachiNoteWithRegister>): List<TimedNote> {
        var startMs = 0.0
        return notes.map { note ->
          val durationMs = note.measuredDurationMs?.toDouble() ?: note.noteDuration * msPer16th
          TimedNote(note, startMs, startMs + durationMs).also { startMs += durationMs }
        }
      }

      val fineEvents = timed(fineNotes)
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
      var coarseStartMs = 0.0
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
            result.add(withDuration(coarseNote, candidate.event.startMs - cursorMs))
            result.add(withDuration(candidate.event.note, candidate.event.endMs - candidate.event.startMs))
            cursorMs = candidate.event.endMs
            split = true
          }
        }
        if (!split) {
          result.add(coarseNote)
        } else if (coarseEndMs > cursorMs) {
          result.add(withDuration(coarseNote, coarseEndMs - cursorMs))
        }
        coarseStartMs = coarseEndMs
      }
      return result
    }

    private fun withDuration(
      note: ShakuhachiNoteWithRegister,
      durationMs: Double,
    ): ShakuhachiNoteWithRegister =
      note.copy(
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
        recentPeakRms = maxOf(shortRms, recentPeakRms * 0.98f)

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
        if (blockNote.note != ShakuhachiNote.REST) {
          detectedPitchConfidenceTotal += result.confidence.coerceIn(0f, 1f).toDouble()
          detectedPitchFrameCount++
        }
        val onsetTimeMs =
          if (onsetPending && blockNote.note != ShakuhachiNote.REST) {
            onsetPending = false
            if (result.continuesModulatedSustain && blockNote == observations.lastOrNull()?.note) {
              null
            } else {
              processedSamples * 1000.0 / sampleRate.toDouble()
            }
          } else {
            null
          }
        observations.add(Observation(timeMs, blockNote, onsetTimeMs, frameRms, result.confidence))

        head = (head + safeHopSize) % buffer.size
        val consumedSamples = min(safeHopSize, count)
        count -= consumedSamples
        processedSamples += safeHopSize.toLong()
      }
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
        if (runEnd - index >= minimumStableFrames) {
          val boundaryMs = observations[index].onsetTimeMs ?: observations[index].timeMs
          merged.add(toNote(current, boundaryMs - segmentStartMs, meanConfidence(segmentStartObservationIndex, index)))
          current = candidate
          segmentStartMs = boundaryMs
          segmentStartObservationIndex = index
        }
        index = runEnd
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

    private fun appendSamples(samples: FloatArray) {
      var tail = (head + count) % buffer.size
      var src = 0
      var remaining = samples.size
      while (remaining > 0) {
        val chunk = min(remaining, buffer.size - tail)
        samples.copyInto(buffer, tail, src, src + chunk)
        tail = (tail + chunk) % buffer.size
        src += chunk
        remaining -= chunk
      }
      count += samples.size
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
    return if (abs(cents) > maxCentsDeviation) {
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
    val lastNonRest = notes.indexOfLast { it.note != ShakuhachiNote.REST }
    return notes.subList(firstNonRest, lastNonRest + 1)
  }

  private fun log2(value: Float): Double = ln(value.toDouble()) / ln(2.0)

  private data class Observation(
    val timeMs: Double,
    val note: BlockNote,
    val onsetTimeMs: Double?,
    val rms: Float,
    val confidence: Float,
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
