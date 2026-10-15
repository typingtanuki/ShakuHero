package com.shaku.hero.audio

import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.SourceDataLine
import kotlin.math.abs

/**
 * JVM implementation of TonePlayer using a persistent SourceDataLine.
 * Uses a singleton audio thread and shared ToneGenerator.
 */
class TonePlayerJvm : TonePlayer {
  companion object {
    private val isRunning = AtomicBoolean(true)
    private const val SAMPLE_RATE = 44100f
    private val generator = ToneGenerator(SAMPLE_RATE)
    private val noteEndTime = AtomicLong(0)
    private var activeLine: SourceDataLine? = null

    @Volatile
    private var lastFrequency: Float = -1f

    @Volatile
    private var lastStopTime: Long = 0

    private val audioThread =
      Thread {
        val format = AudioFormat(SAMPLE_RATE, 16, 2, true, false)
        val info = DataLine.Info(SourceDataLine::class.java, format)

        // Try to find a working output mixer
        val mixers = AudioSystem.getMixerInfo()
        for (mInfo in mixers) {
          try {
            val mixer = AudioSystem.getMixer(mInfo)
            if (mixer.isLineSupported(info)) {
              val line = mixer.getLine(info) as SourceDataLine
              line.open(format, 8192)
              line.start()
              activeLine = line
              println("TonePlayerJvm: Connected to Mixer: ${mInfo.name}")
              break
            }
          } catch (e: Exception) {
            continue
          }
        }

        // Fallback to default
        if (activeLine == null) {
          try {
            activeLine =
              AudioSystem.getSourceDataLine(format).apply {
                open(format, 8192)
                start()
              }
            println("TonePlayerJvm: Connected to Default SourceDataLine")
          } catch (e: Exception) {
            println("TonePlayerJvm: FAILED to open any audio line: ${e.message}")
            return@Thread
          }
        }

        val line = activeLine ?: return@Thread
        val samplesPerChunk = 256
        val buffer = ByteArray(samplesPerChunk * 4) // Stereo 16-bit

        while (isRunning.get()) {
          generator.isNoteActive = System.currentTimeMillis() < noteEndTime.get()

          for (i in 0 until samplesPerChunk) {
            val sampleValue = (generator.nextSample() * 32767.0).toInt().coerceIn(-32768, 32767)

            val b1 = (sampleValue and 0xFF).toByte()
            val b2 = ((sampleValue shr 8) and 0xFF).toByte()

            // Left Channel
            buffer[i * 4] = b1
            buffer[i * 4 + 1] = b2
            // Right Channel
            buffer[i * 4 + 2] = b1
            buffer[i * 4 + 3] = b2
          }
          line.write(buffer, 0, buffer.size)
        }

        try {
          line.stop()
          line.close()
        } catch (e: Exception) {
        }
      }.apply {
        name = "TonePlayerGlobalThread"
        isDaemon = true
        start()
      }
  }

  override fun playTone(
    frequency: Float,
    durationMs: Long,
    volume: Float,
    atariFrequency: Float?,
    attackStrength: Float,
    releaseStrength: Float,
    vibrato: Float,
    tremoloAmplitude: Float,
    pitchBend: Float,
    decay: Float,
    expression: Float,
    brightness: Float,
    aftertouch: Float,
    portamento: Boolean,
    atariOnAttack: Boolean,
    endVolume: Float,
  ) {
    val now = System.currentTimeMillis()
    val isSameNote = abs(frequency - lastFrequency) < 0.1f
    val isRecent = (now - lastStopTime) < 300

    if (atariOnAttack) {
      generator.targetFrequency = frequency
      generator.triggerAtari(atariFrequency)
    } else if (isSameNote && (generator.isNoteActive || isRecent)) {
      generator.triggerAtari(atariFrequency)
    }

    generator.targetFrequency = frequency
    generator.setVolumeRamp(volume, endVolume, durationMs)
    generator.attackStrength = attackStrength
    generator.releaseStrength = releaseStrength
    generator.vibratoDepth = vibrato
    generator.tremoloAmplitude = tremoloAmplitude
    generator.pitchBendSemitones = pitchBend
    generator.decayRate = decay
    generator.expression = expression
    generator.brightness = brightness
    generator.aftertouch = aftertouch
    generator.portamentoEnabled = portamento

    noteEndTime.set(System.currentTimeMillis() + durationMs)
    lastFrequency = frequency
  }

  override fun stopTone() {
    if (generator.isNoteActive) {
      lastStopTime = System.currentTimeMillis()
      noteEndTime.set(0)
    }
  }

  override fun getLatencyMs(): Long {
    val line = activeLine ?: return 0
    val format = line.format
    return (line.bufferSize.toLong() * 1000L) / (format.frameSize * format.frameRate).toLong()
  }
}
