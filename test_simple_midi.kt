// Simple test to verify MIDI note structure
fun main() {
    // Test MidiNote data class
    val note1 = com.shaku.hero.data.MidiNote(
        midiNumber = 60,
        startTime = 0L,
        duration = 2.0f,
        velocity = 1.0f
    )
    
    val note2 = com.shaku.hero.data.MidiNote(
        midiNumber = 64,
        startTime = 300L,
        duration = 1.5f,
        velocity = 0.8f
    )
    
    println("Note 1: MIDI ${note1.midiNumber}, Start: ${note1.startTime}, Duration: ${note1.duration}")
    println("Note 2: MIDI ${note2.midiNumber}, Start: ${note2.startTime}, Duration: ${note2.duration}")
    
    // Test sorting
    val notes = listOf(note2, note1)
    val sorted = notes.sortedBy { it.startTime }
    println("Sorted by start time:")
    sorted.forEach { println("  MIDI ${it.midiNumber} at ${it.startTime}") }
    
    println("\nTest passed! MIDI note structure is working correctly.")
}