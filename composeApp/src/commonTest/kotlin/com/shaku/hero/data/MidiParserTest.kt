package com.shaku.hero.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class MidiParserTest {
  @Test
  fun appliesTempoChangesAcrossAPlayingNote() {
    val track =
      byteArrayOf(
        0x00,
        0x90.toByte(),
        0x3C,
        0x64,
        0x83.toByte(),
        0x60,
        0xFF.toByte(),
        0x51,
        0x03,
        0x0F,
        0x42,
        0x40,
        0x83.toByte(),
        0x60,
        0x80.toByte(),
        0x3C,
        0x00,
        0x00,
        0xFF.toByte(),
        0x2F,
        0x00,
      )

    val parsedTrack = parseMidi(track).tracks.single()
    val note = parsedTrack.notes.single()

    assertEquals(0L, note.startTimeMs)
    assertEquals(1500, note.durationMs)
    assertEquals(8.0, note.durationInSixteenths)
  }

  @Test
  fun tempoOnlyTrackSetsTimingForOtherTracks() {
    val tempoTrack =
      byteArrayOf(
        0x00,
        0xFF.toByte(),
        0x51,
        0x03,
        0x07,
        0xA1.toByte(),
        0x20,
        0x83.toByte(),
        0x60,
        0xFF.toByte(),
        0x51,
        0x03,
        0x0F,
        0x42,
        0x40,
        0x00,
        0xFF.toByte(),
        0x2F,
        0x00,
      )
    val noteTrack =
      byteArrayOf(
        0x87.toByte(),
        0x40,
        0x90.toByte(),
        0x3C,
        0x64,
        0x83.toByte(),
        0x60,
        0x80.toByte(),
        0x3C,
        0x00,
        0x00,
        0xFF.toByte(),
        0x2F,
        0x00,
      )

    val parsed = parseMidi(tempoTrack, noteTrack)
    val note =
      parsed
        .tracks
        .single()
        .notes
        .single()

    assertEquals(1500L, note.startTimeMs)
    assertEquals(1000, note.durationMs)
    assertEquals(4.0, note.durationInSixteenths)
  }

  @Test
  fun parsesRunningStatusEventsWithoutRewindingPastTheTrackLimit() {
    val track =
      byteArrayOf(
        0x00,
        0x90.toByte(),
        0x3C,
        0x64,
        0x81.toByte(),
        0x70,
        0x3E,
        0x64,
        0x81.toByte(),
        0x70,
        0x80.toByte(),
        0x3C,
        0x00,
        0x81.toByte(),
        0x70,
        0x3E,
        0x00,
        0x00,
        0xFF.toByte(),
        0x2F,
        0x00,
      )

    val notes = parseMidi(track).tracks.single().notes

    assertEquals(2, notes.size)
    assertEquals(listOf(60, 62), notes.map { it.midiNumber })
    assertEquals(listOf(500, 500), notes.map { it.durationMs })
  }

  @Test
  fun sustainPedalExtendsANoteUntilPedalRelease() {
    val track =
      byteArrayOf(
        0x00,
        0xB0.toByte(),
        0x40,
        0x7F,
        0x00,
        0x90.toByte(),
        0x3C,
        0x64,
        0x81.toByte(),
        0x70,
        0x80.toByte(),
        0x3C,
        0x00,
        0x81.toByte(),
        0x70,
        0xB0.toByte(),
        0x40,
        0x00,
        0x00,
        0xFF.toByte(),
        0x2F,
        0x00,
      )

    val note =
      parseMidi(track)
        .tracks
        .single()
        .notes
        .single()

    assertEquals(500, note.durationMs)
    assertEquals(4.0, note.durationInSixteenths)
  }

  @Test
  fun conductorTrackMeterAndTempoChangesApplyToNoteTracks() {
    val conductorTrack =
      byteArrayOf(
        0x00,
        0xFF.toByte(),
        0x58,
        0x04,
        0x03,
        0x02,
        0x18,
        0x08,
        0x00,
        0xFF.toByte(),
        0x51,
        0x03,
        0x07,
        0xA1.toByte(),
        0x20,
        0x81.toByte(),
        0x70,
        0xFF.toByte(),
        0x51,
        0x03,
        0x0F,
        0x42,
        0x40,
        0x00,
        0xFF.toByte(),
        0x2F,
        0x00,
      )
    val noteTrack =
      byteArrayOf(
        0x00,
        0x90.toByte(),
        0x3C,
        0x64,
        0x83.toByte(),
        0x60,
        0x80.toByte(),
        0x3C,
        0x00,
        0x00,
        0xFF.toByte(),
        0x2F,
        0x00,
      )

    val track = parseMidi(conductorTrack, noteTrack).tracks.single()

    assertEquals(750, track.notes.single().durationMs)
    assertEquals(TimeSignature(3, 4), track.timeSignature)
    assertEquals(2, track.tempoChanges.size)
    assertEquals(1, track.timeSignatureChanges.size)
  }

  @Test
  fun recordsWithinNoteExpressionEvents() {
    val track =
      byteArrayOf(
        0x00,
        0x90.toByte(),
        0x3C,
        0x64,
        0x81.toByte(),
        0x70,
        0xE0.toByte(),
        0x7F,
        0x7F,
        0x00,
        0xB0.toByte(),
        0x01,
        0x7F,
        0x81.toByte(),
        0x70,
        0x80.toByte(),
        0x3C,
        0x00,
        0x00,
        0xFF.toByte(),
        0x2F,
        0x00,
      )

    val note =
      parseMidi(track)
        .tracks
        .single()
        .notes
        .single()

    assertEquals(0.0, note.expressionCurve.first().positionInSixteenths)
    assertEquals(2.0, note.expressionCurve[1].positionInSixteenths)
    assertTrue(note.expressionCurve.any { it.pitchBend != null })
    assertTrue(note.expressionCurve.any { it.vibrato == 1f })
  }

  @Test
  fun rejectsUnsupportedFormatAndInvalidFormatZeroTrackCount() {
    val unsupportedFormat = buildMidi(byteArrayOf(0x00, 0xFF.toByte(), 0x2F, 0x00))
    unsupportedFormat[9] = 3
    assertFailsWith<IllegalArgumentException> {
      midiParser(unsupportedFormat).parseMidiFile("unsupported-format.mid")
    }

    val invalidFormatZero = buildMidi(byteArrayOf(0x00, 0xFF.toByte(), 0x2F, 0x00))
    invalidFormatZero[9] = 0
    invalidFormatZero[11] = 2
    assertFailsWith<IllegalArgumentException> {
      midiParser(invalidFormatZero).parseMidiFile("format-zero.mid")
    }
  }

  @Test
  fun ignoresInvalidMidiTimeSignatureAndStillLoadsNotes() {
    val track =
      byteArrayOf(
        0x00,
        0xFF.toByte(),
        0x58,
        0x04,
        0x01,
        0x07,
        0x18,
        0x08,
        0x00,
        0x90.toByte(),
        0x3C,
        0x64,
        0x83.toByte(),
        0x60,
        0x80.toByte(),
        0x3C,
        0x00,
        0x00,
        0xFF.toByte(),
        0x2F,
        0x00,
      )

    val parsed = parseMidi(track)

    assertEquals(TimeSignature.COMMON_TIME, parsed.tracks.single().timeSignature)
    assertEquals(
      1,
      parsed.tracks
        .single()
        .notes.size,
    )
  }

  @Test
  fun rejectsSmpteDivisionInsteadOfAssumingPpq() {
    val bytes = buildMidi(byteArrayOf(0x00, 0xFF.toByte(), 0x2F, 0x00))
    bytes[12] = 0xE7.toByte() // -25 frames per second
    bytes[13] = 40

    val exception =
      assertFailsWith<IllegalArgumentException> {
        midiParser(bytes).parseMidiFile("smpte.mid")
      }
    assertTrue(exception.message.orEmpty().contains("SMPTE time division"))
  }

  @Test
  fun rejectsZeroPpqDivision() {
    val bytes = buildMidi(byteArrayOf(0x00, 0xFF.toByte(), 0x2F, 0x00))
    bytes[12] = 0
    bytes[13] = 0

    assertFailsWith<IllegalArgumentException> {
      midiParser(bytes).parseMidiFile("zero-division.mid")
    }
  }

  @Test
  fun parsesNotesIndependentlyAcrossTracksWithDifferentChunkLengths() {
    val firstTrack =
      byteArrayOf(
        0x00,
        0x90.toByte(),
        0x3C,
        0x64,
        0x81.toByte(),
        0x70,
        0x80.toByte(),
        0x3C,
        0x00,
        0x00,
        0xFF.toByte(),
        0x2F,
        0x00,
      )
    val secondTrack =
      byteArrayOf(
        0x00,
        0x91.toByte(),
        0x40,
        0x64,
        0x83.toByte(),
        0x60,
        0x80.toByte(),
        0x40,
        0x00,
        0x00,
        0xFF.toByte(),
        0x2F,
        0x00,
      )

    val tracks = parseMidi(firstTrack, secondTrack).tracks

    assertEquals(listOf(60, 64), tracks.map { it.notes.single().midiNumber })
    assertEquals(2, tracks.size)
  }

  @Test
  fun importSkipsUnsupportedControllerButStrictValidationRejectsIt() {
    val bytes =
      buildMidi(
        byteArrayOf(
          0x00,
          0x90.toByte(),
          60,
          64,
          0x00,
          0xB0.toByte(),
          0x43,
          80,
          0x0A,
          0x80.toByte(),
          60,
          0,
        ),
      )
    val parser = midiParser(bytes)

    assertEquals(1, parser.parseMidiFile("import.mid").notes.size)
    val error =
      assertFailsWith<IllegalArgumentException> {
        parser.parseMidiFile("bundled.mid", rejectUnsupportedFeatures = true)
      }
    assertTrue(error.message.orEmpty().contains("Control Change 67"))
  }

  @Test
  fun rejectsEventThatWouldReadIntoFollowingTrack() {
    val truncatedTrack = byteArrayOf(0x00, 0x90.toByte(), 0x3C)
    val followingTrack = byteArrayOf(0x00, 0x90.toByte(), 0x40, 0x00, 0x80.toByte(), 0x3C, 0x00)

    assertFailsWith<IllegalArgumentException> {
      parseMidi(truncatedTrack, followingTrack)
    }
  }

  @Test
  fun rejectsTrackChunkThatExtendsPastFile() {
    val bytes = buildMidi(byteArrayOf(0x00, 0xFF.toByte(), 0x2F, 0x00))
    bytes[21] = 20.toByte()

    assertFailsWith<Exception> {
      midiParser(bytes).parseMidiFile("truncated.mid")
    }
  }

  @Test
  fun skipsAncillaryChunkBeforeDeclaredMidiTrack() {
    val noteTrack =
      byteArrayOf(
        0x00,
        0x90.toByte(),
        60,
        100,
        0x83.toByte(),
        0x60,
        0x80.toByte(),
        60,
        0,
        0x00,
        0xFF.toByte(),
        0x2F,
        0,
      )
    val bytes = buildMidi(noteTrack).toMutableList()
    bytes.addAll(14, "JUNK".encodeToByteArray().toList() + byteArrayOf(0, 0, 0, 0).toList())

    val track = midiParser(bytes.toByteArray()).parseMidiFile("ancillary.mid").tracks.single()

    assertEquals(60, track.notes.single().midiNumber)
  }

  @Test
  fun programChangeAfterLastNoteDoesNotReplaceOnsetInstrument() {
    val noteTrack =
      byteArrayOf(
        0x00,
        0xC0.toByte(),
        73,
        0x00,
        0x90.toByte(),
        60,
        100,
        0x83.toByte(),
        0x60,
        0x80.toByte(),
        60,
        0,
        0x00,
        0xC0.toByte(),
        32,
        0x00,
        0xFF.toByte(),
        0x2F,
        0,
      )

    val track = parseMidi(noteTrack).tracks.single()

    assertEquals("Flute", track.instrumentName)
  }

  private fun parseMidi(vararg trackData: ByteArray): MidiData = midiParser(buildMidi(*trackData)).parseMidiFile("tempo.mid")

  private fun buildMidi(vararg trackData: ByteArray): ByteArray {
    val bytes = mutableListOf<Byte>()
    bytes.addAll("MThd".encodeToByteArray().toList())
    bytes.addAll(byteArrayOf(0, 0, 0, 6, 0, 1, 0, trackData.size.toByte(), 1, 0xE0.toByte()).toList())

    for (track in trackData) {
      bytes.addAll("MTrk".encodeToByteArray().toList())
      bytes.addAll(
        byteArrayOf(
          (track.size shr 24).toByte(),
          (track.size shr 16).toByte(),
          (track.size shr 8).toByte(),
          track.size.toByte(),
        ).toList(),
      )
      bytes.addAll(track.toList())
    }

    return bytes.toByteArray()
  }

  private fun midiParser(bytes: ByteArray) =
    MidiParser(
      object : MidiResourceReader {
        override fun getMidiFilesFromResources(): List<String> = emptyList()

        override fun readFileAsBytes(filePath: String): ByteArray = bytes
      },
    )
}
