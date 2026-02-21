import kotlin.math.log2
import kotlin.math.pow

fun main() {
    val A4_FREQUENCY = 440.0f
    
    // Test A4 (midi note 69)
    val midiNote = 69
    val freq1 = (A4_FREQUENCY.toDouble() * 2.0.pow((midiNote - 69).toDouble() / 12.0)).toFloat()
    println("Method 1 - A4: $freq1 Hz")
    
    // Test C4 (midi note 60)
    val midiNoteC = 60
    val freq2 = (A4_FREQUENCY.toDouble() * 2.0.pow((midiNoteC - 69).toDouble() / 12.0)).toFloat()
    println("Method 1 - C4: $freq2 Hz")
    
    // Using Float directly
    val freq3 = (A4_FREQUENCY * 2.0.pow((midiNote - 69).toDouble() / 12.0)).toFloat()
    println("Method 2 - A4: $freq3 Hz")
}
