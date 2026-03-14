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
  val englishLabel: String,
  val intervalFromRo: Int,
  val holeStates: List<HoleState>,
  val holeCount: Int,
) {
  RO(
    "ロ",
    "Ro",
    0,
    holeStatesFromString("*****"),
    0,
  ),
  RO_M(
    "ロメ",
    "RoM",
    -1,
    holeStatesFromString("****/"),
    0,
  ),
  TSU(
    "ツ",
    "Ts",
    3,
    holeStatesFromString("****O"),
    1,
  ),
  TSU_M(
    "ツメ",
    "TsM",
    2,
    holeStatesFromString("***/O"),
    1,
  ),
  TSU_DM(
    "ツ大メ",
    "TsD",
    1,
    holeStatesFromString("**//O"),
    1,
  ),
  RE(
    "レ",
    "Re",
    5,
    holeStatesFromString("***OO"),
    2,
  ),
  RE_M(
    "レメ",
    "ReM",
    4,
    holeStatesFromString("***/O"),
    2,
  ),
  CHI(
    "チ",
    "Ch",
    7,
    holeStatesFromString("**OOO"),
    3,
  ),
  CHI_M(
    "チメ",
    "ChM",
    6,
    holeStatesFromString("**/OO"),
    3,
  ),
  RI(
    "リ",
    "Ri",
    10,
    holeStatesFromString("*OOOO"),
    4,
  ),
  RI_M(
    "リメ",
    "RiM",
    9,
    holeStatesFromString("*/OOO"),
    4,
  ),
  RI_DM(
    "リ大メ",
    "RiD",
    8,
    holeStatesFromString("//OOO"),
    4,
  ),
  HI(
    "ヒ",
    "Hi",
    12,
    holeStatesFromString("OOO**"),
    5,
  ),
  HI_M(
    "ヒメ",
    "HiM",
    11,
    holeStatesFromString("OOO*/"),
    5,
  ),
  ;

  companion object {
    val allNotes: List<ShakuhachiNote> = entries
  }

  fun isDaiMeri(): Boolean = label.contains("大メ")

  fun isMeri(): Boolean = label.contains("メ")

  /**
   * Returns the note that would be used for an 'atari' (grace note/strike) for this note.
   */
  fun atariNote(): ShakuhachiNote =
    when (this) {
      RO -> TSU
      RO_M -> TSU_M
      TSU -> RE
      TSU_M -> RE_M
      TSU_DM -> RE_M // Fallback to meri if no dai-meri
      RE -> CHI
      RE_M -> CHI_M
      CHI -> TSU // CHI usually strikes TSU
      CHI_M -> TSU_M
      RI -> CHI
      RI_M -> CHI_M
      RI_DM -> CHI_M // Fallback to meri
      HI -> RI
      HI_M -> RI_M
    }
}
