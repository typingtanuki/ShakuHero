package com.shaku.hero.audio

import kotlin.time.TimeSource

internal object MonotonicTime {
  private val origin = TimeSource.Monotonic.markNow()

  fun nowMs(): Long = origin.elapsedNow().inWholeMilliseconds
}
