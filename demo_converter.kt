// Demonstration of NoteFrequencyConverter usage

import com.shaku.hero.data.NoteFrequencyConverter

fun main() {
    println("=== Note Frequency Converter Demo ===\n")
    
    // Example 1: Convert note to frequency
    println("1. Note to Frequency:")
    val a4Freq = NoteFrequencyConverter.noteToFrequency("A4")
    println("   A4 -> ${"%.2f".format(a4Freq)} Hz\n")
    
    // Example 2: Convert frequency to note
    println("2. Frequency to Note:")
    val note = NoteFrequencyConverter.frequencyToNote(440.0f)
    println("   440.0 Hz -> $note\n")
    
    // Example 3: MIDI conversions
    println("3. MIDI Conversions:")
    val midiNote = NoteFrequencyConverter.noteToMidiNote("C4")
    println("   C4 -> MIDI note $midiNote")
    
    val freqFromMidi = NoteFrequencyConverter.midiNoteToFrequency(60)
    println("   MIDI note 60 -> ${"%.2f".format(freqFromMidi)} Hz\n")
    
    // Example 4: Sharp and flat notes
    println("4. Sharp and Flat Notes:")
    val dSharpFreq = NoteFrequencyConverter.noteToFrequency("D#4")
    val eFlatFreq = NoteFrequencyConverter.noteToFrequency("Eb4")
    println("   D#4 -> ${"%.2f".format(dSharpFreq)} Hz")
    println("   Eb4 -> ${"%.2f".format(eFlatFreq)} Hz (same as D#4)\n")
    
    // Example 5: Notes without octave specification
    println("5. Notes Without Octave:")
    val cFreq = NoteFrequencyConverter.noteToFrequency("C")
    println("   C (no octave) -> ${"%.2f".format(cFreq)} Hz (defaults to C4)\n")
    
    // Example 6: Get all notes in an octave
    println("6. All Notes in Octave 4:")
    val notesInOctave = NoteFrequencyConverter.getNotesInOctave(4)
    for ((noteName, frequency) in notesInOctave.take(5)) {
        println("   $noteName -> ${"%.2f".format(frequency)} Hz")
    }
    println("   ... and 7 more notes\n")
}
