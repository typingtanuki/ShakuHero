package com.shaku.hero.data

import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SongTextRoundTripTest {
  @Test
  fun preservesMeterTempoAndNoteExpressionEvents() {
    val song =
      ShakuhachiSong(
        id = "round-trip",
        title = "Round Trip",
        notes =
          listOf(
            ShakuhachiNoteWithRegister(
              note = ShakuhachiNote.RO,
              register = ShakuhachiRegister.OTSU,
              noteDuration = 8,
              pitchBend = 0.25f,
              expressionCurve =
                listOf(
                  NoteExpressionPoint(0.0, pitchBend = 0f, expression = 0.8f),
                  NoteExpressionPoint(3.5, pitchBend = 0.25f, expression = 0.4f, vibrato = 0.7f),
                ),
              volumeFadeCount = 3,
            ),
          ),
        timeSignature = TimeSignature.COMMON_TIME,
        initialTempoBpm = 120f,
        tempoChanges = listOf(SongTempoChange(8.0, 72f)),
        timeSignatureChanges = listOf(SongTimeSignatureChange(16.0, TimeSignature.SIX_EIGHT)),
        japaneseTitle = "ラウンドトリップ",
        school = "Kinko-ryū",
        history = "First line\nSecond line",
        catalog = "Test Catalog",
        century = "20th century",
        artist = "Test Artist",
      )
    val text = SongNotationParser.toSongText(song)

    assertTrue(text.startsWith("@ShakuHeroSong/1\n"))
    assertTrue(text.contains("Artist / Composer: Test Artist"))
    assertTrue(text.contains("history: \"First line\\nSecond line\""))
    assertEquals(song, SongNotationParser.parseSongText(text))
  }
}
