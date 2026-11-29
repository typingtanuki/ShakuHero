package com.shaku.hero.data

/**
 * Data class representing MIDI file structure
 */
data class MidiData(
  val tracks: List<MidiTrack>,
  val songName: String? = null,
  val contentFingerprint: String? = null,
) {
  /**
   * Get all notes from all tracks
   */
  val notes: List<MidiNote>
    get() = tracks.flatMap { it.notes }
}
