package com.shaku.hero.viewmodel

import com.shaku.hero.data.ShakuhachiLength

internal object AnnotationReportFormatter {
  fun format(
    songTitle: String,
    length: ShakuhachiLength,
    bpm: Int,
    events: List<AnnotationNoteEvent>,
  ): String =
    buildString {
      appendLine("Song: $songTitle")
      appendLine("Shakuhachi length: ${length.value} shaku")
      appendLine("Tempo: $bpm BPM")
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
