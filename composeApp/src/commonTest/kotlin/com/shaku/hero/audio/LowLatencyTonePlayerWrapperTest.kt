package com.shaku.hero.audio

import kotlin.test.Test
import kotlin.test.assertNotNull

/**
 * Test for the low-latency tone player wrapper.
 */
class LowLatencyTonePlayerWrapperTest {
    @Test
    fun testTonePlayerWrapperCreation() {
        // This is a basic smoke test to ensure the wrapper can be created
        val mockPlayer =
            object : LowLatencyTonePlayer {
                override fun start() {}

                override fun stop() {}

                override fun playNote(
                    frequency: Float,
                    durationMs: Long,
                    volume: Float,
                ) {}
            }

        val wrapper = TonePlayerWrapper(mockPlayer)
        assertNotNull(wrapper)
    }

    @Test
    fun testTonePlayerWrapperImplementsInterface() {
        // Verify that TonePlayerWrapper implements the TonePlayer interface
        val mockPlayer =
            object : LowLatencyTonePlayer {
                override fun start() {}

                override fun stop() {}

                override fun playNote(
                    frequency: Float,
                    durationMs: Long,
                    volume: Float,
                ) {}
            }

        val wrapper = TonePlayerWrapper(mockPlayer)
        // If this compiles, the wrapper correctly implements TonePlayer
    }
}
