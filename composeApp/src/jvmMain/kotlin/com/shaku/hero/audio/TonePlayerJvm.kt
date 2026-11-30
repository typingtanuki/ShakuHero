package com.shaku.hero.audio

import com.shaku.hero.data.PerformanceTake
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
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
    private val isRunning = AtomicBoolean(false)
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

    @Volatile
    private var outputReady = CountDownLatch(1)

    @Volatile
    private var outputFailure: Throwable? = null

    private val outputLock = Any()
    private val outputPreparationMutex = Mutex()

    @Volatile
    private var audioThread: Thread? = null

    private fun startAudioThread() {
      synchronized(outputLock) {
        if (audioThread?.isAlive == true) return
        isRunning.set(true)
        outputReady = CountDownLatch(1)
        outputFailure = null
        val readySignal = outputReady
        audioThread =
          Thread {
            val format = AudioFormat(SAMPLE_RATE, 16, 2, true, false)
            val info = DataLine.Info(SourceDataLine::class.java, format)
            var lastFailure: Exception? = null
            var outputLine: SourceDataLine? = null
            val line =
              try {
                for (mInfo in AudioSystem.getMixerInfo()) {
                  var candidate: SourceDataLine? = null
                  try {
                    val mixer = AudioSystem.getMixer(mInfo)
                    if (!mixer.isLineSupported(info)) continue
                    candidate = mixer.getLine(info) as SourceDataLine
                    candidate.open(format, 8192)
                    candidate.start()
                    outputLine = candidate
                    println("TonePlayerJvm: Connected to Mixer: ${mInfo.name}")
                    break
                  } catch (exception: Exception) {
                    lastFailure = exception
                    candidate?.close()
                  }
                }

                if (outputLine == null) {
                  outputLine =
                    try {
                      AudioSystem
                        .getSourceDataLine(format)
                        .apply {
                          open(format, 8192)
                          start()
                        }.also { println("TonePlayerJvm: Connected to Default SourceDataLine") }
                    } catch (exception: Exception) {
                      lastFailure?.let(exception::addSuppressed)
                      throw exception
                    }
                }
                outputLine ?: throw IllegalStateException("No compatible audio output device was found.")
              } catch (exception: Exception) {
                outputFailure =
                  IllegalStateException(
                    "No compatible audio output device is available. Connect or select a speaker or headphones, then retry playback.",
                    exception,
                  )
                isRunning.set(false)
                readySignal.countDown()
                println("TonePlayerJvm: FAILED to open any audio line: ${exception.message}")
                return@Thread
              }

            activeLine = line
            readySignal.countDown()
            val samplesPerChunk = 256
            val buffer = ByteArray(samplesPerChunk * 4)
            try {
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
                  val sampleValue =
                    (mixTakeAndGuide(generator.nextSample().toFloat(), takeSample, mix) * 32767f)
                      .toInt()
                      .coerceIn(-32768, 32767)
                  val b1 = (sampleValue and 0xFF).toByte()
                  val b2 = ((sampleValue shr 8) and 0xFF).toByte()
                  buffer[i * 4] = b1
                  buffer[i * 4 + 1] = b2
                  buffer[i * 4 + 2] = b1
                  buffer[i * 4 + 3] = b2
                }
                line.write(buffer, 0, buffer.size)
              }
            } catch (exception: Exception) {
              outputFailure = IllegalStateException("Audio output stopped during playback.", exception)
            } finally {
              activeLine = null
              try {
                line.stop()
                line.close()
              } catch (_: Exception) {
              }
              isRunning.set(false)
            }
          }.apply {
            name = "TonePlayerGlobalThread"
            isDaemon = true
            start()
          }
      }
    }

    init {
      startAudioThread()
    }
  }

  override suspend fun prepare(): Result<Unit> =
    outputPreparationMutex.withLock {
      withContext(Dispatchers.IO) {
        startAudioThread()
        val readySignal = outputReady
        val ready =
          try {
            runInterruptible { readySignal.await(5, TimeUnit.SECONDS) }
          } catch (exception: InterruptedException) {
            Thread.currentThread().interrupt()
            return@withContext Result.failure(
              IllegalStateException("Interrupted while opening audio output.", exception),
            )
          }
        if (!ready) {
          return@withContext Result.failure(
            IllegalStateException("Timed out while opening audio output. Retry shortly."),
          )
        }
        outputFailure?.let { failure ->
          runInterruptible { audioThread?.join() }
          return@withContext Result.failure(failure)
        }
        if (activeLine?.isOpen == true && audioThread?.isAlive == true) {
          Result.success(Unit)
        } else {
          Result.failure(IllegalStateException("Audio output stopped before it could be prepared."))
        }
      }
    }

  private fun ensurePreparedOutput() {
    check(activeLine?.isOpen == true && audioThread?.isAlive == true) {
      "Audio output is not prepared. Retry playback after the output is available."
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
    ensurePreparedOutput()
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
    ensurePreparedOutput()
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
