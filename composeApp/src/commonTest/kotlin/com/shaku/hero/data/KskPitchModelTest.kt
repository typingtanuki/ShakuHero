package com.shaku.hero.data

import com.shaku.hero.data.notation.NotationPreset
import com.shaku.hero.data.notation.NoteGlyphSet
import com.shaku.hero.data.notation.ShakuhachiNoteNotationConverter
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class KskPitchModelTest {
  @Test
  fun kskUIsAvailableOnlyInKskNotationAndRoundTripsAsDistinctNote() {
    val kskSettings = NotationPreset.Ksk.toSettings()
    assertEquals(NoteGlyphSet.KSK_KANA, kskSettings.noteGlyphSet)
    assertEquals(NoteGlyphSet.KINKO_KANA, NotationPreset.Kinko.toSettings().noteGlyphSet)

    val parsed = SongNotationParser.parseNotation("ウ", NoteGlyphSet.KSK_KANA).second
    assertEquals(
      ShakuhachiNote.KSK_U,
      SongNotationParser
        .parseSongText("ウ", NoteGlyphSet.KSK_KANA)
        .notes
        .single()
        .note,
    )
    assertEquals(ShakuhachiNote.KSK_U, parsed.single().note)
    assertEquals("乙ウ", SongNotationParser.toNotationString(parsed, null, NoteGlyphSet.KSK_KANA))
    assertFailsWith<IllegalArgumentException> { SongNotationParser.parseNotation("ウ", NoteGlyphSet.KINKO_KANA) }
    assertFailsWith<IllegalArgumentException> { SongNotationParser.parseNotation("甲ウ", NoteGlyphSet.KSK_KANA) }
    assertFailsWith<IllegalArgumentException> {
      SongNotationParser.toNotationString(parsed, null, NoteGlyphSet.KINKO_KANA)
    }
    assertEquals("", ShakuhachiNoteNotationConverter.getLabel(ShakuhachiNote.KSK_U, NoteGlyphSet.KINKO_KANA))

    val song = ShakuhachiSong("ksk-u", "KSK U", parsed)
    assertEquals(song, SongNotationParser.parseSongText(SongNotationParser.toSongText(song, NoteGlyphSet.KSK_KANA)))
  }

  @Test
  fun kskPitchCalibrationIsSerializedAndOnlyAffectsKskTargets() {
    val note = ShakuhachiNote.KSK_U
    val register = ShakuhachiRegister.OTSU
    val key = KskPitchCalibrationKey(note, register)
    val fallback =
      assertNotNull(
        ShakuhachiPitchDatabase
          .getPitches(ShakuhachiLength.L_1_8, register, includeKskSpecificNotes = true)
          .find { it.note == note },
      ).frequency
    val measured = fallback * 2.0.pow(42.0 / 1200.0).toFloat()
    val calibration = KskPitchCalibration().withEntry(KskPitchCalibration.capture(key, fallback, listOf(measured, measured)))
    val restored = Json.decodeFromString<KskPitchCalibration>(Json.encodeToString(calibration))
    val songNote = ShakuhachiNoteWithRegister(note, register, 4)

    val kskTarget =
      assertNotNull(
        ShakuhachiPitchDatabase.resolvePitchTarget(
          songNote,
          ShakuhachiLength.L_1_8,
          null,
          TozanPitchCalibration(),
          restored,
          useKskTargets = true,
        ),
      )
    val kskFallbackTarget =
      assertNotNull(
        ShakuhachiPitchDatabase.resolvePitchTarget(
          songNote,
          ShakuhachiLength.L_1_8,
          null,
          TozanPitchCalibration(),
          KskPitchCalibration(),
          useKskTargets = true,
        ),
      )
    val regularTarget =
      ShakuhachiPitchDatabase.resolvePitchTarget(
        songNote,
        ShakuhachiLength.L_1_8,
        null,
        TozanPitchCalibration(),
        restored,
        useKskTargets = false,
      )

    assertEquals(measured, kskTarget.frequency, 0.05f)
    assertEquals(fallback, kskFallbackTarget.frequency, 0.05f)
    assertNull(regularTarget)
    assertTrue(kskTarget.acceptedFrequencyRange!!.contains(measured))
    assertFalse(ShakuhachiPitchDatabase.getPitches(ShakuhachiLength.L_1_8, register).any { it.note == note })
  }

  @Test
  fun kskTsuMeriCalibrationUsesItsOwnFallbackFrequency() {
    val length = ShakuhachiLength.L_1_8
    val register = ShakuhachiRegister.OTSU
    val note = ShakuhachiNote.TSU_M
    val baseFrequency =
      assertNotNull(ShakuhachiPitchDatabase.getPitches(length, register).find { it.note == ShakuhachiNote.TSU }).frequency
    val fallback = baseFrequency * 2.0.pow(-100.0 / 1200.0).toFloat()
    val measured = fallback * 2.0.pow(-35.0 / 1200.0).toFloat()
    val key = KskPitchCalibrationKey(note, register)
    val calibration = KskPitchCalibration().withEntry(KskPitchCalibration.capture(key, fallback, listOf(measured, measured)))
    val target =
      assertNotNull(
        ShakuhachiPitchDatabase.resolvePitchTarget(
          ShakuhachiNoteWithRegister(note, register, 4),
          length,
          null,
          TozanPitchCalibration(),
          calibration,
          useKskTargets = true,
        ),
      )

    val fallbackTarget =
      assertNotNull(
        ShakuhachiPitchDatabase.resolvePitchTarget(
          ShakuhachiNoteWithRegister(note, register, 4),
          length,
          null,
          TozanPitchCalibration(),
          KskPitchCalibration(),
          useKskTargets = true,
        ),
      )

    assertEquals(measured, target.frequency, 0.05f)
    assertEquals(fallback, fallbackTarget.frequency, 0.05f)
  }

  @Test
  fun kskCalibrationRejectsUnsupportedNotesDuplicateKeysAndExtremeOffsets() {
    val key = KskPitchCalibrationKey(ShakuhachiNote.TSU_M, ShakuhachiRegister.OTSU)
    val entry = KskPitchCalibration.capture(key, 350f, listOf(351f, 352f))
    assertTrue(KskPitchCalibration(listOf(entry)).isValid())
    assertFalse(KskPitchCalibration(listOf(entry, entry)).isValid())
    assertFailsWith<IllegalArgumentException> {
      KskPitchCalibration.capture(KskPitchCalibrationKey(ShakuhachiNote.CHI_M, ShakuhachiRegister.OTSU), 440f, listOf(440f, 440f))
    }
    assertFailsWith<IllegalArgumentException> {
      KskPitchCalibration.capture(key, 350f, listOf(350f * 2f, 350f * 2f))
    }
  }
}
