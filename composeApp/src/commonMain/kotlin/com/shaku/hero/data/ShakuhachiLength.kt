package com.shaku.hero.data

/**
 * Shakuhachi length options
 */
enum class ShakuhachiLength(val value: Float) {
    L_1_3(1.3f),
    L_1_4(1.4f),
    L_1_5(1.5f),
    L_1_6(1.6f),
    L_1_7(1.7f),
    L_1_8(1.8f),
    L_1_9(1.9f),
    L_2_0(2.0f),
    L_2_1(2.1f),
    L_2_3(2.3f),
    L_2_4(2.4f),
    L_2_6(2.6f),
    L_2_8(2.8f),
    ;

    companion object {
        fun fromValue(value: Float): ShakuhachiLength? {
            return values().find { it.value == value }
        }

        val allLengths: List<ShakuhachiLength> = values().toList()
    }
}
