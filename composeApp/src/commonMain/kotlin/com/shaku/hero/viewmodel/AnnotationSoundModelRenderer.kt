package com.shaku.hero.viewmodel

import com.shaku.hero.audio.ShakuhachiSoundModel
import com.shaku.hero.audio.SpectrogramAnalyzer
import com.shaku.hero.audio.SpectrogramData
import com.shaku.hero.data.ShakuhachiPitchWithRegister
import kotlin.math.pow

internal object AnnotationSoundModelRenderer {
  const val SAMPLE_RATE = 22_050

  fun renderRows(
    events: List<AnnotationNoteEvent>,
    pitches: List<ShakuhachiPitchWithRegister>,
    durationMs: Long,
    rowDurationMs: Long,
    ensureActive: () -> Unit = {},
    onProgress: (Float) -> Unit = {},
  ): List<SpectrogramData> =
    renderRowsCached(
      events = events,
      pitches = pitches,
      durationMs = durationMs,
      rowDurationMs = rowDurationMs,
      ensureActive = ensureActive,
      onProgress = onProgress,
    ).rows

  fun renderRowsCached(
    events: List<AnnotationNoteEvent>,
    pitches: List<ShakuhachiPitchWithRegister>,
    durationMs: Long,
    rowDurationMs: Long,
    previous: RenderCache? = null,
    ensureActive: () -> Unit = {},
    onProgress: (Float) -> Unit = {},
  ): RenderCache {
    require(durationMs >= 0L)
    require(rowDurationMs > 0L)
    if (durationMs == 0L) {
      return RenderCache(emptyList(), emptyList(), pitches, rowDurationMs, 0, emptyList())
    }

    val totalSampleCount = ((durationMs * SAMPLE_RATE + 999L) / 1_000L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    val rowSampleCount = (rowDurationMs * SAMPLE_RATE / 1_000L).coerceAtLeast(1L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    val timeline =
      events.mapIndexed { eventIndex, event ->
        val previousNote = events.getOrNull(eventIndex - 1)?.note
        val note = event.note
        val startSample = event.startMs * SAMPLE_RATE / 1_000L
        val endSample = event.endMs * SAMPLE_RATE / 1_000L
        val pitch =
          note?.let { target ->
            pitches.firstOrNull { candidate -> candidate.note == target.note && candidate.register == target.register }
              ?: error("Missing pitch for ${target.note}/${target.register}")
          }
        val bendFactor = note?.let { target -> 2.0.pow(target.pitchBend.toDouble() / 12.0).toFloat() } ?: 1f
        val startPressure = note?.let { target -> (target.volumeAtProgress(0.0) * target.expression).coerceIn(0f, 1f) } ?: 0f
        val endPressure = note?.let { target -> (target.volumeAtProgress(1.0) * target.expression).coerceIn(0f, 1f) } ?: 0f
        SynthEvent(
          startSample = startSample,
          endSample = endSample,
          frequency = pitch?.frequency?.times(bendFactor),
          startPressure = startPressure,
          endPressure = endPressure,
          openness = note?.brightness ?: 0.5f,
          repeatArticulation = note?.hasRepeatArticulationAfter(previousNote) == true,
        )
      }

    val estimatedRowCount = ((totalSampleCount.toLong() + rowSampleCount - 1L) / rowSampleCount).toInt()
    val rows = ArrayList<SpectrogramData>(estimatedRowCount)
    val rowSampleCounts = ArrayList<Int>(estimatedRowCount)
    val lookaheadSampleCount = SpectrogramAnalyzer.FFT_SIZE - 1
    var sampleOffset = 0
    while (sampleOffset < totalSampleCount) {
      ensureActive()
      val sampleCount = minOf(rowSampleCount, totalSampleCount - sampleOffset)
      require(sampleCount <= Int.MAX_VALUE - lookaheadSampleCount)
      val rowStartSample = sampleOffset.toLong()
      val contextStartSample = (rowStartSample - SpectrogramAnalyzer.FFT_SIZE).coerceAtLeast(0L)
      val contextEndSample = rowStartSample + sampleCount + lookaheadSampleCount
      val seed = rowSeed(timeline, contextStartSample)
      val cachedRow =
        reusableRow(
          previous = previous,
          timeline = timeline,
          pitches = pitches,
          rowDurationMs = rowDurationMs,
          rowSampleCount = rowSampleCount,
          rowIndex = rows.size,
          sampleCount = sampleCount,
          contextStartSample = contextStartSample,
          contextEndSample = contextEndSample,
          seed = seed,
        )
      if (cachedRow != null) {
        rows.add(cachedRow)
      } else {
        val model = ShakuhachiSoundModel(SAMPLE_RATE.toFloat())
        model.restore(
          model.snapshot().copy(
            currentFrequency = seed.frequency,
            hasStartedSoundingNote = seed.hasStartedSoundingNote,
          ),
        )
        var eventIndex = firstEventAfter(timeline, contextStartSample)
        var currentFrequency = seed.frequency
        var renderedEventIndex = -1
        val samples = FloatArray(sampleCount + lookaheadSampleCount)

        fun renderSample(sampleIndex: Long): Float {
          while (eventIndex < timeline.size && sampleIndex >= timeline[eventIndex].endSample) eventIndex++
          val event = timeline.getOrNull(eventIndex)
          var pressure = 0f
          var openness = 0.5f
          val currentEventIndex = if (event != null && sampleIndex >= event.startSample) eventIndex else -1
          if (currentEventIndex != renderedEventIndex) {
            if (currentEventIndex >= 0 && timeline[currentEventIndex].repeatArticulation) {
              model.triggerRepeatArticulation()
            }
            renderedEventIndex = currentEventIndex
          }
          if (event != null && sampleIndex >= event.startSample) {
            event.frequency?.let { frequency -> currentFrequency = frequency }
            val eventDuration = (event.endSample - event.startSample).coerceAtLeast(1L)
            val progress = ((sampleIndex - event.startSample).toFloat() / eventDuration).coerceIn(0f, 1f)
            pressure = event.startPressure + (event.endPressure - event.startPressure) * progress
            openness = event.openness
          }
          return model.nextSample(currentFrequency, pressure, openness)
        }

        var prerollSample = contextStartSample
        while (prerollSample < rowStartSample) {
          renderSample(prerollSample)
          if ((prerollSample and 0x3fffL) == 0L) ensureActive()
          prerollSample++
        }
        for (sampleIndex in samples.indices) {
          samples[sampleIndex] = renderSample(rowStartSample + sampleIndex)
          if ((sampleIndex and 0x3fff) == 0) ensureActive()
        }

        val analyzed = SpectrogramAnalyzer.analyze(samples, SAMPLE_RATE, ensureActive = ensureActive)
        val visibleFrameCount = (sampleCount + analyzed.hopSizeSamples - 1) / analyzed.hopSizeSamples
        rows.add(
          if (visibleFrameCount == analyzed.frameCount) {
            analyzed
          } else {
            analyzed.copy(
              frameCount = visibleFrameCount,
              magnitudes = analyzed.magnitudes.copyOf(visibleFrameCount * analyzed.frequencyBandCount),
            )
          },
        )
      }
      rowSampleCounts.add(sampleCount)
      sampleOffset += sampleCount
      ensureActive()
      onProgress(sampleOffset.toFloat() / totalSampleCount)
    }
    return RenderCache(
      rows = rows,
      timeline = timeline,
      pitches = pitches,
      rowDurationMs = rowDurationMs,
      rowSampleCount = rowSampleCount,
      rowSampleCounts = rowSampleCounts,
    )
  }

  private fun reusableRow(
    previous: RenderCache?,
    timeline: List<SynthEvent>,
    pitches: List<ShakuhachiPitchWithRegister>,
    rowDurationMs: Long,
    rowSampleCount: Int,
    rowIndex: Int,
    sampleCount: Int,
    contextStartSample: Long,
    contextEndSample: Long,
    seed: RowSeed,
  ): SpectrogramData? {
    if (previous == null || previous.rowDurationMs != rowDurationMs || previous.rowSampleCount != rowSampleCount) return null
    if (previous.pitches != pitches || previous.rowSampleCounts.getOrNull(rowIndex) != sampleCount) return null
    if (seed != rowSeed(previous.timeline, contextStartSample)) return null
    if (!sameRelevantEvents(timeline, previous.timeline, contextStartSample, contextEndSample)) return null
    return previous.rows.getOrNull(rowIndex)
  }

  private fun sameRelevantEvents(
    current: List<SynthEvent>,
    previous: List<SynthEvent>,
    contextStartSample: Long,
    contextEndSample: Long,
  ): Boolean {
    var currentIndex = firstEventAfter(current, contextStartSample)
    var previousIndex = firstEventAfter(previous, contextStartSample)
    while (true) {
      val currentEvent = current.getOrNull(currentIndex)?.takeIf { event -> event.startSample < contextEndSample }
      val previousEvent = previous.getOrNull(previousIndex)?.takeIf { event -> event.startSample < contextEndSample }
      if ((currentEvent == null) != (previousEvent == null)) return false
      if (currentEvent == null) return true
      if (currentEvent != previousEvent) return false
      currentIndex++
      previousIndex++
    }
  }

  private fun firstEventAfter(
    timeline: List<SynthEvent>,
    sampleIndex: Long,
  ): Int {
    var index = 0
    while (index < timeline.size && timeline[index].endSample <= sampleIndex) index++
    return index
  }

  private fun rowSeed(
    timeline: List<SynthEvent>,
    contextStartSample: Long,
  ): RowSeed {
    var frequency = 440f
    var hasStartedSoundingNote = false
    for (event in timeline) {
      if (event.startSample >= contextStartSample) break
      event.frequency?.let { targetFrequency ->
        frequency = targetFrequency
        hasStartedSoundingNote = true
      }
    }
    return RowSeed(frequency, hasStartedSoundingNote)
  }

  internal data class RenderCache(
    val rows: List<SpectrogramData>,
    internal val timeline: List<SynthEvent>,
    internal val pitches: List<ShakuhachiPitchWithRegister>,
    internal val rowDurationMs: Long,
    internal val rowSampleCount: Int,
    internal val rowSampleCounts: List<Int>,
  )

  internal data class SynthEvent(
    val startSample: Long,
    val endSample: Long,
    val frequency: Float?,
    val startPressure: Float,
    val endPressure: Float,
    val openness: Float,
    val repeatArticulation: Boolean,
  )

  private data class RowSeed(
    val frequency: Float,
    val hasStartedSoundingNote: Boolean,
  )
}
