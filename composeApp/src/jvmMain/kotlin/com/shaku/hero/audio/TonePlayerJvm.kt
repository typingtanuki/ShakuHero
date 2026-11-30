package com.shaku.hero.audio

import com.shaku.hero.data.PerformanceTake
import java.util.concurrent.atomic.AtomicBoolean
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.SourceDataLine

/**
 * JVM implementation of TonePlayer using a persistent SourceDataLine.
 * Uses a singleton audio thread and shared ToneGenerator.
 */
internal class TonePlayerJvm : SampleClockTonePlayer {
  override val sampleRateHz: Int
    get() = SAMPLE_RATE.toInt()

  override fun currentSamplePosition(): Long = generator.currentSamplePosition

  override fun beginScheduledPlayback(): Long = generator.beginScheduledPlayback()

  override fun schedule(event: TonePlaybackEvent): Boolean = generator.schedule(event)

  companion object {
    private val isRunning = AtomicBoolean(true)
    private const val SAMPLE_RATE = 44100f
    private val generator = ToneGenerator(SAMPLE_RATE)

    private val restartTakePlayback = AtomicBoolean(false)

    @Volatile
    private var takeSamples: ShortArray? = null

    @Volatile
    private var takeSampleRate = SAMPLE_RATE.toInt()

    @Volatile
    private var recordingMix = 0f

    @Volatile
    private var takePlaybackSelected = false

    @Volatile
    private var isTakePlaying = false

    private var takePlaybackPosition = 0.0

    @Volatile
    private var activeLine: SourceDataLine? = null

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

          for (i in 0 until samplesPerChunk) {
            if (restartTakePlayback.getAndSet(false)) takePlaybackPosition = 0.0
            val take = takeSamples
            var takeSample = 0f
            if (isTakePlaying && take != null) {
              val index = takePlaybackPosition.toInt()
              if (index >= take.size) {
                isTakePlaying = false
              } else {
                takeSample = take[index].toFloat() / Short.MAX_VALUE
                takePlaybackPosition += takeSampleRate.toDouble() / SAMPLE_RATE
              }
            }
            val mix = if (takePlaybackSelected) recordingMix else 0f
            val sampleValue = (mixTakeAndGuide(generator.nextSample().toFloat(), takeSample, mix) * 32767f).toInt().coerceIn(-32768, 32767)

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
    repeatArticulation: Boolean,
    endVolume: Float,
  ) {
    val generation = beginScheduledPlayback()
    check(
      scheduleTone(
        generation = generation,
        samplePosition = currentSamplePosition(),
        durationMs = durationMs,
        frequency = frequency,
        volume = volume,
        endVolume = endVolume,
        attackStrength = attackStrength,
        releaseStrength = releaseStrength,
        vibrato = vibrato,
        tremoloAmplitude = tremoloAmplitude,
        pitchBend = pitchBend,
        decay = decay,
        expression = expression,
        brightness = brightness,
        aftertouch = aftertouch,
        portamento = portamento,
        repeatArticulation = repeatArticulation,
      ),
    ) { "Tone playback event queue is full." }
  }

  override fun stopTone() {
    beginScheduledPlayback()
  }

  override fun startTakePlayback(
    take: PerformanceTake,
    takeMix: Float,
  ) {
    takeSamples = take.samples
    takeSampleRate = take.sampleRate
    recordingMix = takeMix.coerceIn(0f, 1f)
    takePlaybackSelected = true
    isTakePlaying = true
    restartTakePlayback.set(true)
  }

  override fun setTakeMix(takeMix: Float) {
    recordingMix = takeMix.coerceIn(0f, 1f)
  }

  override fun pauseTakePlayback() {
    isTakePlaying = false
  }

  override fun resumeTakePlayback() {
    if (takeSamples != null) isTakePlaying = true
  }

  override fun stopTakePlayback() {
    isTakePlaying = false
    takePlaybackSelected = false
    takeSamples = null
    restartTakePlayback.set(true)
  }

  override fun getLatencyMs(): Long {
    val line = activeLine ?: return 0
    val format = line.format
    return (line.bufferSize.toLong() * 1000L) / (format.frameSize * format.frameRate).toLong()
  }
}
