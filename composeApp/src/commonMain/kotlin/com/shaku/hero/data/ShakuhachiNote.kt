package com.shaku.hero.data

fun holeStatesFromString(pattern: String): List<HoleState> =
    pattern.map {
        when (it) {
            '*' -> HoleState.CLOSED
            'O' -> HoleState.OPEN
            '/' -> HoleState.PARTIALLY_CLOSED
            else -> throw IllegalArgumentException("Invalid hole state char: $it")
        }
    }

enum class ShakuhachiNote(
    val label: String,
    val intervalFromRo: Int,
    val holeStates: List<HoleState>,
) {
    RO(
        "ロ",
        0,
        holeStatesFromString("*****"),
    ),
    RO_M(
        "ロメ",
        -1,
        holeStatesFromString("****/"),
    ),
    TSU(
        "ツ",
        3,
        holeStatesFromString("****O"),
    ),
    TSU_M(
        "ツメ",
        2,
        holeStatesFromString("***/O"),
    ),
    TSU_DM(
        "ツ大メ",
        1,
        holeStatesFromString("**//O"),
    ),
    RE(
        "レ",
        5,
        holeStatesFromString("***OO"),
    ),
    RE_M(
        "レメ",
        4,
        holeStatesFromString("***/O"),
    ),
    CHI(
        "チ",
        7,
        holeStatesFromString("**OOO"),
    ),
    CHI_M(
        "チメ",
        6,
        holeStatesFromString("**/OO"),
    ),
    RI(
        "リ",
        10,
        holeStatesFromString("*OOOO"),
    ),
    RI_M(
        "リメ",
        9,
        holeStatesFromString("*/OOO"),
    ),
    RI_DM(
        "リ大メ",
        8,
        holeStatesFromString("//OOO"),
    ),
    HI(
        "ヒ",
        12,
        holeStatesFromString("OOO**"),
    ),
    HI_M(
        "ヒメ",
        11,
        holeStatesFromString("OOO*/"),
    ),
    ;

    companion object {
        val allNotes: List<ShakuhachiNote> = values().toList()
    }

    fun isDaiMeri(): Boolean {
        return label.contains("大メ")
    }

    fun isMeri(): Boolean {
        return label.contains("メ")
    }
}
