package com.shaku.hero.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.swing.JFileChooser
import javax.swing.filechooser.FileNameExtensionFilter

class JvmMidiExportService : MidiExportService {
  override suspend fun saveMidi(
    title: String,
    midiBytes: ByteArray,
  ): Boolean {
    require(midiBytes.isNotEmpty()) { "MIDI file is empty." }
    val chooser =
      JFileChooser().apply {
        dialogTitle = "Export MIDI file"
        selectedFile = File("${safeMidiFileName(title)}.mid")
        fileFilter = FileNameExtensionFilter("MIDI files", "mid", "midi")
      }
    if (chooser.showSaveDialog(null) != JFileChooser.APPROVE_OPTION) return false

    val outputFile =
      chooser.selectedFile.let { file ->
        if (file.extension.equals("mid", ignoreCase = true) || file.extension.equals("midi", ignoreCase = true)) {
          file
        } else {
          File(file.parentFile, "${file.name}.mid")
        }
      }
    withContext(Dispatchers.IO) { outputFile.writeBytes(midiBytes) }
    return true
  }
}

private fun safeMidiFileName(title: String): String =
  title
    .lowercase()
    .replace(Regex("[^a-z0-9]+"), "-")
    .trim('-')
    .ifBlank { "song" }
