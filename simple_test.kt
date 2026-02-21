fun main() {
    val A4_FREQUENCY = 440.0
    
    // MIDI note 69 should be A4 (440Hz)
    val midiNote = 69
    val frequency = A4_FREQUENCY * Math.pow(2.0, (midiNote - 69).toDouble() / 12.0)
    println("MIDI $midiNote -> $frequency Hz")
    
    // MIDI note 60 should be C4
    val midiNoteC = 60
    val frequencyC = A4_FREQUENCY * Math.pow(2.0, (midiNoteC - 69).toDouble() / 12.0)
    println("MIDI $midiNoteC -> $frequencyC Hz")
}
