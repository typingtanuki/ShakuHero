package com.shaku.hero.audio

import java.io.BufferedInputStream
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.SourceDataLine

class AnnotationAudioPlayerJvm : AnnotationAudioPlayer {
  @Volatile
  private var playbackGeneration = 0L

  @Volatile
  private var activeLine: SourceDataLine? = null

  @Volatile
  private var playbackThread: Thread? = null

  @Synchronized
  override fun play(
    recordingName: String,
    speed: Float,
    onStarted: () -> Unit,
    onCompleted: () -> Unit,
    onFailure: (String) -> Unit,
  ) {
    stop()
    val generation = playbackGeneration
    playbackThread =
      Thread({
        var line: SourceDataLine? = null
        try {
          val resource =
            javaClass.getResourceAsStream("/annotation-audio/$recordingName.wav")
              ?: error("GOT recording $recordingName is not packaged")
          BufferedInputStream(resource).use { input ->
            AudioSystem.getAudioInputStream(input).use { stream ->
              val sourceFormat = stream.format
              val slowFormat =
                javax.sound.sampled.AudioFormat(
                  sourceFormat.encoding,
                  sourceFormat.sampleRate * speed,
                  sourceFormat.sampleSizeInBits,
                  sourceFormat.channels,
                  sourceFormat.frameSize,
                  sourceFormat.frameRate * speed,
                  sourceFormat.isBigEndian,
                )
              val lineInfo = DataLine.Info(SourceDataLine::class.java, slowFormat)
              val openedLine = AudioSystem.getLine(lineInfo) as SourceDataLine
              line = openedLine
              activeLine = openedLine
              openedLine.open(slowFormat)
              openedLine.start()
              onStarted()
              val buffer = ByteArray(16_384)
              while (playbackGeneration == generation) {
                val bytesRead = stream.read(buffer)
                if (bytesRead < 0) break
                openedLine.write(buffer, 0, bytesRead)
              }
              if (playbackGeneration == generation) openedLine.drain()
            }
          }
          if (playbackGeneration == generation) onCompleted()
        } catch (exception: Exception) {
          if (playbackGeneration == generation) onFailure(exception.message ?: "Could not play GOT recording $recordingName")
        } finally {
          line?.stop()
          line?.close()
          if (activeLine === line) activeLine = null
          if (playbackGeneration == generation) playbackThread = null
        }
      }, "got-annotation-playback")
        .apply {
          isDaemon = true
          start()
        }
  }

  @Synchronized
  override fun stop() {
    playbackGeneration++
    activeLine?.let { line ->
      line.stop()
      line.flush()
      line.close()
    }
    activeLine = null
    playbackThread?.interrupt()
    playbackThread = null
  }
}
