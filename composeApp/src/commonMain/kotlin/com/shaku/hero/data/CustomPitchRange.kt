package com.shaku.hero.data

import com.shaku.hero.data.notation.ToneMapping
import kotlinx.serialization.Serializable
import kotlin.math.pow

/** Calibrated low/high frequencies for Otsu and Kan registers. */
@Serializable
data class CustomPitchRange(
  val otsuLow: Float,
  val otsuHigh: Float,
  val kanLow: Float,
  val kanHigh: Float,
) {
  fun frequency(
    note: ShakuhachiNote,
    register: ShakuhachiRegister,
    toneMapping: ToneMapping = ToneMapping.KINKO,
  ): Float {
    val low: Float
    val high: Float
    if (register == ShakuhachiRegister.KAN) {
      low = kanLow
      high = kanHigh
    } else {
      low = otsuLow
      high = otsuHigh
    }
    val mappedNote = toneMapping.mapNote(note)
    val pitchOffset = if (toneMapping == ToneMapping.KINKO) mappedNote.pitchOffsetCents() / 100f else 0f
    val normalized = ((mappedNote.intervalFromRo + pitchOffset) / 12f).coerceIn(0f, 1f)
    return low * (high / low).pow(normalized)
  }

  fun isValid(): Boolean =
    listOf(otsuLow, otsuHigh, kanLow, kanHigh).all { it.isFinite() && it > 0f } &&
      otsuHigh > otsuLow &&
      kanHigh > kanLow
}
