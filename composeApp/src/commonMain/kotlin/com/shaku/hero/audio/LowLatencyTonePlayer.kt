package com.shaku.hero.audio

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

/**
 * Low-latency tone player interface with start/stop and note queuing.
 */
interface LowLatencyTonePlayer {
    /**
     * Start the audio engine.
     */
    fun start()

    /**
     * Stop the audio engine and clean up resources.
     */
    fun stop()

    /**
     * Queue a note to be played.
     * @param frequency Frequency in Hz
     * @param durationMs Duration in milliseconds
     * @param volume Volume (0.0 to 1.0)
     */
    fun playNote(
        frequency: Float,
        durationMs: Long,
        volume: Float = 1.0f,
    )
}

/**
 * Data class representing a note to be played.
 */
data class NoteEvent(
    val frequency: Float,
    val durationMs: Long,
    val volume: Float,
    val timestamp: Long = System.nanoTime(),
)

/**
 * Base implementation for low-latency tone playback using a background thread.
 * Subclasses must implement the actual audio rendering.
 */
abstract class AbstractLowLatencyTonePlayer : LowLatencyTonePlayer {
    private val noteChannel = Channel<NoteEvent>(100)
    private var processingJob: Job? = null
    private val scope = CoroutineScope(Dispatchers.Default)

    protected abstract fun renderAudio(
        buffer: ByteArray,
        offset: Int,
        length: Int,
    ): Int

    override fun start() {
        stop() // Clean up any existing job
        processingJob =
            scope.launch {
                for (note in noteChannel) {
                    playNoteInternal(note)
                }
            }
    }

    override fun stop() {
        processingJob?.cancel()
        processingJob = null
        noteChannel.close()
    }

    override fun playNote(
        frequency: Float,
        durationMs: Long,
        volume: Float,
    ) {
        if (processingJob == null) {
            start()
        }
        noteChannel.trySend(NoteEvent(frequency, durationMs, volume))
    }

    private fun playNoteInternal(note: NoteEvent) {
        val sampleRate = 44100
        val numSamples = (note.durationMs * sampleRate / 1000).toInt()
        if (numSamples <= 0) return

        val buffer = ByteArray(numSamples * 2)
        val attackTime = 0.02
        val releaseTime = 0.08
        val durationSec = note.durationMs / 1000.0

        for (i in 0 until numSamples) {
            val time = i.toDouble() / sampleRate
            val envelope =
                when {
                    time < attackTime -> time / attackTime
                    time > durationSec - releaseTime -> (durationSec - time) / releaseTime
                    else -> 1.0
                }.coerceIn(0.0, 1.0)

            val sample = sin(2.0 * PI * note.frequency * time)
            val amplitude = (Short.MAX_VALUE * note.volume * envelope).toInt()
            val value =
                (amplitude * sample).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())

            buffer[i * 2] = (value and 0xFF).toByte()
            buffer[i * 2 + 1] = ((value shr 8) and 0xFF).toByte()
        }

        renderAudio(buffer, 0, buffer.size)
    }
}
