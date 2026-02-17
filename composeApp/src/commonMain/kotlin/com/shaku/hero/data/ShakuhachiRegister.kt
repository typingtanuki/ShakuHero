package com.shaku.hero.data

enum class ShakuhachiRegister(val label: String, val registerShift: Int) {
    OTSU("乙", 0),
    KAN("甲", 12),
    DAI_KAN("大甲", 19),
    ;

    companion object {
        val allRegisters: List<ShakuhachiRegister> = values().toList()
    }
}
