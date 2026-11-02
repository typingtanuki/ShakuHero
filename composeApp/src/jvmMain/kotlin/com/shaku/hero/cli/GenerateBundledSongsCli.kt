package com.shaku.hero.cli

import com.shaku.hero.data.JvmMidiResourceReader
import com.shaku.hero.data.MidiParser
import com.shaku.hero.data.MidiShakuConverter
import com.shaku.hero.data.applyBundledSongMetadata
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

object GenerateBundledSongsCli {
  @JvmStatic
  fun main(args: Array<String>) {
    require(args.size == 2) { "Expected output path and song metadata CSV path" }
    val midiParser = MidiParser(JvmMidiResourceReader())
    midiParser.getMidiFilesFromResources().forEach { file ->
      midiParser.parseMidiFile("$file.mid", rejectUnsupportedFeatures = true)
    }
    val songs =
      applyBundledSongMetadata(
        MidiShakuConverter(midiParser).loadMidiSongsFromMidi(),
        File(args[1]),
      )
    require(songs.isNotEmpty()) { "No bundled MIDI songs were converted" }
    val output = File(args[0])
    output.parentFile.mkdirs()
    output.writeText(Json.encodeToString(songs))
  }
}
