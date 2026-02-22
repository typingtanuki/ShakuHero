package com.shaku.hero.data

/**
 * Enum representing standard shakuhachi lengths (in shaku units)
 */
enum class ShakuhachiLength(val value: Float) {
    L_1_3(1.3f), // G4
    L_1_4(1.4f), // F#4
    L_1_5(1.5f), // F4
    L_1_6(1.6f), // E4
    L_1_7(1.7f), // Eb4
    L_1_8(1.8f), // D4
    L_1_9(1.9f), // C#4
    L_2_0(2.0f), // C4
    L_2_1(2.1f), // B3
    L_2_3(2.3f), // Bb3
    L_2_4(2.4f), // A3
    L_2_6(2.6f), // G#3
    L_2_8(2.8f), // G3
    ;

    companion object {
        val allLengths: List<ShakuhachiLength> = values().toList()
    }

    fun cm(): Float {
        return shakuToCm(value);
    }
}

fun shakuToCm(shakuLength: Float): Float {
    return shakuLength * 30.303f;
}
