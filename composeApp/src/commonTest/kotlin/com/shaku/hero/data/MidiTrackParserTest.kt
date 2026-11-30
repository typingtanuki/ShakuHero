package com.shaku.hero.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class MidiTrackParserTest {
  @Test
  fun testParseSimpleNote() {
    // Delta 0, Note On (0x90), Note 60 (0x3C), Velocity 64 (0x40)
    // Delta 480, Note Off (0x80), Note 60 (0x3C), Velocity 0 (0x00)
    val bytes =
      byteArrayOf(
        0x00,
        0x90.toByte(),
        0x3C,
        0x40,
        0x81.toByte(),
        0x70.toByte(),
        0x80.toByte(),
        0x3C,
        0x00,
      )
    // 0x81 0x70 is 240 in VLQ? No. 1*128 + 112 = 240.
    // Wait, 0x81 0x70 -> (1 << 7) | 0x70 = 128 + 112 = 240.

    val reader = MidiByteReader(bytes)
    val parser = MidiTrackParser(reader, 480) // 480 ticks per quarter note
    val result = parser.parse(0, bytes.size)

    val notes = result.notesByChannel[0]
    assertNotNull(notes)
    assertEquals(1, notes.size)
    assertEquals(60, notes[0].midiNumber)
    assertEquals(0L, notes[0].startTimeMs)
    // 240 ticks at 120bpm (500ms/quarter) is 250ms.
    // formula: (ticks * tempo) / (division * 1000)
    // (240 * 500,000) / (480 * 1000) = 120,000,000 / 480,000 = 12000 / 48 = 250ms.
    assertEquals(250, notes[0].durationMs)
  }

  @Test
  fun preservesOneTickNoteWhenRoundedMillisecondsAreZero() {
    val bytes =
      byteArrayOf(
        0x00,
        0x90.toByte(),
        60,
        127,
        0x01,
        0x80.toByte(),
        60,
        0,
      )

    val note = MidiTrackParser(MidiByteReader(bytes), 1920).parse(0, bytes.size).notesByChannel[0]?.single()

    assertNotNull(note)
    assertEquals(0, note.durationMs)
    assertEquals(0L, note.startTick)
    assertEquals(1L, note.endTick)
    assertEquals(4.0 / 1920.0, note.durationInSixteenths)
  }

  @Test
  fun rejectsNoteDurationsExceedingIntMilliseconds() {
    val bytes = mutableListOf<Byte>()
    bytes.addAll(byteArrayOf(0x00, 0x90.toByte(), 0x3C, 0x40).toList())
    repeat(9) {
      bytes.addAll(byteArrayOf(0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0x7F).toList())
      bytes.addAll(byteArrayOf(0x00, 0xFF.toByte(), 0x01, 0x00).toList())
    }
    bytes.addAll(byteArrayOf(0x00, 0x80.toByte(), 0x3C, 0x00).toList())
    bytes.addAll(byteArrayOf(0x00, 0xFF.toByte(), 0x2F, 0x00).toList())

    assertFailsWith<IllegalArgumentException> {
      MidiTrackParser(MidiByteReader(bytes.toByteArray()), 480).parse(0, bytes.size)
    }
  }

  @Test
  fun testParseTempoChange() {
    val bytes =
      byteArrayOf(
        0x00,
        0xFF.toByte(),
        0x51,
        0x03,
        0x07.toByte(),
        0xA1.toByte(),
        0x20.toByte(),
        // 0x07A120 = 500,000 (120 BPM)
      )
    val reader = MidiByteReader(bytes)
    val parser = MidiTrackParser(reader, 480)
    val result = parser.parse(0, bytes.size)

    assertEquals(120.0f, result.tempoBPM)
  }

  @Test
  fun testParseTrackName() {
    val name = "Test Track"
    val nameBytes = name.encodeToByteArray()
    val bytes = mutableListOf<Byte>()
    bytes.add(0x00) // Delta
    bytes.add(0xFF.toByte()) // Meta
    bytes.add(0x03) // Track Name
    bytes.add(nameBytes.size.toByte()) // Length
    bytes.addAll(nameBytes.toList())

    val reader = MidiByteReader(bytes.toByteArray())
    val parser = MidiTrackParser(reader, 480)
    val result = parser.parse(0, bytes.size)

    assertEquals(name, result.trackName)
  }

  @Test
  fun sustainPedalExtendsNoteUntilReleased() {
    val bytes =
      byteArrayOf(
        0x00,
        0x90.toByte(),
        60,
        64,
        0x0A,
        0xB0.toByte(),
        0x40,
        127,
        0x0A,
        0x80.toByte(),
        60,
        0,
        0x14,
        0xB0.toByte(),
        0x40,
        0,
      )

    val result = MidiTrackParser(MidiByteReader(bytes), 480).parse(0, bytes.size)

    assertEquals(1, result.notesByChannel[0]?.size)
    assertEquals(1.0 / 3.0, result.notesByChannel[0]?.single()?.durationInSixteenths)
  }

  @Test
  fun sustainPreservesControllerAndPitchBendChangesAfterNoteOff() {
    val bytes =
      byteArrayOf(
        0x00,
        0x90.toByte(),
        60,
        64,
        0x00,
        0xB0.toByte(),
        0x40,
        127,
        0x0A,
        0x80.toByte(),
        60,
        0,
        0x0A,
        0xB0.toByte(),
        0x01,
        127,
        0x00,
        0xE0.toByte(),
        0,
        96,
        0x0A,
        0xB0.toByte(),
        0x40,
        0,
      )

    val note = MidiTrackParser(MidiByteReader(bytes), 480).parse(0, bytes.size).notesByChannel[0]?.single()

    assertNotNull(note)
    assertTrue(note.expressionCurve.any { it.vibrato == 1.0f })
    assertTrue(note.expressionCurve.any { it.pitchBend == 1.0f })
    assertEquals(0.25, note.durationInSixteenths)
  }

  @Test
  fun expressionChangesAreRecordedAtTheirNotePositions() {
    val bytes =
      byteArrayOf(
        0x00,
        0x90.toByte(),
        60,
        64,
        0x0A,
        0xB0.toByte(),
        0x01,
        127,
        0x0A,
        0x80.toByte(),
        60,
        0,
      )

    val note = MidiTrackParser(MidiByteReader(bytes), 480).parse(0, bytes.size).notesByChannel[0]?.single()

    assertEquals(1.0f, note?.expressionCurve?.last()?.vibrato)
    assertEquals(1.0 / 12.0, note?.expressionCurve?.last()?.positionInSixteenths)
  }

  @Test
  fun breathControllerChangesNoteExpression() {
    val bytes =
      byteArrayOf(
        0x00,
        0x90.toByte(),
        60,
        64,
        0x0A,
        0xB0.toByte(),
        0x02,
        64,
        0x0A,
        0x80.toByte(),
        60,
        0,
      )

    val note = MidiTrackParser(MidiByteReader(bytes), 480).parse(0, bytes.size).notesByChannel[0]?.single()

    assertEquals(64f / 127f, note?.expressionCurve?.last()?.expression ?: 0f, 0.001f)
  }

  @Test
  fun pitchBendUsesConfiguredRpnRange() {
    val bytes =
      byteArrayOf(
        0x00,
        0xB0.toByte(),
        0x65,
        0,
        0x00,
        0xB0.toByte(),
        0x64,
        0,
        0x00,
        0xB0.toByte(),
        0x06,
        12,
        0x00,
        0xB0.toByte(),
        0x26,
        0,
        0x00,
        0x90.toByte(),
        60,
        64,
        0x00,
        0xE0.toByte(),
        0,
        96,
        0x0A,
        0x80.toByte(),
        60,
        0,
      )

    val note = MidiTrackParser(MidiByteReader(bytes), 480).parse(0, bytes.size).notesByChannel[0]?.single()

    assertEquals(6f, note?.pitchBend ?: 0f, 0.001f)
  }

  @Test
  fun fineTuningRpnAdjustsNotePitch() {
    val bytes =
      byteArrayOf(
        0x00,
        0xB0.toByte(),
        0x65,
        0,
        0x00,
        0xB0.toByte(),
        0x64,
        1,
        0x00,
        0xB0.toByte(),
        0x06,
        72,
        0x00,
        0xB0.toByte(),
        0x26,
        0,
        0x00,
        0x90.toByte(),
        60,
        64,
        0x0A,
        0x80.toByte(),
        60,
        0,
      )

    val note = MidiTrackParser(MidiByteReader(bytes), 480).parse(0, bytes.size).notesByChannel[0]?.single()

    assertEquals(0.125f, note?.pitchBend ?: 0f, 0.001f)
  }

  @Test
  fun channelVolumeAndExpressionMultiplyIndependently() {
    val bytes =
      byteArrayOf(
        0x00,
        0xB0.toByte(),
        0x07,
        64,
        0x00,
        0xB0.toByte(),
        0x0B,
        32,
        0x00,
        0x90.toByte(),
        60,
        64,
        0x0A,
        0xB0.toByte(),
        0x07,
        127,
        0x0A,
        0xB0.toByte(),
        0x0B,
        127,
        0x0A,
        0x80.toByte(),
        60,
        0,
      )

    val note = MidiTrackParser(MidiByteReader(bytes), 480).parse(0, bytes.size).notesByChannel[0]?.single()

    assertEquals(64f / 127f * 32f / 127f, note?.expression ?: 0f, 0.001f)
    assertEquals(64f / 127f * 32f / 127f, note?.expressionCurve?.get(0)?.expression ?: 0f, 0.001f)
    assertEquals(32f / 127f, note?.expressionCurve?.get(1)?.expression ?: 0f, 0.001f)
    assertEquals(1f, note?.expressionCurve?.last()?.expression)
  }

  @Test
  fun testParseControllers() {
    val bytes =
      byteArrayOf(
        0x00,
        0xB0.toByte(),
        0x01,
        0x7F, // Modulation (Vibrato) max
        0x00,
        0x90.toByte(),
        0x3C,
        0x40, // Note On
        0x40,
        0x80.toByte(),
        0x3C,
        0x00, // Note Off
      )
    val reader = MidiByteReader(bytes)
    val parser = MidiTrackParser(reader, 480)
    val result = parser.parse(0, bytes.size)

    val note = result.notesByChannel[0]?.get(0)
    assertNotNull(note)
    assertEquals(1.0f, note.vibrato)
  }
}
