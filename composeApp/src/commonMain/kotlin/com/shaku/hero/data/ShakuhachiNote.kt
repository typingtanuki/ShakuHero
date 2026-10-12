package com.shaku.hero.data

import kotlinx.serialization.Serializable

fun holeStatesFromString(pattern: String): List<HoleState> =
  pattern.map {
    when (it) {
      '*' -> HoleState.CLOSED
      'O' -> HoleState.OPEN
      '/' -> HoleState.PARTIALLY_CLOSED
      else -> throw IllegalArgumentException("Invalid hole state char: $it")
    }
  }

@Serializable
enum class MeriLevel {
  NONE,
  MERI,
  DAI_MERI,
}

@Serializable
enum class ShakuhachiNote(
  val intervalFromRo: Int,
  val holeStates: List<HoleState>,
  val holeCount: Int,
  val meriLevel: MeriLevel,
) {
  RO(
    0,
    holeStatesFromString("*****"),
    0,
    MeriLevel.NONE,
  ),
  RO_M(
    -1,
    holeStatesFromString("****/"),
    0,
    MeriLevel.MERI,
  ),
  TSU(
    3,
    holeStatesFromString("****O"),
    1,
    MeriLevel.NONE,
  ),
  TSU_M(
    2,
    holeStatesFromString("***/O"),
    1,
    MeriLevel.MERI,
  ),
  TSU_DM(
    1,
    holeStatesFromString("**//O"),
    1,
    MeriLevel.DAI_MERI,
  ),
  RE(
    5,
    holeStatesFromString("***OO"),
    2,
    MeriLevel.NONE,
  ),
  RE_M(
    4,
    holeStatesFromString("***/O"),
    2,
    MeriLevel.MERI,
  ),
  CHI(
    7,
    holeStatesFromString("**OOO"),
    3,
    MeriLevel.NONE,
  ),
  CHI_M(
    6,
    holeStatesFromString("**/OO"),
    3,
    MeriLevel.MERI,
  ),
  RI(
    10,
    holeStatesFromString("*OOOO"),
    4,
    MeriLevel.NONE,
  ),
  RI_M(
    9,
    holeStatesFromString("*/OOO"),
    4,
    MeriLevel.MERI,
  ),
  RI_DM(
    8,
    holeStatesFromString("//OOO"),
    4,
    MeriLevel.DAI_MERI,
  ),
  HI(
    12,
    holeStatesFromString("OOO**"),
    5,
    MeriLevel.NONE,
  ),
  HI_M(
    11,
    holeStatesFromString("OOO*/"),
    5,
    MeriLevel.MERI,
  ),
  REST(
    -1000,
    holeStatesFromString("OOOOO"),
    0,
    MeriLevel.NONE,
  ),
  PHRASE_END(
    -2000,
    holeStatesFromString("OOOOO"),
    0,
    MeriLevel.NONE,
  ),
  ;

  companion object {
    val allNotes: List<ShakuhachiNote> = entries
  }

  fun isDaiMeri(): Boolean = meriLevel == MeriLevel.DAI_MERI

  fun isMeri(): Boolean = meriLevel == MeriLevel.MERI || meriLevel == MeriLevel.DAI_MERI

  fun pitchOffsetCents(): Int = if (this == TSU_M) -125 else 0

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
      REST -> REST
      PHRASE_END -> PHRASE_END
    }
}
