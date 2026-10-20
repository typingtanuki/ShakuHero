package com.shaku.hero.audio

import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertTrue

class MonotonicTimeTest {
  @Test
  fun elapsedTimeAdvancesMonotonically() =
    runBlocking {
      val start = MonotonicTime.nowMs()
      delay(100)
      val elapsed = MonotonicTime.nowMs() - start

      assertTrue(elapsed >= 50L)
    }
}
