import com.shaku.hero.data.MidiParser
import kotlinx.coroutines.runBlocking

fun main() = runBlocking {
    try {
        val songs = MidiParser.loadMidiSongs()
        println("Successfully loaded ${songs.size} MIDI songs:")
        songs.forEach { song ->
            println("- ${song.title} (${song.id})")
        }
    } catch (e: Exception) {
        println("Error loading MIDI songs: ${e.message}")
        e.printStackTrace()
    }
}