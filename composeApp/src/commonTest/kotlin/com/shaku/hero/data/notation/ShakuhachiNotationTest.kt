package com.shaku.hero.data.notation

import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiRegister
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals

class ShakuhachiNotationTest {
  private val notation = ShakuhachiNotation(NotationPreset.Kinko.toSettings())

  @Test
  fun chikuhoDurationMarksUseFourUnitsPerBaselineAndPreserveOddLengths() {
    val chikuho = ShakuhachiNotation(NotationPreset.Chikuho.toSettings())

    assertEquals(1f, chikuhoDurationScale(4))
    assertEquals(0.5f, chikuhoDurationScale(2))
    assertEquals(0.25f, chikuhoDurationScale(1))
    assertEquals(0.75f, chikuhoDurationScale(3))
    assertEquals(1.25f, chikuhoDurationScale(5))
    assertEquals(emptyList(), chikuho.getNoteDurationMarkup(ShakuhachiNote.RO, 4, 0).ticks)
    assertEquals(listOf(TickMark(TickType.HORIZONTAL)), chikuho.getNoteDurationMarkup(ShakuhachiNote.RO, 2, 0).ticks)
    assertEquals(
      listOf(TickMark(TickType.HORIZONTAL), TickMark(TickType.HORIZONTAL)),
      chikuho.getNoteDurationMarkup(ShakuhachiNote.RO, 1, 0).ticks,
    )
    assertEquals(emptyList(), chikuho.getNoteDurationMarkup(ShakuhachiNote.RO, 3, 0).ticks)
    assertEquals(emptyList(), chikuho.getNoteDurationMarkup(ShakuhachiNote.RO, 5, 0).ticks)
  }

  @Test
  fun chikuhoMeasuredRestsShowOneCirclePerCompleteBaselineBeat() {
    val chikuho = ShakuhachiNotation(NotationPreset.Chikuho.toSettings())

    assertEquals(listOf(DotMark(DotSide.RIGHT, "〇")), chikuho.getNoteDurationMarkup(ShakuhachiNote.REST, 4, 0).dots)
    assertEquals(
      listOf(DotMark(DotSide.RIGHT, "〇"), DotMark(DotSide.RIGHT, "〇")),
      chikuho.getNoteDurationMarkup(ShakuhachiNote.REST, 8, 0).dots,
    )
    assertEquals(3, chikuho.getNoteDurationMarkup(ShakuhachiNote.REST, 12, 0).dots.size)
    assertEquals(emptyList(), chikuho.getNoteDurationMarkup(ShakuhachiNote.REST, 2, 0).dots)
    assertEquals(1, chikuho.getNoteDurationMarkup(ShakuhachiNote.REST, 2, 0).ticks.size)
    assertEquals(false, chikuho.getNoteDurationMarkup(ShakuhachiNote.REST, 8, 0).showPauseCircle)
  }

  @Test
  fun chikuhoPresetUsesItsRegisterDotsAndPersistsTheSettings() {
    val settings = NotationPreset.Chikuho.toSettings()
    val converter = RegisterGlyphConverters.forGlyphSet(RegisterGlyphSet.CHIKUHO_DOTS)

    assertEquals(RegisterGlyphSet.CHIKUHO_DOTS, settings.registerGlyphSet)
    assertEquals(true, NotationPreset.Chikuho.isSame(settings))
    assertEquals(settings, Json.decodeFromString<NotationSettings>(Json.encodeToString(settings)))
    assertEquals("", converter.getLabel(ShakuhachiRegister.OTSU))
    assertEquals("•", converter.getLabel(ShakuhachiRegister.KAN))
    assertEquals("••", converter.getLabel(ShakuhachiRegister.DAI_KAN))
    assertEquals(2, converter.patterns.size)
  }

  @Test
  fun tozanPresetUsesItsGlyphRegisterAndTimingSettings() {
    val settings = NotationPreset.Tozan.toSettings()

    assertEquals(NoteGlyphSet.TOZAN_KANA, settings.noteGlyphSet)
    assertEquals(RegisterGlyphSet.TOZAN_DOTS, settings.registerGlyphSet)
    assertEquals(TimingNotation.TOZAN_TICKS, settings.timingNotation)
    assertEquals(NoteLayout.CARD, settings.layout)
    assertEquals(NotationPresetId.TOZAN, settings.presetId)
    assertEquals(true, NotationPreset.Tozan.isSame(settings))
    assertEquals(settings, Json.decodeFromString<NotationSettings>(Json.encodeToString(settings)))
    assertEquals(true, ShakuhachiNotation(settings).useDurationCard())
    val tozanNotation = ShakuhachiNotation(settings)
    assertEquals("ハ", tozanNotation.getNoteGlyph(ShakuhachiNote.RI))
    assertEquals("ヒ", tozanNotation.getNoteGlyph(ShakuhachiNote.HI))
  }

