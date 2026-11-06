package com.shaku.hero.audio

import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiPitchDatabase
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.roundToLong

class FluteTranscriptionEngine(
  private val pitchDetector: PitchDetector = YinPitchDetector(),
  private val frameSize: Int = 2048,
  private val hopSize: Int = 512,
  private val minConfidence: Float = 0.35f,
  private val maxCentsDeviation: Float = 80f,
) {
  private val minimumStableFrames = 5

  data class TranscriptionConfig(
    val length: ShakuhachiLength,
    val bpm: Int,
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
    private val safeFrameSize = frameSize.coerceAtLeast(256)
    private val safeHopSize = hopSize.coerceAtLeast(128).coerceAtMost(safeFrameSize)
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
      totalSamples += samples.size
      ensureCapacity(count + samples.size)
      appendSamples(samples)
      processFrames()
    }

    fun finish(): List<ShakuhachiNoteWithRegister> {
      processFrames()
      if (observations.isEmpty()) return emptyList()
      val merged = mergeObservations(totalDurationMs?.toDouble() ?: totalSamples * 1000.0 / sampleRate)
      val filtered = mergeBriefPitchExcursions(merged)
      val trimmed = trimRests(filtered)
      return applyAudioVolumeDynamics(filtered, trimmed)
    }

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

    private fun processFrames() {
      while (count >= safeFrameSize) {
        for (i in 0 until safeFrameSize) {
          frame[i] = buffer[(head + i) % buffer.size]
        }

        val shortRms = calculateRms(frame, safeHopSize)
        val frameRms = calculateRms(frame, safeFrameSize)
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
        val timeMs = ((processedSamples + (safeFrameSize / 2)) * 1000.0) / sampleRate.toDouble()
        val confidentBlockNote = classifyPitch(result.pitch, result.confidence, config.length)
        val blockNote =
          if (confidentBlockNote.note == ShakuhachiNote.REST && result.confidence < minConfidence) {
            val continuationCandidate = classifyPitch(result.pitch, minConfidence, config.length)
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
            processedSamples * 1000.0 / sampleRate.toDouble()
          } else {
            null
          }
        observations.add(Observation(timeMs, blockNote, onsetTimeMs, frameRms))

        head = (head + safeHopSize) % buffer.size
        count -= safeHopSize
        processedSamples += safeHopSize.toLong()
      }
    }

    private fun mergeObservations(totalDurationMs: Double): List<ShakuhachiNoteWithRegister> {
      val merged = mutableListOf<ShakuhachiNoteWithRegister>()
      var current = observations.first().note
      var segmentStartMs = 0.0
      var index = 1

      while (index < observations.size) {
        val candidate = observations[index].note
        if (candidate == current) {
          val onsetTimeMs = observations[index].onsetTimeMs
          if (onsetTimeMs != null && onsetTimeMs > segmentStartMs) {
            merged.add(toNote(current, onsetTimeMs - segmentStartMs))
            segmentStartMs = onsetTimeMs
          }
          index++
          continue
        }

        var runEnd = index + 1
        while (runEnd < observations.size && observations[runEnd].note == candidate) runEnd++
        if (runEnd - index >= minimumStableFrames) {
          val boundaryMs = observations[index].onsetTimeMs ?: observations[index].timeMs
          merged.add(toNote(current, boundaryMs - segmentStartMs))
          current = candidate
          segmentStartMs = boundaryMs
        }
        index = runEnd
      }

      merged.add(toNote(current, totalDurationMs - segmentStartMs))
      return merged
    }

    private fun toNote(
      note: BlockNote,
      durationMs: Double,
    ): ShakuhachiNoteWithRegister =
      ShakuhachiNoteWithRegister(
        note = note.note,
        register = note.register ?: ShakuhachiRegister.OTSU,
        noteDuration = (durationMs / msPer16th).roundToInt().coerceAtLeast(1),
        measuredDurationMs = durationMs.roundToLong().coerceAtLeast(1L),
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
    length: ShakuhachiLength,
  ): BlockNote {
    if (pitch == null || confidence < minConfidence) {
      return BlockNote(ShakuhachiNote.REST, null)
    }

    val closest =
      ShakuhachiPitchDatabase.findClosestPitchWithRegister(pitch, length)
        ?: return BlockNote(ShakuhachiNote.REST, null)
    val cents = 1200.0 * log2(pitch / closest.pitch.frequency)
    return if (abs(cents) > maxCentsDeviation) {
      BlockNote(ShakuhachiNote.REST, null)
    } else {
      BlockNote(closest.pitch.note, closest.pitch.register)
    }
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
