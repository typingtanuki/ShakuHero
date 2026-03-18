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
  val fuhouLabel: String,
  val fuhouEnglishLabel: String,
  val intervalFromRo: Int,
  val holeStates: List<HoleState>,
  val holeCount: Int,
) {
  RO(
    "ロ",
    "Ro",
    "フ",
    "Fu",
    0,
    holeStatesFromString("*****"),
    0,
  ),
  RO_M(
    "ロメ",
    "RoM",
    "フメ",
    "FuM",
    -1,
    holeStatesFromString("****/"),
    0,
  ),
  TSU(
    "ツ",
    "Ts",
    "ホ",
    "Ho",
    3,
    holeStatesFromString("****O"),
    1,
  ),
  TSU_M(
    "ツメ",
    "TsM",
    "ホメ",
    "HoM",
    2,
    holeStatesFromString("***/O"),
    1,
  ),
  TSU_DM(
    "ツ大メ",
    "TsD",
    "ホ大メ",
    "HoD",
    1,
    holeStatesFromString("**//O"),
    1,
  ),
  RE(
    "レ",
    "Re",
    "ウ",
    "U",
    5,
    holeStatesFromString("***OO"),
    2,
  ),
  RE_M(
    "レメ",
    "ReM",
    "ウメ",
    "UM",
    4,
    holeStatesFromString("***/O"),
    2,
  ),
  CHI(
    "チ",
    "Ch",
    "エ",
    "E",
    7,
    holeStatesFromString("**OOO"),
    3,
  ),
  CHI_M(
    "チメ",
    "ChM",
    "エメ",
    "EM",
    6,
    holeStatesFromString("**/OO"),
    3,
  ),
  RI(
    "リ",
    "Ri",
    "ヤ",
    "Ya",
    10,
    holeStatesFromString("*OOOO"),
    4,
  ),
  RI_M(
    "リメ",
    "RiM",
    "ヤメ",
    "YaM",
    9,
    holeStatesFromString("*/OOO"),
    4,
  ),
  RI_DM(
    "リ大メ",
    "RiD",
    "ヤ大メ",
    "YaD",
    8,
    holeStatesFromString("//OOO"),
    4,
  ),
  HI(
    "ヒ",
    "Hi",
    "イ",
    "I",
    12,
    holeStatesFromString("OOO**"),
    5,
  ),
  HI_M(
    "ヒメ",
    "HiM",
    "イメ",
    "IM",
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