  @Test
  fun myoanPresetUsesKanaDotsAndProportionalSpatialTiming() {
    val settings = NotationPreset.Myoan.toSettings()
    val converter = RegisterGlyphConverters.forGlyphSet(RegisterGlyphSet.MYOAN_DOTS)

    assertEquals(NoteGlyphSet.MYOAN_KANA, settings.noteGlyphSet)
    assertEquals(RegisterGlyphSet.MYOAN_DOTS, settings.registerGlyphSet)
    assertEquals(TimingNotation.MYOAN_SPATIAL, settings.timingNotation)
    assertEquals(CardSize.PROPORTIONAL, settings.cardSize)
    assertEquals(NoteLayout.CARD, settings.layout)
    assertEquals(false, ShakuhachiNotation(settings).useDurationCard())
    assertEquals(true, NotationPreset.Myoan.isSame(settings))
    assertEquals(settings, Json.decodeFromString<NotationSettings>(Json.encodeToString(settings)))
    assertEquals("•", converter.getLabel(ShakuhachiRegister.KAN))
    assertEquals("••", converter.getLabel(ShakuhachiRegister.DAI_KAN))
  }

  @Test
  fun myoanKanaUsesItsFivePrimaryNoteIdentities() {
    val expected =
      mapOf(
        ShakuhachiNote.RO to "フ",
        ShakuhachiNote.TSU to "ホ",
        ShakuhachiNote.RE to "ウ",
        ShakuhachiNote.CHI to "ハ",
        ShakuhachiNote.RI to "リ",
      )

    expected.entries.forEach { entry ->
      assertEquals(entry.value, ShakuhachiNoteNotationConverter.getLabel(entry.key, NoteGlyphSet.MYOAN_KANA))
    }
  }

  @Test
  fun myoanNumbersAreAnAlternateDisplayAndKeepGenericArabicNumbers() {
    val settings = NotationPreset.MyoanNumbers.toSettings()
    val expected =
      mapOf(
        ShakuhachiNote.RO to "一",
        ShakuhachiNote.TSU to "二",
        ShakuhachiNote.RE to "三",
        ShakuhachiNote.CHI to "四",
        ShakuhachiNote.RI to "五",
      )

    val numberPatterns = ShakuhachiNoteNotationConverter.getPatterns(NoteGlyphSet.MYOAN_NUMBERS)
    assertEquals(NoteGlyphSet.MYOAN_NUMBERS, settings.noteGlyphSet)
    assertEquals(RegisterGlyphSet.MYOAN_DOTS, settings.registerGlyphSet)
    assertEquals(NotationPreset.Myoan.toSettings().copy(noteGlyphSet = NoteGlyphSet.MYOAN_NUMBERS), settings)
    assertEquals(true, NotationPreset.MyoanNumbers.isSame(settings))
    assertEquals(settings, Json.decodeFromString<NotationSettings>(Json.encodeToString(settings)))
    expected.entries.forEach { entry ->
      assertEquals(entry.value, ShakuhachiNoteNotationConverter.getLabel(entry.key, NoteGlyphSet.MYOAN_NUMBERS))
      val parsedPattern = numberPatterns.single { it.pattern == entry.value }
      assertEquals(entry.key, parsedPattern.note)
    }
    val genericNumbers =
      mapOf(
        ShakuhachiNote.RO to "0",
        ShakuhachiNote.TSU to "1",
        ShakuhachiNote.RE to "2",
        ShakuhachiNote.CHI to "3",
        ShakuhachiNote.RI to "4",
      )
    genericNumbers.entries.forEach { entry ->
      assertEquals(entry.value, ShakuhachiNoteNotationConverter.getNoteGlyph(entry.key, NoteGlyphSet.NUMBERS))
    }
  }

  @Test
  fun tozanTimingAndRestMarkupUseFourUnitsPerBeat() {
    val tozanNotation = ShakuhachiNotation(NotationPreset.Tozan.toSettings())

    assertEquals(emptyList(), tozanNotation.getNoteDurationMarkup(ShakuhachiNote.RO, 4, 0).ticks)
    assertEquals(listOf(TickMark(TickType.VERTICAL)), tozanNotation.getNoteDurationMarkup(ShakuhachiNote.RO, 2, 0).ticks)
    assertEquals(
      listOf(TickMark(TickType.VERTICAL), TickMark(TickType.VERTICAL)),
      tozanNotation.getNoteDurationMarkup(ShakuhachiNote.RO, 1, 0).ticks,
    )
    assertEquals(
      listOf(DotMark(DotSide.RIGHT, "〇"), DotMark(DotSide.RIGHT, "〇")),
      tozanNotation.getNoteDurationMarkup(ShakuhachiNote.REST, 8, 0).dots,
    )
  }

  @Test
  fun tozanRegisterDotsAreDistinctByRegister() {
    val tozanNotation =
      ShakuhachiNotation(
        NotationPreset.Kinko.toSettings().copy(registerGlyphSet = RegisterGlyphSet.TOZAN_DOTS),
      )

    assertEquals("", tozanNotation.getRegisterLabel(ShakuhachiRegister.OTSU))
    assertEquals("•", tozanNotation.getRegisterLabel(ShakuhachiRegister.KAN))
    assertEquals("••", tozanNotation.getRegisterLabel(ShakuhachiRegister.DAI_KAN))
    assertEquals(2, RegisterGlyphConverters.forGlyphSet(RegisterGlyphSet.TOZAN_DOTS).patterns.size)
  }

