package com.shaku.hero.audio

import com.shaku.hero.data.PerformanceTake
import kotlin.math.roundToInt

class PerformanceTakeRecorder(
  private val songId: String,
  private val sampleRate: Int,
  private val startNoteIndex: Int,
  private val startNoteProgress: Float,
  maxDurationMs: Long = MAX_DURATION_MS,
) {
  private val samples = ShortArray((sampleRate * maxDurationMs / 1000L).coerceIn(1L, Int.MAX_VALUE.toLong()).toInt())
  private var size = 0
  private var finished = false

  init {
    require(sampleRate in MIN_SAMPLE_RATE..MAX_SAMPLE_RATE)
    require(startNoteIndex >= 0)
    require(startNoteProgress in 0f..1f)
  }

  @Synchronized
  fun add(samples: FloatArray): Boolean {
    if (finished || size == this.samples.size) return false
    val count = minOf(samples.size, this.samples.size - size)
    for (index in 0 until count) {
      this.samples[size + index] = (samples[index].coerceIn(-1f, 1f) * Short.MAX_VALUE).roundToInt().toShort()
    }
    size += count
    return size < this.samples.size
  }

  @Synchronized
  fun finish(): PerformanceTake? {
    if (finished) return null
    finished = true
    if (size == 0) return null
    return PerformanceTake(songId, sampleRate, startNoteIndex, startNoteProgress, samples.copyOf(size))
  }

  companion object {
    const val MAX_DURATION_MS = 5 * 60 * 1000L
    const val MIN_SAMPLE_RATE = 8000
    const val MAX_SAMPLE_RATE = 96000
  }
}
