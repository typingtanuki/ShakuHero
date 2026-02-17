package com.shaku.hero.data

/**
 * Enum representing standard shakuhachi lengths (in shaku units)
 * Each length also stores its Otsu RO frequency.
 */
enum class ShakuhachiLength(val value: Float, val otsuRoFrequency: Float) {
    L_1_3(1.3f, 392.0f), // G4
    L_1_4(1.4f, 370.0f), // F#4
    L_1_5(1.5f, 349.0f), // F4
    L_1_6(1.6f, 330.0f), // E4
    L_1_7(1.7f, 311.0f), // Eb4
    L_1_8(1.8f, 294.0f), // D4
    L_1_9(1.9f, 277.0f), // C#4
    L_2_0(2.0f, 262.0f), // C4
    L_2_1(2.1f, 247.0f), // B3
    L_2_3(2.3f, 233.0f), // Bb3
    L_2_4(2.4f, 220.0f), // A3
    L_2_6(2.6f, 208.0f), // G#3
    L_2_8(2.8f, 196.0f), // G3
    ;

    companion object {
        val allLengths: List<ShakuhachiLength> = values().toList()
    }
}
