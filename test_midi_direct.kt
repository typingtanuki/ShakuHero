// Simple test to verify MIDI file reading works
import com.shaku.hero.data.MidiParser
import kotlinx.coroutines.runBlocking

fun main() = runBlocking {
    try {
        val midiFiles = MidiParser.getMidiFilesFromResources()
        println("Found ${midiFiles.size} MIDI files:")
        midiFiles.take(5).forEach { println("- $it") }
        
        // Test reading one file
        if (midiFiles.isNotEmpty()) {
            val firstFile = "${midiFiles[0]}.mid"
            println("\nTesting read of $firstFile...")
            val bytes = MidiParser.readFileAsBytes(firstFile)
            println("Successfully read ${bytes.size} bytes from $firstFile")
        }
    } catch (e: Exception) {
        println("Error: ${e.message}")
        e.printStackTrace()
    }
}