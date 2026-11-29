package com.shaku.hero.viewmodel

import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister

internal data class AnnotationTextDocument(
  val songId: String,
  val shakuhachiLength: ShakuhachiLength,
  val durationMs: Long,
  val events: List<AnnotationNoteEvent>,
  val sourceFingerprint: String? = null,
)

internal object AnnotationTextCodec {
  private const val HEADER = "SHAKU_ANNOTATION\t1"

  fun format(
    songId: String,
    shakuhachiLength: ShakuhachiLength,
    durationMs: Long,
    events: List<AnnotationNoteEvent>,
    provenance: String? = null,
  ): String =
    buildString {
      appendLine(HEADER)
      appendLine("song\t$songId")
      appendLine("length\t${shakuhachiLength.name}")
      appendLine("duration_ms\t$durationMs")
      provenance?.let { value -> appendLine("# provenance\t$value") }
      appendLine("# event\tstart_ms\tend_ms\tnote\tregister\tduration_sixteenths")
      events.forEach { event ->
        val note = event.note
        append("event\t${event.startMs}\t${event.endMs}\t")
        if (note == null) {
          appendLine("REST\t-\t0")
        } else {
          appendLine("${note.note.name}\t${note.register.name}\t${note.noteDuration}")
        }
      }
    }

  fun parse(text: String): AnnotationTextDocument {
    val provenanceLines =
      text
        .lineSequence()
        .map { rawLine -> rawLine.trimEnd() }
        .filter { line -> line.startsWith("# provenance\t") }
        .toList()
    require(provenanceLines.size <= 1) { "Annotation text contains multiple provenance values." }
    val sourceFingerprint =
      provenanceLines
        .singleOrNull()
        ?.substringAfter('\t')
        ?.split(';')
        ?.firstOrNull { field -> field.startsWith("sha256=") }
        ?.substringAfter('=')
        ?.also { fingerprint ->
          require(fingerprint.length == 64 && fingerprint.all { character -> character in '0'..'9' || character in 'a'..'f' }) {
            "Annotation text has an invalid source fingerprint."
          }
        }
    val lines = ArrayList<String>()
    text.lineSequence().forEach { rawLine ->
      val line = rawLine.trimEnd()
      if (line.isNotBlank() && !line.startsWith("#")) lines.add(line)
    }
    require(lines.size >= 5) { "Annotation text is incomplete." }
    require(lines[0] == HEADER) { "Unsupported annotation text version." }

    val songFields = lines[1].split('\t')
    require(songFields.size == 2 && songFields[0] == "song" && songFields[1].isNotBlank()) {
      "Annotation text has no valid song id."
    }
    val lengthFields = lines[2].split('\t')
    require(lengthFields.size == 2 && lengthFields[0] == "length") { "Annotation text has no shakuhachi length." }
    val length =
      ShakuhachiLength.entries.firstOrNull { candidate -> candidate.name == lengthFields[1] }
        ?: error("Annotation text has an unknown shakuhachi length.")
    val durationFields = lines[3].split('\t')
    require(durationFields.size == 2 && durationFields[0] == "duration_ms") {
      "Annotation text has no valid recording duration."
    }
    val durationMs =
      durationFields[1].toLongOrNull()?.takeIf { value -> value > 0L }
        ?: error("Annotation text has an invalid recording duration.")

    val events =
      lines.drop(4).map { line ->
        val fields = line.split('\t')
        require(fields.size == 6 && fields[0] == "event") { "Annotation event must contain six tab-separated fields." }
        val startMs =
          fields[1].toLongOrNull()?.takeIf { value -> value >= 0L }
            ?: error("Annotation event has an invalid start time.")
        val endMs =
          fields[2].toLongOrNull()?.takeIf { value -> value > startMs && value <= durationMs }
            ?: error("Annotation event has an invalid end time.")
        val notationDuration =
          fields[5].toIntOrNull()?.takeIf { value -> value >= 0 }
            ?: error("Annotation event has an invalid notation duration.")
        val note =
          if (fields[3] == "REST") {
            require(fields[4] == "-" && notationDuration == 0) { "REST events must not have a pitch or notation duration." }
            null
          } else {
            val pitch =
              ShakuhachiNote.entries.firstOrNull { candidate -> candidate.name == fields[3] }
                ?: error("Annotation event has an unknown note.")
            require(pitch != ShakuhachiNote.REST && notationDuration > 0) {
              "Pitched events must have a note and positive notation duration."
            }
            val register =
              ShakuhachiRegister.entries.firstOrNull { candidate -> candidate.name == fields[4] }
                ?: error("Annotation event has an unknown register.")
            ShakuhachiNoteWithRegister(
              note = pitch,
              register = register,
              noteDuration = notationDuration,
              measuredDurationMs = endMs - startMs,
            )
          }
        AnnotationNoteEvent(startMs = startMs, endMs = endMs, note = note)
      }
    require(events.isNotEmpty()) { "Annotation text contains no events." }
    require(events.zipWithNext().all { pair -> pair.first.endMs <= pair.second.startMs }) {
      "Annotation events must be ordered and must not overlap."
    }
    return AnnotationTextDocument(songFields[1], length, durationMs, events, sourceFingerprint)
  }
}
