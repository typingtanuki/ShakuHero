package com.shaku.hero.data

import kotlinx.serialization.Serializable
import kotlin.math.ln
import kotlin.math.pow

@Serializable
data class InstrumentPitchCalibrationKey(
  val note: ShakuhachiNote,
  val length: ShakuhachiLength,
  val register: ShakuhachiRegister,
) {
  fun isSupported(): Boolean =
    note != ShakuhachiNote.REST &&
      note != ShakuhachiNote.PHRASE_END &&
      (note != ShakuhachiNote.KSK_U || register == ShakuhachiRegister.OTSU)
}

@Serializable
data class InstrumentPitchCalibrationEntry(
  val key: InstrumentPitchCalibrationKey,
  val centerCents: Float,
  val minimumCents: Float,
  val maximumCents: Float,
)

@Serializable
data class InstrumentPitchCalibration(
  val entries: List<InstrumentPitchCalibrationEntry> = emptyList(),
) {
  fun entryFor(key: InstrumentPitchCalibrationKey): InstrumentPitchCalibrationEntry? = entries.find { it.key == key }

  fun entryFor(
    note: ShakuhachiNote,
    length: ShakuhachiLength,
    register: ShakuhachiRegister,
  ): InstrumentPitchCalibrationEntry? = entries.find { it.key.note == note && it.key.length == length && it.key.register == register }

  fun withEntry(entry: InstrumentPitchCalibrationEntry): InstrumentPitchCalibration =
    copy(
      entries = entries.filterNot { it.key == entry.key } + entry,
    )

  fun withoutEntry(key: InstrumentPitchCalibrationKey): InstrumentPitchCalibration = copy(entries = entries.filterNot { it.key == key })

  fun isValid(): Boolean =
    entries.all { entry ->
      entry.key.isSupported() &&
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
    key: InstrumentPitchCalibrationKey,
    fallbackFrequency: Float,
  ): NotePitchTarget? = targetFor(key.note, key.length, key.register, fallbackFrequency)

  fun targetFor(
    note: ShakuhachiNote,
    length: ShakuhachiLength,
    register: ShakuhachiRegister,
    fallbackFrequency: Float,
  ): NotePitchTarget? {
    if (!fallbackFrequency.isFinite() || fallbackFrequency <= 0f) return null
    val entry = entryFor(note, length, register) ?: return null
    val center = frequencyAtCents(fallbackFrequency, entry.centerCents)
    val minimum = frequencyAtCents(fallbackFrequency, entry.minimumCents)
    val maximum = frequencyAtCents(fallbackFrequency, entry.maximumCents)
    return NotePitchTarget(center, minimum..maximum)
  }

  fun targetFrequencyFor(
    note: ShakuhachiNote,
    length: ShakuhachiLength,
    register: ShakuhachiRegister,
    fallbackFrequency: Float,
  ): Float? {
    if (!fallbackFrequency.isFinite() || fallbackFrequency <= 0f) return null
    val entry = entryFor(note, length, register) ?: return null
    return frequencyAtCents(fallbackFrequency, entry.centerCents)
  }

  companion object {
    val EMPTY = InstrumentPitchCalibration()
    private const val MIN_CENTS = -600f
    private const val MAX_CENTS = 600f

    fun capture(
      key: InstrumentPitchCalibrationKey,
      fallbackFrequency: Float,
      frequencies: List<Float>,
    ): InstrumentPitchCalibrationEntry {
      require(key.isSupported())
      require(fallbackFrequency.isFinite() && fallbackFrequency > 0f)
      require(frequencies.size >= 2 && frequencies.all { it.isFinite() && it > 0f })
      val offsets = frequencies.map { centsDifference(it, fallbackFrequency) }.sorted()
      val centerCents = centsDifference(frequencies.average().toFloat(), fallbackFrequency)
      val entry = InstrumentPitchCalibrationEntry(key, centerCents, offsets.first(), offsets.last())
      require(InstrumentPitchCalibration(listOf(entry)).isValid())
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
