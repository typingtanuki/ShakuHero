package com.shaku.hero.viewmodel

import com.shaku.hero.audio.ShakuhachiSoundModel
import com.shaku.hero.audio.SpectrogramAnalyzer
import com.shaku.hero.audio.SpectrogramData
import com.shaku.hero.data.ShakuhachiPitchWithRegister

internal object AnnotationSoundModelRenderer {
  const val SAMPLE_RATE = 22_050

  fun renderRows(
    events: List<AnnotationNoteEvent>,
    pitches: List<ShakuhachiPitchWithRegister>,
    durationMs: Long,
    rowDurationMs: Long,
    ensureActive: () -> Unit = {},
    onProgress: (Float) -> Unit = {},
  ): List<SpectrogramData> {
    require(durationMs >= 0L)
    require(rowDurationMs > 0L)
    if (durationMs == 0L) return emptyList()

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
        val startPressure = note?.let { target -> (target.volume * target.expression).coerceIn(0f, 1f) } ?: 0f
        val endVolume =
          note?.let { target ->
            if (target.volumeFadeCount > 0) {
              target.volume * (1f - target.volumeFadeCount * 0.25f)
            } else {
              target.volume + target.volumeCrescendoCount * 0.25f
            }
          } ?: 0f
        val endPressure = note?.let { target -> (endVolume * target.expression).coerceIn(0f, 1f) } ?: 0f
        SynthEvent(
          startSample = startSample,
          endSample = endSample,
          frequency = pitch?.frequency,
          startPressure = startPressure,
          endPressure = endPressure,
          openness = note?.brightness ?: 0.5f,
          repeatArticulation = note?.hasRepeatArticulationAfter(previousNote) == true,
        )
      }

    val model = ShakuhachiSoundModel(SAMPLE_RATE.toFloat())
    val estimatedRowCount = ((totalSampleCount.toLong() + rowSampleCount - 1L) / rowSampleCount).toInt()
    val rows = ArrayList<SpectrogramData>(estimatedRowCount)
    var eventIndex = 0
    var currentFrequency = 440f
    var renderedEventIndex = -1
    var sampleOffset = 0
    while (sampleOffset < totalSampleCount) {
      ensureActive()
      val sampleCount = minOf(rowSampleCount, totalSampleCount - sampleOffset)
      val lookaheadSampleCount = SpectrogramAnalyzer.FFT_SIZE - 1
      require(sampleCount <= Int.MAX_VALUE - lookaheadSampleCount)
      val samples = FloatArray(sampleCount + lookaheadSampleCount)

      fun renderSample(sampleIndex: Int): Float {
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

      for (rowIndex in 0 until sampleCount) {
        samples[rowIndex] = renderSample(sampleOffset + rowIndex)
        if ((rowIndex and 0x3fff) == 0) ensureActive()
      }

      val rowEndState = model.snapshot()
      val rowEndRenderedEventIndex = renderedEventIndex
      val rowEndEventIndex = eventIndex
      val rowEndFrequency = currentFrequency
      for (lookaheadIndex in 0 until lookaheadSampleCount) {
        samples[sampleCount + lookaheadIndex] = renderSample(sampleOffset + sampleCount + lookaheadIndex)
        if ((lookaheadIndex and 0x3fff) == 0) ensureActive()
      }
      model.restore(rowEndState)
      eventIndex = rowEndEventIndex
      renderedEventIndex = rowEndRenderedEventIndex
      currentFrequency = rowEndFrequency

      val analyzed = SpectrogramAnalyzer.analyze(samples, SAMPLE_RATE)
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
      sampleOffset += sampleCount
      ensureActive()
      onProgress(sampleOffset.toFloat() / totalSampleCount)
    }
    return rows
  }

  private data class SynthEvent(
    val startSample: Long,
    val endSample: Long,
    val frequency: Float?,
    val startPressure: Float,
    val endPressure: Float,
    val openness: Float,
    val repeatArticulation: Boolean,
  )
}
