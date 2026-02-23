import com.shaku.hero.data.MidiParser
import com.shaku.hero.data.MidiData

// Test the channel splitting functionality
fun main() {
    println("Testing MIDI channel splitting...")
    
    // Get available MIDI files
    val midiFiles = MidiParser.getMidiFilesFromResources()
    println("Found ${midiFiles.size} MIDI files")
    
    if (midiFiles.isNotEmpty()) {
        val firstFile = midiFiles[0]
        println("Testing with file: $firstFile")
        
        // Parse the MIDI file
        val midiData = MidiParser.parseMidiFile(firstFile)
        
        println("Original tracks count: ${midiData.tracks.size}")
        
        // Check if channels were split
        var totalChannels = 0
        midiData.tracks.forEachIndexed { index, track ->
            println("Track ${index + 1}: ${track.name} - ${track.notes.size} notes - Instrument: ${track.instrumentName}")
            
            // Count channels mentioned in track names
            if (track.name.contains("Channel")) {
                totalChannels++
            }
        }
        
        println("\nSummary:")
        println("Total tracks: ${midiData.tracks.size}")
        println("Tracks with channel info: $totalChannels")
        
        if (totalChannels > 0) {
            println("✓ SUCCESS: Channels have been split into separate tracks!")
        } else {
            println("Note: No multiple channels found in this file, or all notes are on the same channel.")
        }
    } else {
        println("No MIDI files found to test with")
    }
}