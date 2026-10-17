package com.shaku.hero.data

import kotlinx.serialization.Serializable
import kotlin.math.ln
import kotlin.math.pow

@Serializable
data class KskPitchCalibrationKey(
  val note: ShakuhachiNote,
  val register: ShakuhachiRegister,
)

@Serializable
data class KskPitchCalibrationEntry(
  val key: KskPitchCalibrationKey,
  val centerCents: Float,
  val minimumCents: Float,
  val maximumCents: Float,
)

@Serializable
data class KskPitchCalibration(
  val entries: List<KskPitchCalibrationEntry> = emptyList(),
) {
  fun entryFor(key: KskPitchCalibrationKey): KskPitchCalibrationEntry? = entries.find { it.key == key }

  fun withEntry(entry: KskPitchCalibrationEntry): KskPitchCalibration = copy(entries = entries.filterNot { it.key == entry.key } + entry)

  fun withoutEntry(key: KskPitchCalibrationKey): KskPitchCalibration = copy(entries = entries.filterNot { it.key == key })

  fun isValid(): Boolean =
    entries.all { entry ->
      entry.key.note in CALIBRATED_NOTES &&
        (entry.key.note != ShakuhachiNote.KSK_U || entry.key.register == ShakuhachiRegister.OTSU) &&
        entry.centerCents.isFinite() &&
        entry.minimumCents.isFinite() &&
        entry.maximumCents.isFinite() &&
        entry.minimumCents <= entry.centerCents &&
        entry.centerCents <= entry.maximumCents &&
        entry.minimumCents >= MIN_CENTS &&
        entry.maximumCents <= MAX_CENTS
    } &&
      entries.map { it.key }.distinct().size == entries.size

  fun targetFor(
    key: KskPitchCalibrationKey,
    fallbackFrequency: Float,
  ): NotePitchTarget? {
    val entry = entryFor(key) ?: return null
    return NotePitchTarget(
      frequencyAtCents(fallbackFrequency, entry.centerCents),
      frequencyAtCents(fallbackFrequency, entry.minimumCents)..frequencyAtCents(fallbackFrequency, entry.maximumCents),
    )
  }

  companion object {
    private val CALIBRATED_NOTES = setOf(ShakuhachiNote.TSU_M, ShakuhachiNote.KSK_U)
    private const val MIN_CENTS = -600f
    private const val MAX_CENTS = 600f

    fun capture(
      key: KskPitchCalibrationKey,
      fallbackFrequency: Float,
      frequencies: List<Float>,
    ): KskPitchCalibrationEntry {
      require(key.note in CALIBRATED_NOTES)
      require(key.note != ShakuhachiNote.KSK_U || key.register == ShakuhachiRegister.OTSU)
      require(fallbackFrequency.isFinite() && fallbackFrequency > 0f)
      require(frequencies.size >= 2 && frequencies.all { it.isFinite() && it > 0f })
      val offsets = frequencies.map { centsDifference(it, fallbackFrequency) }.sorted()
      val centerCents = centsDifference(frequencies.average().toFloat(), fallbackFrequency)
      val entry = KskPitchCalibrationEntry(key, centerCents, offsets.first(), offsets.last())
      require(KskPitchCalibration(listOf(entry)).isValid())
      return entry
    }

    private fun frequencyAtCents(
      frequency: Float,
      cents: Float,
    ): Float = (frequency * 2.0.pow(cents / 1200.0)).toFloat()

    private fun centsDifference(
      frequency: Float,
      reference: Float,
    ): Float = (1200.0 * ln(frequency / reference) / ln(2.0)).toFloat()
  }
}
