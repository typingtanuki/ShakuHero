package com.shaku.hero.data

import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import java.io.ByteArrayInputStream
import javax.sound.midi.MidiSystem
import javax.sound.midi.ShortMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MidiFileExporterTest {
  @Test
  fun exportsMeasuredTimingPitchBendsAndExpressionToReadableMidi() {
    val firstNote =
      ShakuhachiNoteWithRegister(
        note = ShakuhachiNote.RO,
        register = ShakuhachiRegister.OTSU,
        noteDuration = 2,
        pitchBend = 0.5f,
        expression = 0.75f,
        volume = 0.7f,
        measuredDurationMs = 250L,
        expressionCurve =
          listOf(
            NoteExpressionPoint(positionInSixteenths = 0.0, pitchBend = 0.5f, expression = 0.75f),
            NoteExpressionPoint(positionInSixteenths = 1.0, pitchBend = 0.25f, expression = 0.5f),
          ),
      )
    val secondNote =
      ShakuhachiNoteWithRegister(
        note = ShakuhachiNote.TSU,
        register = ShakuhachiRegister.OTSU,
        noteDuration = 2,
        measuredDurationMs = 500L,
      )
    val song =
      ShakuhachiSong(
        id = "midi-export-test",
        title = "MIDI Export",
        notes = listOf(firstNote, secondNote),
        recommendedLength = ShakuhachiLength.L_1_8,
        initialTempoBpm = 120f,
      )

    val sequence = MidiSystem.getSequence(ByteArrayInputStream(MidiFileExporter.encode(song, 120f)))

    assertEquals(480, sequence.resolution)
    assertEquals(1, sequence.tracks.size)
    val track = sequence.tracks.single()
    val events = (0 until track.size()).map { index -> track.get(index) }
    val noteOns =
      events.filter { event ->
        val message = event.message as? ShortMessage
        message?.command == ShortMessage.NOTE_ON && message.data2 > 0
      }
    assertEquals(listOf(0L, 240L), noteOns.map { event -> event.tick })
    assertEquals(listOf(62, 65), noteOns.map { event -> (event.message as ShortMessage).data1 })

    val bendValues =
      events.mapNotNull { event ->
        val message = event.message as? ShortMessage
        if (message?.command == ShortMessage.PITCH_BEND) {
          event.tick to (message.data1 or (message.data2 shl 7))
        } else {
          null
        }
      }
    assertTrue(10240 in bendValues.map { bend -> bend.second })
    assertTrue(9216 in bendValues.map { bend -> bend.second })
    assertTrue(bendValues.any { bend -> bend.first == 240L && bend.second == 8192 })
    assertTrue(
      events.any { event ->
        val message = event.message as? ShortMessage
        message?.command == ShortMessage.CONTROL_CHANGE && message.data1 == 11 && message.data2 == 95
      },
    )
    assertTrue(events.any { event -> event.message is javax.sound.midi.MetaMessage && event.tick == 0L })
  }

  @Test
  fun exportsRestAsSilentMidiTime() {
    val song =
      ShakuhachiSong(
        id = "midi-export-rest-test",
        title = "Rest Timing",
        notes =
          listOf(
            note(ShakuhachiNote.RO, 2),
            note(ShakuhachiNote.REST, 1),
            note(ShakuhachiNote.TSU, 2),
          ),
      )

    val sequence = MidiSystem.getSequence(ByteArrayInputStream(MidiFileExporter.encode(song, 120f)))
    val noteOns =
      sequence.tracks.single().let { track ->
        (0 until track.size()).map { index -> track.get(index) }.filter { event ->
          val message = event.message as? ShortMessage
          message?.command == ShortMessage.NOTE_ON && message.data2 > 0
        }
      }

    assertEquals(listOf(0L, 360L), noteOns.map { event -> event.tick })
    assertFalse(noteOns.any { event -> event.tick == 240L })
  }

  private fun note(
    note: ShakuhachiNote,
    duration: Int,
  ): ShakuhachiNoteWithRegister =
    ShakuhachiNoteWithRegister(
      note = note,
      register = ShakuhachiRegister.OTSU,
      noteDuration = duration,
    )
}
