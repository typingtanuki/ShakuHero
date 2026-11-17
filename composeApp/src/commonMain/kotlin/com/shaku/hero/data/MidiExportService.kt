package com.shaku.hero.data

interface MidiExportService {
  /** Returns false when the destination chooser was canceled. */
  suspend fun saveMidi(
    title: String,
    midiBytes: ByteArray,
  ): Boolean

  suspend fun exportSong(
    song: ShakuhachiSong,
    fallbackTempoBpm: Float,
  ): Boolean = saveMidi(song.title, MidiFileExporter.encode(song, fallbackTempoBpm))
}