  @Test
  fun kskPresetKeepsKinkoTimingWithKskSpecificGlyphsAndIdentity() {
    val kinko = NotationPreset.Kinko.toSettings()
    val ksk = NotationPreset.Ksk.toSettings()

    assertEquals(NoteGlyphSet.KSK_KANA, ksk.noteGlyphSet)
    assertEquals(kinko.timingNotation, ksk.timingNotation)
    assertEquals(kinko.registerGlyphSet, ksk.registerGlyphSet)
    assertEquals(NotationPresetId.KSK, ksk.presetId)
    assertEquals(true, NotationPreset.Ksk.isSame(ksk))
    assertEquals(false, NotationPreset.Kinko.isSame(ksk))
    assertEquals(false, NotationPreset.Ksk.isSame(kinko))
    assertEquals(ksk, Json.decodeFromString<NotationSettings>(Json.encodeToString(ksk)))
    val kskWithTozanTiming = ksk.copy(timingNotation = TimingNotation.TOZAN_TICKS)
    assertEquals(true, NotationPreset.Ksk.isSame(kskWithTozanTiming))
    assertEquals(kskWithTozanTiming, Json.decodeFromString<NotationSettings>(Json.encodeToString(kskWithTozanTiming)))
    assertEquals(
      listOf(TickMark(TickType.VERTICAL)),
      ShakuhachiNotation(kskWithTozanTiming).getNoteDurationMarkup(ShakuhachiNote.RO, 2, 0).ticks,
    )
  }

  @Test
  fun legacyKskAliasSettingsMigrateToKskGlyphSet() {
    val legacy = NotationPreset.Kinko.toSettings().copy(presetId = NotationPresetId.KSK)

    assertEquals(NoteGlyphSet.KSK_KANA, legacy.withKskGlyphSetMigration().noteGlyphSet)
    assertEquals(NoteGlyphSet.KINKO_KANA, legacy.copy(presetId = NotationPresetId.KINKO).withKskGlyphSetMigration().noteGlyphSet)
  }

  @Test
  fun notationFontSettingsPersistAndClampScale() {
    val settings =
      NotationPreset.Kinko.toSettings().copy(
        notationFont = NotationFont.CLASSICAL,
        notationFontScale = 1.5f,
      )

    assertEquals(settings, Json.decodeFromString<NotationSettings>(Json.encodeToString(settings)))
    assertEquals(1.5f, ShakuhachiNotation(settings).notationFontScale())
    assertEquals(0.75f, ShakuhachiNotation(settings.copy(notationFontScale = 0.1f)).notationFontScale())
    assertEquals(1.5f, ShakuhachiNotation(settings.copy(notationFontScale = 2f)).notationFontScale())
    assertEquals(true, NotationPreset.Kinko.isSame(settings))
  }

  @Test
  fun legacySettingsIgnoreRemovedToneMappingField() {
    val legacyJson =
      """{"noteGlyphSet":"KINKO_KANA","registerGlyphSet":"KANJI","cardSize":"SEMI_PROPORTIONAL","timingNotation":"KINKO_DOTS","layout":"CARD","toneMapping":"TOZAN"}"""

    assertEquals(NotationPreset.Kinko.toSettings().copy(presetId = null), Json.decodeFromString<NotationSettings>(legacyJson))
  }

  @Test
  fun kinkoMeasuredRestAndPhraseEndAreDistinct() {
    val rest = notation.getNoteDurationMarkup(ShakuhachiNote.REST, 4, 0)
    assertEquals(listOf(DotMark(DotSide.RIGHT, "▲")), rest.dots)
    assertEquals(true, rest.showPauseCircle)

    val phraseEnd = notation.getNoteDurationMarkup(ShakuhachiNote.PHRASE_END, 0, 4)
    assertEquals(emptyList(), phraseEnd.dots)
    assertEquals(false, phraseEnd.showPauseCircle)
    assertEquals("/", ShakuhachiNoteNotationConverter.getNoteGlyph(ShakuhachiNote.PHRASE_END, NoteGlyphSet.KINKO_KANA))
  }

  @Test
  fun kinkoDurationMarksFollowSixteenthUnitSlots() {
    val baseline = notation.getNoteDurationMarkup(ShakuhachiNote.RO, 4, 0)
    assertEquals(listOf(DotMark(DotSide.RIGHT, "•")), baseline.dots)
    assertEquals(0, baseline.lineCount)

    val halfBeat = notation.getNoteDurationMarkup(ShakuhachiNote.RO, 2, 0)
    assertEquals(listOf(DotMark(DotSide.RIGHT, "•")), halfBeat.dots)
    assertEquals(1, halfBeat.lineCount)

    val sixteenth = notation.getNoteDurationMarkup(ShakuhachiNote.RO, 1, 0)
    assertEquals(2, sixteenth.lineCount)

    val offsetHalfBeat = notation.getNoteDurationMarkup(ShakuhachiNote.RO, 2, 2)
    assertEquals(listOf(DotMark(DotSide.LEFT, "•")), offsetHalfBeat.dots)
  }
}
