import com.shaku.hero.data.MidiParser
import kotlinx.coroutines.runBlocking

fun main() = runBlocking {
    try {
        val midiFiles = MidiParser.getMidiFilesFromResources()
        println("Found ${midiFiles.size} MIDI files")
        
        if (midiFiles.isNotEmpty()) {
            val firstFile = "${midiFiles[0]}.mid"
            println("\nParsing: $firstFile")
            
            val midiData = MidiParser.parseMidiFile(firstFile)
            
            if (midiData.tracks.isNotEmpty()) {
                val track = midiData.tracks[0]
                println("Track: ${track.name}")
                println("Notes found: ${track.notes.size}")
                
                val minMidi = track.notes.minBy { it.midiNumber }.midiNumber
                val maxMidi = track.notes.maxBy { it.midiNumber }.midiNumber
                println("MIDI range: $minMidi to $maxMidi")
                
                println("\nAll MIDI notes in this track:")
                track.notes.forEach { note ->
                    println("  MIDI ${note.midiNumber}")
                }
            }
        }
    } catch (e: Exception) {
        println("Error: ${e.message}")
        e.printStackTrace()
    }
}