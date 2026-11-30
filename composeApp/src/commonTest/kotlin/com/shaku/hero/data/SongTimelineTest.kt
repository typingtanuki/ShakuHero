package com.shaku.hero.data

import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlin.test.Test
import kotlin.test.assertEquals

class SongTimelineTest {
  @Test
  fun measuredAudioDurationIsPreservedAndStillRespondsToTempoControl() {
    val song = ShakuhachiSong(id = "audio", title = "Audio", notes = emptyList(), initialTempoBpm = 80f)

    assertEquals(1000L, song.durationMsAt(0.0, 4.0, 80f, measuredDurationMs = 1000L))
    assertEquals(500L, song.durationMsAt(0.0, 4.0, 160f, measuredDurationMs = 1000L))
  }

  @Test
  fun practiceTempoControlsMidiWithoutTempoEvents() {
    val song = ShakuhachiSong(id = "midi", title = "MIDI", notes = emptyList(), initialTempoBpm = 120f)

    assertEquals(1000L, song.durationMsAt(0.0, 4.0, 60f))
    assertEquals(500L, song.durationMsAt(0.0, 4.0, 120f))
  }

  @Test
  fun practiceTempoScalesMidiTempoMapAndPreservesRelativeChanges() {
    val song =
      ShakuhachiSong(
        id = "midi",
        title = "MIDI",
        notes = emptyList(),
        initialTempoBpm = 120f,
        tempoChanges = listOf(SongTempoChange(positionInSixteenths = 4.0, beatsPerMinute = 60f)),
      )

    assertEquals(3000L, song.durationMsAt(0.0, 8.0, 60f))
    assertEquals(1500L, song.durationMsAt(0.0, 8.0, 120f))
  }

  @Test
  fun testCreateSongTimeline() {
    // Create a simple sequence of notes with separate rests
    val notes =
      listOf(
        ShakuhachiNoteWithRegister(
          note = ShakuhachiNote.RO,
          register = ShakuhachiRegister.OTSU,
          // 1 second
          noteDuration = 1000,
        ),
        ShakuhachiNoteWithRegister(
          note = ShakuhachiNote.REST,
          register = ShakuhachiRegister.OTSU,
          // 0.5 second pause
          noteDuration = 500,
        ),
        ShakuhachiNoteWithRegister(
          note = ShakuhachiNote.TSU,
          register = ShakuhachiRegister.OTSU,
          // 1.5 seconds
          noteDuration = 1500,
        ),
        ShakuhachiNoteWithRegister(
          note = ShakuhachiNote.REST,
          register = ShakuhachiRegister.OTSU,
          // 0.25 second pause
          noteDuration = 250,
        ),
        ShakuhachiNoteWithRegister(
          note = ShakuhachiNote.RE,
          register = ShakuhachiRegister.OTSU,
          // 0.8 seconds
          noteDuration = 800,
        ),
      )

    val timeline = createSongTimeline(notes)

    // Verify the timeline has the correct number of events
    assertEquals(5, timeline.events.size) // 3 notes + 2 pauses

    // Verify first event (first note)
    val firstEvent = timeline.events[0]
    assertEquals(0L, firstEvent.time)
    assertEquals(1000L, firstEvent.duration)
    assertEquals(0, firstEvent.noteIndex)
    assertEquals(null, firstEvent.frequency)

    // Verify second event (first pause)
    val secondEvent = timeline.events[1]
    assertEquals(1000L, secondEvent.time) // Starts after first note ends
    assertEquals(500L, secondEvent.duration)
    assertEquals(null, secondEvent.noteIndex) // Pause has no note index
    assertEquals(null, secondEvent.frequency)

    // Verify third event (second note)
    val thirdEvent = timeline.events[2]
    assertEquals(1500L, thirdEvent.time) // Starts after first note + first pause
    assertEquals(1500L, thirdEvent.duration)
    assertEquals(2, thirdEvent.noteIndex)
    assertEquals(null, thirdEvent.frequency)

    // Verify total duration
    assertEquals(4050L, timeline.totalDuration) // 1000 + 500 + 1500 + 250 + 800
  }

  @Test
  fun explicitBreathOpportunityShortensSoundWithoutChangingWrittenOnsets() {
    val song =
      ShakuhachiSong(
        id = "breath-opportunity",
        title = "Breath opportunity",
        notes =
          listOf(
            ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, 8),
            ShakuhachiNoteWithRegister(ShakuhachiNote.REST, ShakuhachiRegister.OTSU, 0, breathPause = true),
            ShakuhachiNoteWithRegister(ShakuhachiNote.TSU, ShakuhachiRegister.OTSU, 4),
          ),
      )

    assertEquals(8.0, song.noteDurationInSixteenths(0))
    assertEquals(7.0, song.audibleNoteDurationInSixteenths(0))
    val timeline = createSongTimeline(song)
    assertEquals(listOf(0L, 8L, 8L), timeline.events.map { it.time })
    assertEquals(listOf(8L, 0L, 4L), timeline.events.map { it.duration })
    assertEquals(12L, timeline.totalDuration)

    val timedRestSong =
      song.copy(
        notes =
          listOf(
            song.notes[0],
            ShakuhachiNoteWithRegister(ShakuhachiNote.REST, ShakuhachiRegister.OTSU, 2),
            song.notes[2],
          ),
      )
    assertEquals(8.0, timedRestSong.audibleNoteDurationInSixteenths(0))
  }

  @Test
  fun phraseEndBreathIsTimedAsARestAndEmptyPhraseEndIsSkipped() {
    val notes =
      listOf(
        ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, 4),
        ShakuhachiNoteWithRegister(ShakuhachiNote.PHRASE_END, ShakuhachiRegister.OTSU, 8),
        ShakuhachiNoteWithRegister(ShakuhachiNote.PHRASE_END, ShakuhachiRegister.OTSU, 0),
        ShakuhachiNoteWithRegister(ShakuhachiNote.TSU, ShakuhachiRegister.OTSU, 4),
      )

    val events = createSongTimeline(notes).events

    assertEquals(3, events.size)
    assertEquals(4L, events[1].time)
    assertEquals(8L, events[1].duration)
    assertEquals(null, events[1].noteIndex)
    assertEquals(12L, events[2].time)
    assertEquals(3, events[2].noteIndex)
  }

  @Test
  fun testCreateSongTimelineWithNoPauses() {
    // Create notes with no pauses
    val notes =
      listOf(
        ShakuhachiNoteWithRegister(
          note = ShakuhachiNote.RO,
          register = ShakuhachiRegister.OTSU,
          noteDuration = 1000,
        ),
        ShakuhachiNoteWithRegister(
          note = ShakuhachiNote.TSU,
          register = ShakuhachiRegister.OTSU,
          noteDuration = 500,
        ),
      )

    val timeline = createSongTimeline(notes)

    // Should have only 2 events (no pauses)
    assertEquals(2, timeline.events.size)

    // Verify timing
    val firstEvent = timeline.events[0]
    val secondEvent = timeline.events[1]

    assertEquals(0L, firstEvent.time)
    assertEquals(1000L, firstEvent.duration)
    assertEquals(0, firstEvent.noteIndex)

    assertEquals(1000L, secondEvent.time) // Starts after first note
    assertEquals(500L, secondEvent.duration)
    assertEquals(1, secondEvent.noteIndex)
  }
}
