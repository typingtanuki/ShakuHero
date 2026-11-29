package com.shaku.hero.data

import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.notation.NoteGlyphSet
import com.shaku.hero.data.notation.ShakuhachiNoteNotationConverter
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class SongNotationParserTest {
  @Test
  fun arbitrarySixteenthNoteDurationsRoundTripThroughNotation() {
    val notes =
      (1..32).flatMap { duration ->
        listOf(
          ShakuhachiNoteWithRegister(
            note = ShakuhachiNote.RO,
            register = ShakuhachiRegister.OTSU,
            noteDuration = duration,
          ),
          ShakuhachiNoteWithRegister(
            note = ShakuhachiNote.RO,
            register = ShakuhachiRegister.OTSU,
            noteDuration = duration,
            tremoloAmplitude = 0.5f,
          ),
        )
      }

    val parsed = SongNotationParser.parseNotation(SongNotationParser.toNotationString(notes, null)).second
    assertEquals(notes.map { note -> note.noteDuration }, parsed.map { note -> note.noteDuration })
    assertEquals(notes.map { note -> note.tremoloAmplitude > 0f }, parsed.map { note -> note.tremoloAmplitude > 0f })
  }

  @Test
  fun repeatedNotesExportAsPitchesWithoutAtariMarker() {
    val notes = SongNotationParser.parseNotation("乙ツメ|ツメ|").second

    assertEquals(2, notes.size)
    assertEquals("乙ツメ|ツメ|", SongNotationParser.toNotationString(notes, null))
    assertTrue(notes.last().hasRepeatArticulationAfter(notes.first()))
  }

  @Test
  fun rejectsAtariRepeatMarkerInNotationInput() {
    for (notation in listOf("々", "乙ツメ|々", "乙ロv々vv")) {
      assertFailsWith<IllegalArgumentException> { SongNotationParser.parseNotation(notation) }
    }
    for (glyphSet in listOf(NoteGlyphSet.KINKO_KANA, NoteGlyphSet.KSK_KANA, NoteGlyphSet.KINKO_ROMAJI)) {
      assertFailsWith<IllegalArgumentException> { SongNotationParser.parseNotation("々", glyphSet) }
    }
  }

  @Test
  fun volumeFadeSuffixesRoundTripAtAllFourLevelsAndAfterDuration() {
    val notation = "乙ロvツvvレvvvチvvvv"
    val notes = SongNotationParser.parseNotation(notation).second

    assertEquals(listOf(1, 2, 3, 4), notes.map { it.volumeFadeCount })
    assertEquals(notation, SongNotationParser.toNotationString(notes, null))
    assertEquals(notes, SongNotationParser.parseNotation(SongNotationParser.toNotationString(notes, null)).second)

    val longNote = SongNotationParser.parseNotation("乙ロ-vv").second.single()
    assertEquals(8, longNote.noteDuration)
    assertEquals(2, longNote.volumeFadeCount)
    assertEquals("乙ロ-vv", SongNotationParser.toNotationString(listOf(longNote), null))
  }

  @Test
  fun explicitVolumeEndpointsUseNotationMarkersOnlyWhenDurationAllows() {
    val ramp =
      ShakuhachiNoteWithRegister(
        note = ShakuhachiNote.RO,
        register = ShakuhachiRegister.OTSU,
        noteDuration = 4,
        endVolume = 0.5f,
      )

    val fullNote =
      SongNotationParser
        .parseNotation(
          SongNotationParser.toNotationString(listOf(ramp), null),
        ).second
        .single()
    assertEquals(2, fullNote.volumeFadeCount)
    val quietRamp = ramp.copy(volume = 0.5f, endVolume = 0.25f)
    val parsedQuietRamp =
      SongNotationParser
        .parseNotation(
          SongNotationParser.toNotationString(listOf(quietRamp), null),
        ).second
        .single()
    assertEquals(0.5f, parsedQuietRamp.volume)
    assertEquals(2, parsedQuietRamp.volumeFadeCount)

    val shortRamp = ramp.volumeSegment(0.0, 0.5).copy(noteDuration = 2)

    val shortNote =
      SongNotationParser
        .parseNotation(
          SongNotationParser.toNotationString(listOf(shortRamp), null),
        ).second
        .single()
    assertEquals(2, shortNote.noteDuration)
    assertEquals(0, shortNote.volumeFadeCount)
  }

  @Test
  fun numericVolumePrefixesAndCrescendosRoundTrip() {
    val notation = "乙ロ1ロ2ロ3ロ4ロ5ロ6ロ7ロ8ロ9ロロ"
    val notes = SongNotationParser.parseNotation(notation).second

    assertEquals(listOf(1f) + (1..9).map { it / 10f } + 1f, notes.map { it.volume })
    val zeroVolumeNote =
      ShakuhachiNoteWithRegister(
        note = ShakuhachiNote.RO,
        register = ShakuhachiRegister.OTSU,
        noteDuration = 4,
        volume = 0f,
      )
    val lowestVolumeNotation = SongNotationParser.toNotationString(listOf(zeroVolumeNote), null)
    assertEquals("1乙ロ", lowestVolumeNotation)
    val parsedLowestVolume = SongNotationParser.parseNotation(lowestVolumeNotation).second.single()
    assertEquals(0.1f, parsedLowestVolume.volume)
    assertEquals(notation, SongNotationParser.toNotationString(notes, null))
    assertEquals(notes, SongNotationParser.parseNotation(SongNotationParser.toNotationString(notes, null)).second)
    val restThenNote = SongNotationParser.parseNotation("0乙ロ").second
    assertEquals(listOf(ShakuhachiNote.REST, ShakuhachiNote.RO), restThenNote.map { it.note })
    assertEquals("0乙ロ", SongNotationParser.toNotationString(restThenNote, null))

    val crescendoNotation = "乙ロ^ツ^^レ^^^チ^^^^"
    val crescendoNotes = SongNotationParser.parseNotation(crescendoNotation).second
    assertEquals(listOf(1, 2, 3, 4), crescendoNotes.map { it.volumeCrescendoCount })
    assertEquals(crescendoNotation, SongNotationParser.toNotationString(crescendoNotes, null))
    assertEquals(crescendoNotes, SongNotationParser.parseNotation(SongNotationParser.toNotationString(crescendoNotes, null)).second)
  }

  @Test
  fun volumePrefixesAndCrescendosRejectInvalidForms() {
    assertFailsWith<IllegalArgumentException> { SongNotationParser.parseNotation("9") }
    assertFailsWith<IllegalArgumentException> { SongNotationParser.parseNotation("乙ロ^^^^^") }
    assertFailsWith<IllegalArgumentException> { SongNotationParser.parseNotation("乙ロv^") }
    assertFailsWith<IllegalArgumentException> { SongNotationParser.parseNotation("乙ロ^v") }
    assertFailsWith<IllegalArgumentException> { SongNotationParser.parseNotation("乙ロ|v") }
    assertFailsWith<IllegalArgumentException> { SongNotationParser.parseNotation("乙ロ|^") }
    assertFailsWith<IllegalArgumentException> {
      ShakuhachiNoteWithRegister(
        note = ShakuhachiNote.RO,
        register = ShakuhachiRegister.OTSU,
        noteDuration = 2,
        volumeFadeCount = 1,
      )
    }
    assertFailsWith<IllegalArgumentException> {
      ShakuhachiNoteWithRegister(
        note = ShakuhachiNote.RO,
        register = ShakuhachiRegister.OTSU,
        noteDuration = 4,
        volumeFadeCount = 1,
        volumeCrescendoCount = 1,
      )
    }
  }

  @Test
  fun volumeFadeSuffixesRejectUnsupportedNotesAndCounts() {
    assertFailsWith<IllegalArgumentException> { SongNotationParser.parseNotation("乙ロvvvvv") }
    assertFailsWith<IllegalArgumentException> { SongNotationParser.parseNotation("0v") }
  }

  @Test
  fun myoanKanaModifiersAndRegisterMarksRoundTrip() {
    val glyphSet = NoteGlyphSet.MYOAN_KANA
    val parsed = SongNotationParser.parseNotation("フ ホ大メ •ウ ••ハ 乙リ", glyphSet).second

    assertEquals(
      listOf(ShakuhachiNote.RO, ShakuhachiNote.TSU_DM, ShakuhachiNote.RE, ShakuhachiNote.CHI, ShakuhachiNote.RI),
      parsed.map { it.note },
    )
    assertEquals(
      listOf(ShakuhachiRegister.OTSU, ShakuhachiRegister.OTSU, ShakuhachiRegister.KAN, ShakuhachiRegister.DAI_KAN, ShakuhachiRegister.OTSU),
      parsed.map { it.register },
    )

    val converted = SongNotationParser.toNotationString(parsed, null, glyphSet)
    val reparsed = SongNotationParser.parseNotation(converted, glyphSet).second
    assertEquals("フホ大メ•ウ••ハ乙リ", converted)
    assertEquals(parsed.map { it.note }, reparsed.map { it.note })
    assertEquals(parsed.map { it.register }, reparsed.map { it.register })
  }

  @Test
  fun myoanBreathAndOrnamentsRoundTrip() {
    val glyphSet = NoteGlyphSet.MYOAN_KANA
    val parsed = SongNotationParser.parseNotation("△>⌒フメ↓タマネコロムライキ", glyphSet).second

    assertEquals(true, parsed.first().breathPause)
    assertTrue(parsed[1].attackStrength > 1f)
    assertEquals(true, parsed[1].nayashi)
    assertEquals(true, parsed[1].oshimeri)
    assertEquals(true, parsed[1].tamane)
    assertEquals(true, parsed[1].koro)
    assertEquals(true, parsed[1].muraIki)
    val converted = SongNotationParser.toNotationString(parsed, null, glyphSet)
    assertEquals("△>⌒フメ↓タマネコロムライキ", converted)
    val reparsed = SongNotationParser.parseNotation(converted, glyphSet).second
    assertEquals(parsed.map { it.breathPause }, reparsed.map { it.breathPause })
    assertEquals(parsed.map { it.muraIki }, reparsed.map { it.muraIki })
    assertEquals(parsed.map { it.tamane }, reparsed.map { it.tamane })
    assertEquals(parsed.map { it.koro }, reparsed.map { it.koro })
  }

  @Test
  fun myoanCirclesDependOnTerminalPositionAndDoubleBarsStayDistinct() {
    val glyphSet = NoteGlyphSet.MYOAN_KANA
    val parsed = SongNotationParser.parseNotation("フ〇ホ〇", glyphSet).second

    assertEquals(ShakuhachiNote.REST, parsed[1].note)
    assertEquals(ShakuhachiNote.PHRASE_END, parsed[3].note)
    assertEquals(0, parsed[1].noteDuration)
    val columnEnd = SongNotationParser.parseNotation("フ〇\nホ", glyphSet).second
    assertEquals(ShakuhachiNote.PHRASE_END, columnEnd[1].note)
    val doubleBar = SongNotationParser.parseNotation("フ||", glyphSet).second.last()
    assertEquals(true, doubleBar.myoanDoubleBarEnd)
    assertEquals("フ||", SongNotationParser.toNotationString(listOf(parsed.first(), doubleBar), null, glyphSet))
  }

  @Test
  fun myoanNumberDisplayMapsToTheSameNotesWithoutChangingThePrimaryParser() {
    assertFailsWith<IllegalArgumentException> {
      SongNotationParser.parseNotation("一", NoteGlyphSet.MYOAN_KANA)
    }

    val glyphSet = NoteGlyphSet.MYOAN_NUMBERS
    val parsed = SongNotationParser.parseNotation("一二三四五", glyphSet).second

    assertEquals(
      listOf(ShakuhachiNote.RO, ShakuhachiNote.TSU, ShakuhachiNote.RE, ShakuhachiNote.CHI, ShakuhachiNote.RI),
      parsed.map { it.note },
    )
    assertEquals("一二三四五", SongNotationParser.toNotationString(parsed, null, glyphSet))
  }

  @Test
  fun chikuhoCoreGlyphsMapToTheRightPitchesAndRoundTrip() {
    val glyphSet = NoteGlyphSet.FUHOU_KANA
    val expected =
      listOf(
        ShakuhachiNote.RO to "ふ",
        ShakuhachiNote.TSU to "ほ",
        ShakuhachiNote.RE to "う",
        ShakuhachiNote.CHI to "は",
        ShakuhachiNote.RI to "り",
      )
    val patterns = ShakuhachiNoteNotationConverter.getPatterns(glyphSet)
    expected.forEach { mapping ->
      assertEquals(mapping.second, ShakuhachiNoteNotationConverter.getLabel(mapping.first, glyphSet))
      assertEquals(mapping.first, patterns.single { it.pattern == mapping.second }.note)
    }

    val parsed = SongNotationParser.parseNotation("ふほうはり", glyphSet).second
    assertEquals(expected.map { it.first }, parsed.map { it.note })
    val converted = SongNotationParser.toNotationString(parsed, null, glyphSet)
    assertEquals("乙ふほうはり", converted)
    val reparsed = SongNotationParser.parseNotation(converted, glyphSet).second
    assertEquals(parsed.map { it.note }, reparsed.map { it.note })
    val kinkoChi = SongNotationParser.parseNotation("チ").second.single()
    assertEquals(ShakuhachiNote.CHI, kinkoChi.note)
  }

  @Test
  fun chikuhoBreathShadingNayashiAndRollsRoundTripWithoutChangingKinkoTriangleInput() {
    val glyphSet = NoteGlyphSet.FUHOU_KANA
    val parsed = SongNotationParser.parseNotation("△>⌒ふ◓カラカラコロコロ", glyphSet).second

    assertEquals(true, parsed[0].breathPause)
    assertEquals(0, parsed[0].noteDuration)
    assertTrue(parsed[1].attackStrength > 1f)
    assertEquals(true, parsed[1].nayashi)
    assertEquals(true, parsed[1].shading)
    assertEquals(true, parsed[1].karakara)
    assertEquals(true, parsed[1].korokoro)

    val converted = SongNotationParser.toNotationString(parsed, null, glyphSet)
    assertEquals("△乙>⌒ふ◓カラカラコロコロ", converted)
    val reparsed = SongNotationParser.parseNotation(converted, glyphSet).second
    assertEquals(parsed.map { it.breathPause }, reparsed.map { it.breathPause })
    assertEquals(parsed.map { it.shading }, reparsed.map { it.shading })
    assertEquals(parsed.map { it.karakara }, reparsed.map { it.karakara })
    assertEquals(parsed.map { it.korokoro }, reparsed.map { it.korokoro })
    val kinkoAttack = SongNotationParser.parseNotation("△ロ").second.single()
    assertTrue(kinkoAttack.attackStrength > 1f)
  }

  @Test
  fun tozanTextConversionUsesHaAndPreservesTheRiPitchIdentity() {
    val glyphSet = NoteGlyphSet.TOZAN_KANA
    val parsed = SongNotationParser.parseNotation("ロ ツ レ チ ハメ/", glyphSet)
    val notes = parsed.second

    assertEquals(6, notes.size)
    assertEquals(ShakuhachiNote.RI_M, notes[4].note)
    val converted = SongNotationParser.toNotationString(notes, null, glyphSet)
    val reparsed = SongNotationParser.parseNotation(converted, glyphSet).second
    assertEquals(notes.map { it.note }, reparsed.map { it.note })
    assertEquals(
      "リ",
      ShakuhachiNoteNotationConverter.getLabel(ShakuhachiNote.RI, NoteGlyphSet.KINKO_KANA),
    )
  }

  @Test
  fun tozanBreathAndMeasuredRestRoundTripAsDifferentEvents() {
    val glyphSet = NoteGlyphSet.TOZAN_KANA
    val parsed = SongNotationParser.parseNotation("△0>ロ", glyphSet).second

    assertEquals(true, parsed[0].breathPause)
    assertEquals(0, parsed[0].noteDuration)
    assertEquals(false, parsed[1].breathPause)
    assertEquals(4, parsed[1].noteDuration)
    assertTrue(parsed[2].attackStrength > 1f)

    val converted = SongNotationParser.toNotationString(parsed, null, glyphSet)
    val reparsed = SongNotationParser.parseNotation(converted, glyphSet).second
    assertEquals(parsed.map { it.note to it.breathPause }, reparsed.map { it.note to it.breathPause })
    assertEquals(parsed[2].attackStrength > 1f, reparsed[2].attackStrength > 1f)
  }

  @Test
  fun tozanMerisAndOrnamentsRetainTheirMeaningOnRoundTrip() {
    val glyphSet = NoteGlyphSet.TOZAN_KANA
    val parsed = SongNotationParser.parseNotation("ツメ⌒>ハカリ〰∿↓", glyphSet).second

    assertEquals(ShakuhachiNote.TSU_M, parsed[0].note)
    assertEquals(true, parsed[1].kari)
    assertEquals(true, parsed[1].nayashi)
    assertEquals(true, parsed[1].yuri)
    assertEquals(true, parsed[1].dynamicSwell)
    assertEquals(true, parsed[1].oshimeri)
    assertTrue(parsed[1].attackStrength > 1f)

    val converted = SongNotationParser.toNotationString(parsed, null, glyphSet)
    val reparsed = SongNotationParser.parseNotation(converted, glyphSet).second
    assertEquals(parsed.map { it.note }, reparsed.map { it.note })
    assertEquals(parsed.map { it.kari }, reparsed.map { it.kari })
    assertEquals(parsed.map { it.nayashi }, reparsed.map { it.nayashi })
    assertEquals(parsed.map { it.yuri }, reparsed.map { it.yuri })
    assertEquals(parsed.map { it.dynamicSwell }, reparsed.map { it.dynamicSwell })
    assertEquals(parsed.map { it.oshimeri }, reparsed.map { it.oshimeri })
  }

  @Test
  fun testParseBasicNotes() {
    val notation = "乙ロ甲ツ大甲レ"
    val (songName, notes) = SongNotationParser.parseNotation(notation)

    assertEquals(null, songName)
    assertEquals(3, notes.size)
    assertEquals(ShakuhachiNote.RO, notes[0].note)
    assertEquals(ShakuhachiRegister.OTSU, notes[0].register)
    assertEquals(ShakuhachiNote.TSU, notes[1].note)
    assertEquals(ShakuhachiRegister.KAN, notes[1].register)
    assertEquals(ShakuhachiNote.RE, notes[2].note)
    assertEquals(ShakuhachiRegister.DAI_KAN, notes[2].register)
  }

  @Test
  fun rejectsUnmodeledKinkoUAndGoNoHiTokens() {
    assertFailsWith<IllegalArgumentException> { SongNotationParser.parseNotation("ウ") }
    assertFailsWith<IllegalArgumentException> { SongNotationParser.parseNotation("五") }
  }

  @Test
  fun testParseDurationSuffixes() {
    val notation = "リ||チ|レリ-ツ--ロ---リ~~~"
    val (songName, notes) = SongNotationParser.parseNotation(notation)

    assertEquals(null, songName)
    assertEquals(7, notes.size)

    // リ|| -> 16th (duration 1)
    assertEquals(ShakuhachiNote.RI, notes[0].note)
    assertEquals(1, notes[0].noteDuration)

    // チ| -> 8th (duration 2)
    assertEquals(ShakuhachiNote.CHI, notes[1].note)
    assertEquals(2, notes[1].noteDuration)

    // レ -> 4th (duration 4)
    assertEquals(ShakuhachiNote.RE, notes[2].note)
    assertEquals(4, notes[2].noteDuration)

    // リ- -> 1/2 (duration 8)
    assertEquals(ShakuhachiNote.RI, notes[3].note)
    assertEquals(8, notes[3].noteDuration)

    // ツ-- -> 3/4 (duration 12)
    assertEquals(ShakuhachiNote.TSU, notes[4].note)
    assertEquals(12, notes[4].noteDuration)

    // ロ--- -> full (duration 16)
    assertEquals(ShakuhachiNote.RO, notes[5].note)
    assertEquals(16, notes[5].noteDuration)

    // リ~~~ -> full with tremolo (duration 16)
    assertEquals(ShakuhachiNote.RI, notes[6].note)
    assertEquals(16, notes[6].noteDuration)
    assertTrue(notes[6].tremoloAmplitude > 0.5f && notes[6].tremoloAmplitude < 0.7f)
  }

  @Test
  fun rejectsDurationBelowOneSixteenth() {
    assertFailsWith<IllegalArgumentException> {
      SongNotationParser.parseNotation("ロ|||")
    }
  }

  @Test
  fun rejectsExpressionMarkerWithoutNote() {
    assertFailsWith<IllegalArgumentException> {
      SongNotationParser.parseNotation("△")
    }
  }

  @Test
  fun restAttackMuraIkiAndPhraseEndHaveSeparateSemantics() {
    val parsed = SongNotationParser.parseNotation("0△ロ\"ツ/")
    val notes = parsed.second

    assertEquals(ShakuhachiNote.REST, notes[0].note)
    assertEquals(4, notes[0].noteDuration)
    assertEquals(1.5f, notes[1].attackStrength)
    assertEquals(false, notes[1].muraIki)
    assertEquals(true, notes[2].muraIki)
    assertEquals(ShakuhachiNote.PHRASE_END, notes[3].note)
    assertEquals(0, notes[3].noteDuration)
  }

  @Test
  fun testParseRestWithSuffixes() {
    val notation = "ロ 0| ツ 0|| レ 0- チ 0~~~"
    val (songName, notes) = SongNotationParser.parseNotation(notation)

    assertEquals(null, songName)
    assertEquals(8, notes.size)

    // 0| -> 8th rest
    val rest1 = notes[1]
    assertEquals(ShakuhachiNote.REST, rest1.note)
    assertEquals(2, rest1.noteDuration)

    // 0|| -> 16th rest
    val rest2 = notes[3]
    assertEquals(ShakuhachiNote.REST, rest2.note)
    assertEquals(1, rest2.noteDuration)

    // 0- -> 1/2 rest
    val rest3 = notes[5]
    assertEquals(ShakuhachiNote.REST, rest3.note)
    assertEquals(8, rest3.noteDuration)

    // 0~~~ -> full rest with tremolo (stored as 1.0f)
    val rest4 = notes[7]
    assertEquals(ShakuhachiNote.REST, rest4.note)
    assertEquals(16, rest4.noteDuration)
    assertEquals(0.0f, rest4.tremoloAmplitude)
  }

  @Test
  fun testRegisterPrefixAndSuffix() {
    val notation = "甲ツ レ 乙ロ"
    val (songName, notes) = SongNotationParser.parseNotation(notation)

    assertEquals(null, songName)
    assertEquals(3, notes.size)
    assertEquals(ShakuhachiRegister.KAN, notes[0].register)
    assertEquals(ShakuhachiNote.TSU, notes[0].note)

    assertEquals(ShakuhachiRegister.KAN, notes[1].register)
    assertEquals(ShakuhachiNote.RE, notes[1].note)

    assertEquals(ShakuhachiRegister.OTSU, notes[2].register)
    assertEquals(ShakuhachiNote.RO, notes[2].note)
  }

  @Test
  fun testToNotationStringWithRestSuffixes() {
    val notation = "ロ0|ツ0||レ0-チ0~~~"
    val (songName, notes) = SongNotationParser.parseNotation(notation)
    val result = SongNotationParser.toNotationString(notes, null)

    assertEquals(null, songName)
    // Explicit register markers added by toNotationString
    val expected = "乙ロ0|ツ0||レ0-チ0---"
    assertEquals(expected, result)
  }

  @Test
  fun testUnknownCharacters() {
    val notation = "ロXツ"
    try {
      SongNotationParser.parseNotation(notation)
      assert(false)
    } catch (e: IllegalArgumentException) {
      assertEquals("Invalid note symbol at index 1: 'X'", e.message)
    }
  }

  @Test
  fun testComplexSong() {
    val notation =
      "リ||チ~~~0|レ||リ||レ~~~0|ロ||レ||ロ~~~" +
        "甲ツメロ|乙リ|チ|レ|チ|0チ|リ|チ|レ|ツメレチ-"
    val (songName, notes) = SongNotationParser.parseNotation(notation)

    assertEquals(null, songName)
    assertEquals(24, notes.size)
    checkNote(notes[0], ShakuhachiNote.RI, ShakuhachiRegister.OTSU, 1)
    checkNote(notes[1], ShakuhachiNote.CHI, ShakuhachiRegister.OTSU, 16)
    checkNote(notes[2], ShakuhachiNote.REST, ShakuhachiRegister.OTSU, 2)
    checkNote(notes[3], ShakuhachiNote.RE, ShakuhachiRegister.OTSU, 1)
    checkNote(notes[4], ShakuhachiNote.RI, ShakuhachiRegister.OTSU, 1)
    checkNote(notes[5], ShakuhachiNote.RE, ShakuhachiRegister.OTSU, 16)
    checkNote(notes[6], ShakuhachiNote.REST, ShakuhachiRegister.OTSU, 2)
    checkNote(notes[7], ShakuhachiNote.RO, ShakuhachiRegister.OTSU, 1)
    checkNote(notes[8], ShakuhachiNote.RE, ShakuhachiRegister.OTSU, 1)
    checkNote(notes[9], ShakuhachiNote.RO, ShakuhachiRegister.OTSU, 16)
    checkNote(notes[10], ShakuhachiNote.TSU_M, ShakuhachiRegister.KAN, 4)
    checkNote(notes[11], ShakuhachiNote.RO, ShakuhachiRegister.KAN, 2)
    checkNote(notes[12], ShakuhachiNote.RI, ShakuhachiRegister.OTSU, 2)
    checkNote(notes[13], ShakuhachiNote.CHI, ShakuhachiRegister.OTSU, 2)
    checkNote(notes[14], ShakuhachiNote.RE, ShakuhachiRegister.OTSU, 2)
  }

  @Test
  fun testRoundTrip() {
    val original = "乙ロ甲ツメ|0||大甲リ大メ-リ~~~0|0-0~~~"
    val (songName, notes) = SongNotationParser.parseNotation(original)

    assertEquals(null, songName)
    checkNote(notes[0], ShakuhachiNote.RO, ShakuhachiRegister.OTSU, 4)
    checkNote(notes[1], ShakuhachiNote.TSU_M, ShakuhachiRegister.KAN, 2)
    checkNote(notes[2], ShakuhachiNote.REST, ShakuhachiRegister.KAN, 1)

    val generated = SongNotationParser.toNotationString(notes, null)
    // Note: toNotationString might not produce EXACT same string if it simplifies things
    // but notes should be same.

    val (songName2, notes2) = SongNotationParser.parseNotation(generated)
    assertEquals(null, songName2)
    assertEquals(notes.size, notes2.size)
    for (i in notes.indices) {
      assertEquals(notes[i].note, notes2[i].note)
      assertEquals(notes[i].noteDuration, notes2[i].noteDuration)
      assertEquals(notes[i].register, notes2[i].register)
    }
  }

  @Test
  fun testUnmatchedOpeningBracketThrows() {
    assertFailsWith<IllegalArgumentException> {
      SongNotationParser.parseNotation("ロ(")
    }
  }

  @Test
  fun testUnmatchedClosingBracketThrows() {
    assertFailsWith<IllegalArgumentException> {
      SongNotationParser.parseNotation("ロ)")
    }
  }

  @Test
  fun testParseSongName() {
    val notation = "[My Song] ロリ|ロ|リ|ロ|"
    val (songName, notes) = SongNotationParser.parseNotation(notation)

    assertEquals("My Song", songName)
    assertEquals(5, notes.size)
    assertEquals(ShakuhachiNote.RO, notes[0].note)
    assertEquals(ShakuhachiNote.RI, notes[1].note)
    assertEquals(ShakuhachiNote.RO, notes[2].note)
    assertEquals(ShakuhachiNote.RI, notes[3].note)
    assertEquals(ShakuhachiNote.RO, notes[4].note)
  }

  @Test
  fun testParseSongNameWithSpaces() {
    val notation = "[Song With Spaces] ロリ|ロ|リ|ロ|"
    val (songName, notes) = SongNotationParser.parseNotation(notation)

    assertEquals("Song With Spaces", songName)
    assertEquals(5, notes.size)
  }

  @Test
  fun testParseSongNameEmptyBrackets() {
    val notation = "[] ロリ|ロ|リ|ロ|"
    val (songName, notes) = SongNotationParser.parseNotation(notation)

    assertEquals("", songName)
    assertEquals(5, notes.size)
  }

  @Test
  fun testParseNoSongName() {
    val notation = "ロリ|ロ|リ|ロ|"
    val (songName, notes) = SongNotationParser.parseNotation(notation)

    assertEquals(null, songName)
    assertEquals(5, notes.size)
  }

  @Test
  fun testParseMuraIki() {
    val notation = "\"ロメ \"チ| \"レ~~~"
    val (songName, notes) = SongNotationParser.parseNotation(notation)

    assertEquals(null, songName)
    assertEquals(3, notes.size)

    // First note with mura-iki
    assertEquals(ShakuhachiNote.RO_M, notes[0].note)
    assertEquals(ShakuhachiRegister.OTSU, notes[0].register)
    assertEquals(true, notes[0].muraIki)
    assertEquals(4, notes[0].noteDuration)

    // Second note with mura-iki and duration suffix
    assertEquals(ShakuhachiNote.CHI, notes[1].note)
    assertEquals(ShakuhachiRegister.OTSU, notes[1].register)
    assertEquals(true, notes[1].muraIki)
    assertEquals(2, notes[1].noteDuration)

    // Third note with mura-iki and tremolo
    assertEquals(ShakuhachiNote.RE, notes[2].note)
    assertEquals(ShakuhachiRegister.OTSU, notes[2].register)
    assertEquals(true, notes[2].muraIki)
    assertEquals(16, notes[2].noteDuration)
    assertTrue(notes[2].tremoloAmplitude > 0.5f && notes[2].tremoloAmplitude < 0.7f)
  }

  @Test
  fun testMuraIkiRoundTrip() {
    val original = "\"ロメ \"チ| \"レ~~~"
    val (songName, notes) = SongNotationParser.parseNotation(original)

    assertEquals(null, songName)
    assertEquals(3, notes.size)

    // Generate notation back
    val generated = SongNotationParser.toNotationString(notes, null)

    // Parse again to verify round-trip
    val (songName2, notes2) = SongNotationParser.parseNotation(generated)
    assertEquals(null, songName2)
    assertEquals(notes.size, notes2.size)

    for (i in notes.indices) {
      assertEquals(notes[i].note, notes2[i].note)
      assertEquals(notes[i].noteDuration, notes2[i].noteDuration)
      assertEquals(notes[i].register, notes2[i].register)
      assertEquals(notes[i].muraIki, notes2[i].muraIki)
    }
  }

  @Test
  fun testMuraIkiWithRegisterChanges() {
    val notation = "乙\"ロメ 甲\"ツ| 大甲\"レ~~~"
    val (songName, notes) = SongNotationParser.parseNotation(notation)

    assertEquals(null, songName)
    assertEquals(3, notes.size)

    // First note with mura-iki in otsu register
    assertEquals(ShakuhachiNote.RO_M, notes[0].note)
    assertEquals(ShakuhachiRegister.OTSU, notes[0].register)
    assertEquals(true, notes[0].muraIki)

    // Second note with mura-iki in kan register
    assertEquals(ShakuhachiNote.TSU, notes[1].note)
    assertEquals(ShakuhachiRegister.KAN, notes[1].register)
    assertEquals(true, notes[1].muraIki)

    // Third note with mura-iki in dai-kan register
    assertEquals(ShakuhachiNote.RE, notes[2].note)
    assertEquals(ShakuhachiRegister.DAI_KAN, notes[2].register)
    assertEquals(true, notes[2].muraIki)
  }

  @Test
  fun testParseStrongAttack() {
    val notation = "△ロメ △チ| △レ~~~"
    val (songName, notes) = SongNotationParser.parseNotation(notation)

    assertEquals(null, songName)
    assertEquals(3, notes.size)

    // First note with strong attack
    assertEquals(ShakuhachiNote.RO_M, notes[0].note)
    assertEquals(ShakuhachiRegister.OTSU, notes[0].register)
    assertEquals(1.5f, notes[0].attackStrength)
    assertEquals(4, notes[0].noteDuration)

    // Second note with strong attack and duration suffix
    assertEquals(ShakuhachiNote.CHI, notes[1].note)
    assertEquals(ShakuhachiRegister.OTSU, notes[1].register)
    assertEquals(1.5f, notes[1].attackStrength)
    assertEquals(2, notes[1].noteDuration)

    // Third note with strong attack and tremolo
    assertEquals(ShakuhachiNote.RE, notes[2].note)
    assertEquals(ShakuhachiRegister.OTSU, notes[2].register)
    assertEquals(1.5f, notes[2].attackStrength)
    assertEquals(16, notes[2].noteDuration)
    assertTrue(notes[2].tremoloAmplitude > 0.5f && notes[2].tremoloAmplitude < 0.7f)
  }

  @Test
  fun testStrongAttackRoundTrip() {
    val original = "△ロメ △チ| △レ~~~"
    val (songName, notes) = SongNotationParser.parseNotation(original)

    assertEquals(null, songName)
    assertEquals(3, notes.size)

    // Generate notation back
    val generated = SongNotationParser.toNotationString(notes, null)

    // Parse again to verify round-trip
    val (songName2, notes2) = SongNotationParser.parseNotation(generated)
    assertEquals(null, songName2)
    assertEquals(notes.size, notes2.size)

    for (i in notes.indices) {
      assertEquals(notes[i].note, notes2[i].note)
      assertEquals(notes[i].noteDuration, notes2[i].noteDuration)
      assertEquals(notes[i].register, notes2[i].register)
      assertEquals(notes[i].attackStrength, notes2[i].attackStrength, 0.01f)
    }
  }

  @Test
  fun testStrongAttackWithRegisterChanges() {
    val notation = "乙△ロメ 甲△ツ| 大甲△レ~~~"
    val (songName, notes) = SongNotationParser.parseNotation(notation)

    assertEquals(null, songName)
    assertEquals(3, notes.size)

    // First note with strong attack in otsu register
    assertEquals(ShakuhachiNote.RO_M, notes[0].note)
    assertEquals(ShakuhachiRegister.OTSU, notes[0].register)
    assertEquals(1.5f, notes[0].attackStrength)

    // Second note with strong attack in kan register
    assertEquals(ShakuhachiNote.TSU, notes[1].note)
    assertEquals(ShakuhachiRegister.KAN, notes[1].register)
    assertEquals(1.5f, notes[1].attackStrength)

    // Third note with strong attack in dai-kan register
    assertEquals(ShakuhachiNote.RE, notes[2].note)
    assertEquals(ShakuhachiRegister.DAI_KAN, notes[2].register)
    assertEquals(1.5f, notes[2].attackStrength)
  }

  @Test
  fun testCombinedMuraIkiAndStrongAttack() {
    val notation = "△\"ロメ △\"チ| \"△レ~~~"
    val (songName, notes) = SongNotationParser.parseNotation(notation)

    assertEquals(null, songName)
    assertEquals(3, notes.size)

    // First note with both strong attack and mura-iki
    assertEquals(ShakuhachiNote.RO_M, notes[0].note)
    assertEquals(ShakuhachiRegister.OTSU, notes[0].register)
    assertEquals(1.5f, notes[0].attackStrength)
    assertEquals(true, notes[0].muraIki)
    assertEquals(4, notes[0].noteDuration)

    // Second note with both strong attack and mura-iki
    assertEquals(ShakuhachiNote.CHI, notes[1].note)
    assertEquals(ShakuhachiRegister.OTSU, notes[1].register)
    assertEquals(1.5f, notes[1].attackStrength)
    assertEquals(true, notes[1].muraIki)
    assertEquals(2, notes[1].noteDuration)

    // Third note with both strong attack and mura-iki (order doesn't matter)
    assertEquals(ShakuhachiNote.RE, notes[2].note)
    assertEquals(ShakuhachiRegister.OTSU, notes[2].register)
    assertEquals(1.5f, notes[2].attackStrength)
    assertEquals(true, notes[2].muraIki)
    assertEquals(16, notes[2].noteDuration)
    assertTrue(notes[2].tremoloAmplitude > 0.5f && notes[2].tremoloAmplitude < 0.7f)
  }
}

fun checkNote(
  found: ShakuhachiNoteWithRegister,
  note: ShakuhachiNote,
  register: ShakuhachiRegister,
  noteDuration: Int,
) {
  assertEquals(note, found.note)
  assertEquals(register, found.register)
  assertEquals(noteDuration, found.noteDuration)
}
