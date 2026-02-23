import com.shaku.hero.data.MidiShakuConverter
import com.shaku.hero.data.MidiNote

fun main() {
    println("Testing MIDI to Shakuhachi conversion with reference note 50 (D4)...")
    
    // Test case 1: Notes around the reference (MIDI 50 = D4, RO)
    val notes1 = listOf(
        MidiNote(midiNumber = 50, startTime = 0L, duration = 2.0f),   // Should be RO
        MidiNote(midiNumber = 53, startTime = 100L, duration = 2.0f),  // Should be TSU
        MidiNote(midiNumber = 55, startTime = 200L, duration = 2.0f),  // Should be RE
    )
    
    val result1 = MidiShakuConverter.convertMidiToShakuhachiNotes(notes1)
    println("\nTest 1 - Notes around reference (50-55):")
    result1.forEach { note ->
        println("  MIDI ${note.note.label} in ${note.register.label}")
    }
    
    // Test case 2: Higher notes that were previously mapping to DAI_KAN
    val notes2 = listOf(
        MidiNote(midiNumber = 60, startTime = 0L, duration = 2.0f),   // Should be RI (KAN)
        MidiNote(midiNumber = 65, startTime = 100L, duration = 2.0f),  // Should be HI (KAN)
    )
    
    val result2 = MidiShakuConverter.convertMidiToShakuhachiNotes(notes2)
    println("\nTest 2 - Higher notes (60-65):")
    result2.forEach { note ->
        println("  MIDI ${note.note.label} in ${note.register.label}")
    }
    
    // Test case 3: Very high notes that should map to DAI_KAN
    val notes3 = listOf(
        MidiNote(midiNumber = 72, startTime = 0L, duration = 2.0f),   // Should be RO (DAI_KAN)
        MidiNote(midiNumber = 84, startTime = 100L, duration = 2.0f),  // Should be HI (DAI_KAN)
    )
    
    val result3 = MidiShakuConverter.convertMidiToShakuhachiNotes(notes3)
    println("\nTest 3 - Very high notes (72-84) - should map to DAI_KAN:")
    result3.forEach { note ->
        println("  MIDI ${note.note.label} in ${note.register.label}")
    }
    
    // Verify that we're not getting all DAI_KAN
    val daiKanCount = result1.count { it.register.label == "大甲" } +
                      result2.count { it.register.label == "大甲" }
    println("\nSummary:")
    println("  Notes in OTSU: ${result1.count { it.register.label == "乙" } + result2.count { it.register.label == "乙" }}")
    println("  Notes in KAN: ${result1.count { it.register.label == "甲" } + result2.count { it.register.label == "甲" }}")
    println("  Notes in DAI_KAN (should be minimal): $daiKanCount")
    
    if (daiKanCount == 0) {
        println("\n✓ SUCCESS: No notes incorrectly mapped to DAI_KAN!")
    } else {
        println("\n⚠ WARNING: $daiKanCount notes in DAI_KAN - this may be correct for very high notes")
    }
}