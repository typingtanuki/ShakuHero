package com.shaku.hero.data

import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonIgnoreUnknownKeys

// shortcut: a one-sixteenth cutoff provides a short playback breath window; use a sourced duration when one is known.
private const val BREATH_CUTOFF_IN_SIXTEENTHS = 1.0

/**
 * Data class representing a Shakuhachi song.
 *
 * @property id Unique identifier for the song.
 * @property title Display title of the song.
 * @property notes List of Shakuhachi notes with their durations and expression.
 * @property difficulty Song difficulty on a 1-5 scale.
 * @property timeSignature The time signature defining the musical meter (default: 4/4).
 * @property kinkoScoreTiming Optional source-grid timing and beat points, independent of note durations.
 * @property versionLabel Track or instrument label for choosing among same-title versions.
 * @property japaneseTitle Japanese display title when supplied by the bundled catalog.
 * @property catalog Source collection or repertoire catalog when known.
 * @property school Shakuhachi school when identified by the bundled catalog.
 * @property century Historical period or date supplied by the catalog.
 * @property artist Composer, arranger, or attribution supplied by the catalog.
 * @property history Historical or descriptive context for the song.
 */
@Serializable
enum class SongSource {
  BUNDLED,
  IMPORTED,
}

@Serializable
data class SongNoteFilterSummary(
  val hasMeri: Boolean,
  val hasDaiMeri: Boolean,
  val hasKan: Boolean,
  val hasDaiKan: Boolean,
) {
  companion object {
    fun fromNotes(notes: List<ShakuhachiNoteWithRegister>): SongNoteFilterSummary =
      SongNoteFilterSummary(
        hasMeri = notes.any { note -> note.note.isMeri() && !note.note.isDaiMeri() },
        hasDaiMeri = notes.any { note -> note.note.isDaiMeri() },
        hasKan = notes.any { note -> note.register == ShakuhachiRegister.KAN },
        hasDaiKan = notes.any { note -> note.register == ShakuhachiRegister.DAI_KAN },
      )
  }
}

@OptIn(ExperimentalSerializationApi::class)
@Serializable
@JsonIgnoreUnknownKeys
data class ShakuhachiSong(
  val id: String,
  val title: String,
  val notes: List<ShakuhachiNoteWithRegister>,
  val difficulty: Int = 1,
  val timeSignature: TimeSignature = TimeSignature.COMMON_TIME,
  val practiceTip: String? = null,
  val recommendedLength: ShakuhachiLength? = null,
  val tempoChanges: List<SongTempoChange> = emptyList(),
  val timeSignatureChanges: List<SongTimeSignatureChange> = emptyList(),
  val initialTempoBpm: Float? = null,
  val kinkoScoreTiming: KinkoScoreTiming? = null,
  val versionLabel: String? = null,
  val japaneseTitle: String? = null,
  val catalog: String? = null,
  val school: String? = null,
  val century: String? = null,
  val artist: String? = null,
  val history: String? = null,
  val source: SongSource = SongSource.BUNDLED,
  val notationResourcePath: String? = null,
  val noteFilterSummary: SongNoteFilterSummary? = null,
  val transcriptionDiagnostics: TranscriptionDiagnostics? = null,
) {
  init {
    require(kinkoScoreTiming == null || kinkoScoreTiming.noteTimings.size == notes.size) {
      "Source score timing must provide one timing per song event"
    }
  }

  fun noteStartInSixteenths(index: Int): Double =
    kinkoScoreTiming
      ?.noteTimings
      ?.get(index)
      ?.onsetInSixteenths
      ?.toDouble()
      ?: notes.take(index).sumOf { it.noteDuration.toDouble() }

  fun noteDurationInSixteenths(index: Int): Double =
    kinkoScoreTiming
      ?.noteTimings
      ?.get(index)
      ?.durationInSixteenths
      ?.toDouble()
      ?: notes[index].noteDuration.toDouble()

  fun audibleNoteDurationInSixteenths(index: Int): Double {
    val duration = noteDurationInSixteenths(index)
    val note = notes[index]
    val breathMark = notes.getOrNull(index + 1)
    val followingNote = notes.getOrNull(index + 2)
    val hasNextPlayableNote =
      followingNote != null && followingNote.note != ShakuhachiNote.REST && followingNote.note != ShakuhachiNote.PHRASE_END
    val playable = note.note != ShakuhachiNote.REST && note.note != ShakuhachiNote.PHRASE_END
    val markedBreathBeforePlayableNote = breathMark?.breathPause == true && hasNextPlayableNote
    return if (playable && markedBreathBeforePlayableNote && duration > BREATH_CUTOFF_IN_SIXTEENTHS) {
      duration - BREATH_CUTOFF_IN_SIXTEENTHS
    } else {
      duration
    }
  }

  fun kinkoBeatPointsForNote(index: Int): List<KinkoBeatPoint> = kinkoScoreTiming?.beatPointsForNote(index).orEmpty()

  fun durationMsAt(
    startInSixteenths: Double,
    durationInSixteenths: Double,
    fallbackBpm: Float,
    measuredDurationMs: Long? = null,
  ): Long {
    val sourceTempoBpm = initialTempoBpm ?: fallbackBpm
    if (measuredDurationMs != null && tempoChanges.isEmpty()) {
      return (measuredDurationMs * sourceTempoBpm.toDouble() / fallbackBpm.toDouble()).toLong()
    }
    val practiceTempoScale = fallbackBpm.toDouble() / sourceTempoBpm.toDouble()
    val end = startInSixteenths + durationInSixteenths
    var position = startInSixteenths
    var elapsedMs = 0.0
    while (position < end) {
      val sourceBpm =
        tempoChanges.lastOrNull { it.positionInSixteenths <= position }?.beatsPerMinute ?: sourceTempoBpm
      val bpm = sourceBpm.toDouble() * practiceTempoScale
      val nextChange = tempoChanges.firstOrNull { it.positionInSixteenths > position }?.positionInSixteenths ?: end
      val segmentEnd = minOf(end, nextChange)
      elapsedMs += (segmentEnd - position) * 15_000.0 / bpm
      position = segmentEnd
    }
    return elapsedMs.toLong()
  }

  fun timeSignatureAt(positionInSixteenths: Double): TimeSignature =
    timeSignatureChanges.lastOrNull { it.positionInSixteenths <= positionInSixteenths }?.timeSignature ?: timeSignature
}

fun ShakuhachiSong.matchesSearchQuery(query: String): Boolean {
  if (query.isBlank()) return true
  val normalizedQuery = query.trim().lowercase()
  return listOfNotNull(title, japaneseTitle, artist, catalog, school, century)
    .any { value -> normalizedQuery in value.lowercase() }
}
