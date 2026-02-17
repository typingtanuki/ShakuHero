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
        2,
        holeStatesFromString("****O"),
    ),
    TSU_M(
        "ツメ",
        1,
        holeStatesFromString("***/O"),
    ),
    TSU_DM(
        "ツ大メ",
        0,
        holeStatesFromString("**//O"),
    ),
    RE(
        "レ",
        4,
        holeStatesFromString("***OO"),
    ),
    RE_M(
        "レメ",
        3,
        holeStatesFromString("***/O"),
    ),
    CHI(
        "チ",
        5,
        holeStatesFromString("**OOO"),
    ),
    CHI_M(
        "チメ",
        4,
        holeStatesFromString("**/OO"),
    ),
    RI(
        "リ",
        7,
        holeStatesFromString("*OOOO"),
    ),
    RI_M(
        "リメ",
        6,
        holeStatesFromString("*/OOO"),
    ),
    RI_DM(
        "リ大メ",
        5,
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
}
