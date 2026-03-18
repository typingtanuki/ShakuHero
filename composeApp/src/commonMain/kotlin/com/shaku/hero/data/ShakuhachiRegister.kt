package com.shaku.hero.data

enum class ShakuhachiRegister(
  val label: String,
  val englishLabel: String,
  val numericLabel: String,
  val registerShift: Int,
) {
  OTSU("乙", "Ot", "1", 0),
  KAN("甲", "Ka", "2", 12),
  DAI_KAN("大甲", "DK", "3", 19),
  ;

  companion object {
    val allRegisters: List<ShakuhachiRegister> = entries
  }
}
