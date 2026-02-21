import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.roundToInt

fun main() {
    val A4_FREQUENCY = 440.0f
    
    // Test frequency to MIDI note conversion
    val a4Midi = (12 * log2(440.0 / 440.0) + 69).roundToInt()
    println("A4 (440Hz) -> MIDI: $a4Midi")
    
    val c4Midi = (12 * log2(261.63 / 440.0) + 69).roundToInt()
    println("C4 (261.63Hz) -> MIDI: $c4Midi")
    
    // Test MIDI note to frequency conversion
    val a4FromMidi = (A4_FREQUENCY.toDouble() * 2.0.pow((69 - 69).toDouble() / 12.0)).toFloat()
    println("MIDI 69 -> Frequency: $a4FromMidi Hz")
    
    val c4FromMidi = (A4_FREQUENCY.toDouble() * 2.0.pow((60 - 69).toDouble() / 12.0)).toFloat()
    println("MIDI 60 -> Frequency: $c4FromMidi Hz")
}
