package com.shaku.hero.data

import kotlinx.serialization.Serializable

@Serializable
enum class ShakuhachiRegister(
  val registerShift: Int,
) {
  OTSU(0),
  KAN(12),
  DAI_KAN(19),
  ;

  companion object {
    val allRegisters: List<ShakuhachiRegister> = entries
  }
}
