package com.shaku.hero.audio

import com.shaku.hero.data.AudioFileReader
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister

data class AudioTranscription(
  val notes: List<ShakuhachiNoteWithRegister>,
  val bpm: Int,
)

class AudioFileTranscriber(
  private val audioFileReader: AudioFileReader,
) {
  fun transcribe(
    filePath: String,
    length: ShakuhachiLength,
  ): AudioTranscription {
    var tempoSession: TempoDetector.Session? = null
    audioFileReader.streamAudioFile(
      path = filePath,
      onInfo = { info -> tempoSession = TempoDetector.newSession(info.sampleRate) },
      onSamples = { samples -> tempoSession?.addSamples(samples) },
    )
    val bpm =
      TempoDetector
        .bpmOrDefault(tempoSession?.finish())
        .coerceIn(
          FluteTranscriptionEngine.TranscriptionConfig.MIN_BPM,
          FluteTranscriptionEngine.TranscriptionConfig.MAX_BPM,
        )

    val engine = FluteTranscriptionEngine()
    var session: FluteTranscriptionEngine.TranscriptionSession? = null
    audioFileReader.streamAudioFile(
      path = filePath,
      onInfo = { info ->
        session =
          engine.createSession(
            config = FluteTranscriptionEngine.TranscriptionConfig(length = length, bpm = bpm),
            sampleRate = info.sampleRate,
            totalDurationMs = info.durationMs,
          )
      },
      onSamples = { samples -> session?.addSamples(samples) },
    )
    return AudioTranscription(
      notes = session?.finish() ?: throw IllegalArgumentException("Failed to initialize audio decoder."),
      bpm = bpm,
    )
  }
}
