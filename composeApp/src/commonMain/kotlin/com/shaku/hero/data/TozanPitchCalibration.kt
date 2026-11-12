package com.shaku.hero.data

import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlinx.serialization.Serializable
import kotlin.math.ln
import kotlin.math.pow

@Serializable
enum class TozanPitchModifier {
  STANDARD,
  MERI,
  DAI_MERI,
  KARI,
}

@Serializable
data class TozanPitchCalibrationKey(
  val baseNote: ShakuhachiNote,
  val modifier: TozanPitchModifier,
  val register: ShakuhachiRegister,
)

@Serializable
data class TozanPitchCalibrationEntry(
  val key: TozanPitchCalibrationKey,
  val centerCents: Float,
  val minimumCents: Float,
  val maximumCents: Float,
)

@Serializable
data class TozanPitchCalibration(
  val entries: List<TozanPitchCalibrationEntry> = emptyList(),
) {
  fun entryFor(key: TozanPitchCalibrationKey): TozanPitchCalibrationEntry? = entries.find { it.key == key }

  fun withEntry(entry: TozanPitchCalibrationEntry): TozanPitchCalibration =
    copy(entries = entries.filterNot { it.key == entry.key } + entry)

  fun withoutEntry(key: TozanPitchCalibrationKey): TozanPitchCalibration = copy(entries = entries.filterNot { it.key == key })

  fun isValid(): Boolean =
    entries.all { entry ->
      entry.key.baseNote in BASE_NOTES &&
        entry.centerCents.isFinite() &&
        entry.minimumCents.isFinite() &&
        entry.maximumCents.isFinite() &&
        entry.minimumCents <= entry.centerCents &&
        entry.centerCents <= entry.maximumCents &&
        entry.minimumCents >= MIN_CALIBRATED_CENTS &&
        entry.maximumCents <= MAX_CALIBRATED_CENTS
    } &&
      entries.map { it.key }.distinct().size == entries.size

  fun targetFor(
    note: ShakuhachiNoteWithRegister,
    length: ShakuhachiLength,
    customRange: CustomPitchRange? = null,
  ): TozanPitchTarget? {
    val baseNote = note.note.unmodifiedBaseNote()
    val baseFrequency =
      ShakuhachiPitchDatabase
        .getPitches(length, note.register, customRange)
        .find { it.note == baseNote }
        ?.frequency ?: return null
    return targetFor(note, baseFrequency)
  }

  fun targetFor(
    note: ShakuhachiNoteWithRegister,
    baseFrequency: Float,
  ): TozanPitchTarget? {
    val modifier = note.tozanPitchModifier()
    val key = TozanPitchCalibrationKey(note.note.unmodifiedBaseNote(), modifier, note.register)
    val calibration = entryFor(key)
    if (modifier != TozanPitchModifier.STANDARD && calibration == null) return null

    val centerCents = calibration?.centerCents ?: 0f
    val centerFrequency = frequencyAtCents(baseFrequency, centerCents)
    return TozanPitchTarget(
      centerFrequency = centerFrequency,
      minimumFrequency = calibration?.let { frequencyAtCents(baseFrequency, it.minimumCents) },
      maximumFrequency = calibration?.let { frequencyAtCents(baseFrequency, it.maximumCents) },
    )
  }

  companion object {
    private val BASE_NOTES =
      setOf(
        ShakuhachiNote.RO,
        ShakuhachiNote.TSU,
        ShakuhachiNote.RE,
        ShakuhachiNote.CHI,
        ShakuhachiNote.RI,
        ShakuhachiNote.HI,
      )
    private const val MIN_CALIBRATED_CENTS = -600f
    private const val MAX_CALIBRATED_CENTS = 600f

    fun capture(
      key: TozanPitchCalibrationKey,
      baseFrequency: Float,
      frequencies: List<Float>,
    ): TozanPitchCalibrationEntry {
      require(key.baseNote in BASE_NOTES)
      require(baseFrequency.isFinite() && baseFrequency > 0f)
      require(frequencies.size >= 2 && frequencies.all { it.isFinite() && it > 0f })

      val offsets = frequencies.map { centsDifference(it, baseFrequency) }
      val sortedOffsets = offsets.sorted()
      val centerCents = centsDifference(frequencies.average().toFloat(), baseFrequency)
      val entry =
        TozanPitchCalibrationEntry(
          key = key,
          centerCents = centerCents,
          minimumCents = sortedOffsets.first(),
          maximumCents = sortedOffsets.last(),
        )
      require(TozanPitchCalibration(listOf(entry)).isValid())
      return entry
    }

    private fun frequencyAtCents(
      baseFrequency: Float,
      cents: Float,
    ): Float = (baseFrequency * 2.0.pow(cents / 1200.0)).toFloat()

    private fun centsDifference(
      frequency: Float,
      referenceFrequency: Float,
    ): Float = (1200.0 * ln(frequency / referenceFrequency) / ln(2.0)).toFloat()
  }
}

