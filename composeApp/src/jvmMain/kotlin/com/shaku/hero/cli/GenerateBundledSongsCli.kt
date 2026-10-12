package com.shaku.hero.cli

import com.shaku.hero.data.JvmMidiResourceReader
import com.shaku.hero.data.MidiParser
import com.shaku.hero.data.MidiShakuConverter
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

object GenerateBundledSongsCli {
  @JvmStatic
  fun main(args: Array<String>) {
    require(args.size == 1) { "Expected output path" }
    val songs = MidiShakuConverter(MidiParser(JvmMidiResourceReader())).loadMidiSongsFromMidi()
    require(songs.isNotEmpty()) { "No bundled MIDI songs were converted" }
    val output = File(args.single())
    output.parentFile.mkdirs()
    output.writeText(Json.encodeToString(songs))
  }
}
