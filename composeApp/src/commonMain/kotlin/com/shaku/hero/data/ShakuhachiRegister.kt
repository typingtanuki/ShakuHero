package com.shaku.hero.data

enum class ShakuhachiRegister(val displayName: String) {
    OTSU("Otsu"),
    KAN("Kan"),
    DAI_KAN("Dai Kan"),
    ;

    companion object {
        val allRegisters: List<ShakuhachiRegister> = values().toList()
    }
}