data class NotePitchTarget(
  val frequency: Float,
  val acceptedFrequencyRange: ClosedFloatingPointRange<Float>?,
)

data class TozanPitchTarget(
  val centerFrequency: Float,
  val minimumFrequency: Float?,
  val maximumFrequency: Float?,
) {
  fun frequencyRange(): ClosedFloatingPointRange<Float>? =
    if (minimumFrequency != null && maximumFrequency != null) minimumFrequency..maximumFrequency else null
}

fun ShakuhachiPitchDatabase.resolvePitchTarget(
  note: ShakuhachiNoteWithRegister,
  length: ShakuhachiLength,
  customRange: CustomPitchRange?,
  calibration: TozanPitchCalibration,
  kskCalibration: KskPitchCalibration = KskPitchCalibration(),
  useKskTargets: Boolean = false,
  instrumentCalibration: InstrumentPitchCalibration = InstrumentPitchCalibration.EMPTY,
  includeKskU: Boolean = useKskTargets,
): NotePitchTarget? {
  val pitchNote = note.note.unmodifiedBaseNote()
  val pitch =
    getPitches(length, note.register, customRange, includeKskSpecificNotes = includeKskU)
      .find { it.note == pitchNote } ?: return null
  val interval = note.note.intervalFromRo - pitchNote.intervalFromRo
  val fallbackFrequency = (pitch.frequency * 2.0.pow(interval / 12.0)).toFloat()
  val instrumentTarget = instrumentCalibration.targetFor(note.note, length, note.register, fallbackFrequency)
  if (instrumentTarget != null) return instrumentTarget
  if (useKskTargets && (note.note == ShakuhachiNote.TSU_M || note.note == ShakuhachiNote.KSK_U)) {
    val kskFallbackFrequency = fallbackFrequency
    val key = KskPitchCalibrationKey(note.note, note.register)
    return kskCalibration.targetFor(key, kskFallbackFrequency) ?: NotePitchTarget(kskFallbackFrequency, null)
  }
  val target = calibration.targetFor(note, pitch.frequency)
  if (target != null) return NotePitchTarget(target.centerFrequency, target.frequencyRange())
  if (note.kari) return null

  return NotePitchTarget(fallbackFrequency, null)
}

fun ShakuhachiNote.unmodifiedBaseNote(): ShakuhachiNote =
  when (this) {
    ShakuhachiNote.RO_M -> ShakuhachiNote.RO
    ShakuhachiNote.TSU_M, ShakuhachiNote.TSU_DM -> ShakuhachiNote.TSU
    ShakuhachiNote.RE_M -> ShakuhachiNote.RE
    ShakuhachiNote.CHI_M -> ShakuhachiNote.CHI
    ShakuhachiNote.RI_M, ShakuhachiNote.RI_DM -> ShakuhachiNote.RI
    ShakuhachiNote.HI_M -> ShakuhachiNote.HI
    else -> this
  }

fun ShakuhachiNoteWithRegister.requiresTozanCalibration(): Boolean =
  note != ShakuhachiNote.REST &&
    note != ShakuhachiNote.PHRASE_END &&
    tozanPitchModifier() != TozanPitchModifier.STANDARD

fun ShakuhachiNoteWithRegister.tozanPitchModifier(): TozanPitchModifier =
  when {
    kari -> TozanPitchModifier.KARI
    note.meriLevel == MeriLevel.DAI_MERI -> TozanPitchModifier.DAI_MERI
    note.meriLevel == MeriLevel.MERI -> TozanPitchModifier.MERI
    else -> TozanPitchModifier.STANDARD
  }
