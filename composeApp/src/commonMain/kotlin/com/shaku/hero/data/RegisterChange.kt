package com.shaku.hero.data

/**
 * Result of parsing a register change in notation
 */
data class RegisterChange(
  val register: ShakuhachiRegister,
  val length: Int,
)
