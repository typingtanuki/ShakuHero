package com.shaku.hero.viewmodel

import com.shaku.hero.data.ShakuhachiLength
import kotlin.math.roundToInt

internal object AnnotationReportFormatter {
  fun format(
    songTitle: String,
    length: ShakuhachiLength,
    sourceAudioBpm: Int?,
    sourceTempoConfidence: Float?,
    generatedSongBpm: Int,
    events: List<AnnotationNoteEvent>,
  ): String =
    buildString {
      appendLine("Song: $songTitle")
      appendLine("Shakuhachi length: ${length.value} shaku")
      appendLine("Source audio BPM: ${sourceAudioBpm?.let { bpm -> "$bpm BPM" } ?: "not estimated"}")
      val sourceTempoConfidenceLabel =
        sourceTempoConfidence?.let { confidence ->
          "${(confidence * 100f).roundToInt()}%"
        } ?: "not available"
      appendLine("Source tempo confidence: $sourceTempoConfidenceLabel")
      appendLine("Generated song BPM: $generatedSongBpm BPM")
      appendLine("Events: ${events.size}")
      appendLine()
      appendLine("Index | Start | End | Duration | Note | Written sixteenths")
      events.forEachIndexed { index, event ->
        val durationMs = event.endMs - event.startMs
        val note = event.note
        val pitch = note?.let { "${it.register.name} ${it.note.name}" } ?: "REST"
        val writtenDuration = note?.noteDuration?.toString() ?: "—"
        appendLine(
          "${(index + 1).toString().padStart(2, '0')} | " +
            "${formatTimestamp(event.startMs)} | ${formatTimestamp(event.endMs)} | " +
            "${durationMs}ms | $pitch | $writtenDuration",
        )
      }
    }

  private fun formatTimestamp(milliseconds: Long): String {
    val wholeSeconds = milliseconds / 1_000L
    val fractionalMilliseconds = (milliseconds % 1_000L).toString().padStart(3, '0')
    return "$wholeSeconds.$fractionalMilliseconds s"
  }
}
