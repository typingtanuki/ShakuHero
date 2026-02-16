package com.shaku.hero.data

/**
 * Shakuhachi note names
 */
enum class ShakuhachiNote(val displayName: String, val shortName: String) {
    RO("Ro", "Ro"),
    RO_M("Ro (Meri)", "Ro M"),
    TSU("Tsu", "Tsu"),
    TSU_M("Tsu (Meri)", "Tsu M"),
    TSU_DM("Tsu (Dai Meri)", "Tsu DM"),
    RE("Re", "Re"),
    RE_M("Re (Meri)", "Re M"),
    CHI("Chi", "Chi"),
    CHI_M("Chi (Meri)", "Chi M"),
    RI("Ri", "Ri"),
    RI_M("Ri (Meri)", "Ri M"),
    RI_DM("Ri (Dai Meri)", "Ri DM"),
    RO_PRIME("Ro'", "Ro'"),
    RO_PRIME_M("Ro' (Meri)", "Ro' M"),
    ;

    companion object {
        val allNotes: List<ShakuhachiNote> = values().toList()
    }
}
