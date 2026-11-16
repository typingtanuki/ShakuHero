package com.shaku.hero.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SongNotationMetadataTest {
  @Test
  fun parsesSupportedMetadataAndKeepsOnlyNotationForDirectParsing() {
    val text =
      """
      ---
      school: Kinko-ryū
      song (english): Misty: Sea
      song (japanese): 霧海箎
      history: "First line\nSecond line: with a colon"
      catalog: Kinko Honkyoku
      Century: Edo period
      Artist / Composer: Traditional / Anonymous
      Source: ignored by this version
      ---
      乙ロ
      """.trimIndent()

    val song = SongNotationParser.parseSongText(text)

    assertEquals("Misty: Sea", song.title)
    assertEquals("霧海箎", song.japaneseTitle)
    assertEquals("Kinko-ryū", song.school)
    assertEquals("First line\nSecond line: with a colon", song.history)
    assertEquals("Shakuhachi", song.catalog)
    assertEquals("Edo period", song.century)
    assertEquals("Traditional / Anonymous", song.artist)
    assertEquals(song.notes, SongNotationParser.parseNotation(text).second)
  }

  @Test
  fun minyoNotationMetadataIsCatalogNotSchool() {
    val notation =
      """
      ---
      school: Min'yo
      song (english): Minyo tune
      catalog: Min'yo
      ---
      乙ロ
      """.trimIndent()

    val song = SongNotationParser.parseSongText(notation)

    assertNull(song.school)
    assertEquals("Folk songs", song.catalog)
  }

  @Test
  fun minyoArtistOverridesModernAnthologyAndClearsSchool() {
    val notation =
      """
      ---
      school: Kinko-ryū
      song (english): Folk tune from anthology
      catalog: Japanese Popular Music Collection
      artist / composer: Kōsaku Yamada / Min'yō
      ---
      乙ロ
      """.trimIndent()

    val song = SongNotationParser.parseSongText(notation)

    assertNull(song.school)
    assertEquals("Folk songs", song.catalog)
  }

  @Test
  fun exportsMetadataAndJsonQuotesMultilineValues() {
    val notes = SongNotationParser.parseNotation("乙ロ").second
    val metadata =
      SongNotationMetadata(
        school = "Kinko-ryū",
        englishTitle = "Misty Sea",
        japaneseTitle = "霧海箎",
        history = "First line\nSecond line",
        catalog = "Kinko Honkyoku",
        century = "Edo period",
        artist = "Traditional / Anonymous",
      )
    val notation = SongNotationParser.toNotationString(notes, metadata.englishTitle, metadata = metadata)

    assertTrue(notation.startsWith("---\nschool: Kinko-ryū\nsong (english): Misty Sea\n"))
    assertTrue(notation.contains("history: \"First line\\nSecond line\""))
    assertTrue(notation.contains("Catalog: Shakuhachi"))
    val song = SongNotationParser.parseSongText(notation)
    assertEquals(metadata.englishTitle, song.title)
    assertEquals(metadata.japaneseTitle, song.japaneseTitle)
    assertEquals(metadata.school, song.school)
    assertEquals(metadata.history, song.history)
    assertEquals("Shakuhachi", song.catalog)
    assertEquals(metadata.century, song.century)
    assertEquals(metadata.artist, song.artist)
    assertEquals(notes, song.notes)
  }

  @Test
  fun exportsMetadataStartingWithQuoteWithoutChangingItsValue() {
    val notes = SongNotationParser.parseNotation("乙ロ").second
    val metadata = SongNotationMetadata(school = "\"Unmatched")
    val notation = SongNotationParser.toNotationString(notes, null, metadata = metadata)

    assertTrue(notation.contains("school: \"\\\"Unmatched\""))
    assertEquals(metadata.school, SongNotationParser.parseSongText(notation).school)
  }

  @Test
  fun rejectsMetadataHeaderWithoutClosingDelimiter() {
    assertFailsWith<IllegalArgumentException> {
      SongNotationParser.parseSongText("---\nschool: Kinko-ryū\n乙ロ")
    }
  }
}
