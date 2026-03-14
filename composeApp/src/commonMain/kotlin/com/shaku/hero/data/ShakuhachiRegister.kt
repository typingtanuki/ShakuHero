package com.shaku.hero.data

enum class ShakuhachiRegister(
  val label: String,
  val englishLabel: String,
  val registerShift: Int,
) {
  OTSU("乙", "Ot", 0),
  KAN("甲", "Ka", 12),
  DAI_KAN("大甲", "DK", 19),
  ;

  companion object {
    val allRegisters: List<ShakuhachiRegister> = entries
  }
}
