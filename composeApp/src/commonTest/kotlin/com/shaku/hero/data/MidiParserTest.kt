package com.shaku.hero.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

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
  fun rejectsZeroPpqDivision() {
    val bytes = buildMidi(byteArrayOf(0x00, 0xFF.toByte(), 0x2F, 0x00))
    bytes[12] = 0
    bytes[13] = 0

    assertFailsWith<IllegalArgumentException> {
      midiParser(bytes).parseMidiFile("zero-division.mid")
    }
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
