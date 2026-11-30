package com.shaku.hero.data

/** A MIDI melody track that was converted and ranked for import or CLI export. */
data class MidiTrackCandidate(
  val song: ShakuhachiSong,
  val instrumentPreferenceRank: Int,
  val fitScore: Int,
  val recommendationReason: String,
)

data class MidiTrackRejection(
  val trackLabel: String,
  val reason: String,
)

enum class MidiImportFailureKind {
  INVALID_FILE,
  UNSUPPORTED_FORMAT,
  NO_SUITABLE_TRACKS,
}

data class MidiImportFailure(
  val kind: MidiImportFailureKind,
  val message: String,
)

data class MidiFileImportResult(
  val candidates: List<MidiTrackCandidate>,
  val rejectedTracks: List<MidiTrackRejection> = emptyList(),
  val failure: MidiImportFailure? = null,
)
