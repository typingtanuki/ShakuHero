package com.shaku.hero.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MidiByteReaderTest {
  @Test
  fun testReadByte() {
    val reader = MidiByteReader(byteArrayOf(0x01, 0xFF.toByte()))
    assertEquals(0x01, reader.readByte())
    assertEquals(0xFF, reader.readByte())
    assertFailsWith<IllegalArgumentException> { reader.readByte() }
  }

  @Test
  fun testReadShort() {
    val reader = MidiByteReader(byteArrayOf(0x12, 0x34))
    assertEquals(0x1234, reader.readShort())
  }

  @Test
  fun testReadInt() {
    val reader = MidiByteReader(byteArrayOf(0x12, 0x34, 0x56, 0x78.toByte()))
    assertEquals(0x12345678, reader.readInt())
  }

  @Test
  fun testReadVariableLengthQuantity() {
    // 0x7F -> 127
    assertEquals(127, MidiByteReader(byteArrayOf(0x7F)).readVariableLengthQuantity())
    // 0x81 0x00 -> 128
    assertEquals(128, MidiByteReader(byteArrayOf(0x81.toByte(), 0x00)).readVariableLengthQuantity())
    // 0xFF 0x7F -> 16383
    assertEquals(16383, MidiByteReader(byteArrayOf(0xFF.toByte(), 0x7F)).readVariableLengthQuantity())
    assertEquals(0x0FFFFFFF, MidiByteReader(byteArrayOf(0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0x7F)).readVariableLengthQuantity())
    assertFailsWith<IllegalArgumentException> {
      MidiByteReader(byteArrayOf(0x81.toByte(), 0x80.toByte(), 0x80.toByte(), 0x80.toByte())).readVariableLengthQuantity()
    }
  }

  @Test
  fun testReadString() {
    val reader = MidiByteReader("MThd".encodeToByteArray())
    assertEquals("MThd", reader.readString(4))
    assertFailsWith<IllegalArgumentException> { reader.readString(1) }
  }

  @Test
  fun testSkipAndPosition() {
    val reader = MidiByteReader(byteArrayOf(0, 1, 2, 3))
    reader.skip(2)
    assertEquals(2, reader.pos)
    assertEquals(2, reader.readByte())
    reader.setPosition(1)
    assertEquals(1, reader.readByte())
  }

  @Test
  fun testReadShortAtEndThrowsWithoutAdvancing() {
    val reader = MidiByteReader(byteArrayOf(0x12))
    assertFailsWith<IllegalArgumentException> { reader.readShort() }
    assertEquals(0, reader.pos)
  }

  @Test
  fun testReadIntAtEndThrowsWithoutAdvancing() {
    val reader = MidiByteReader(byteArrayOf(0x12, 0x34, 0x56))
    assertFailsWith<IllegalArgumentException> { reader.readInt() }
    assertEquals(0, reader.pos)
  }

  @Test
  fun testReadStringPastEndThrowsWithoutAdvancing() {
    val reader = MidiByteReader("ABC".encodeToByteArray())
    assertFailsWith<IllegalArgumentException> { reader.readString(10) }
    assertEquals(0, reader.pos)
  }

  @Test
  fun testSetPositionClamps() {
    val reader = MidiByteReader(byteArrayOf(0, 1, 2))
    reader.setPosition(-5)
    assertEquals(0, reader.pos)
    reader.setPosition(10)
    assertEquals(3, reader.pos)
  }

  @Test
  fun testCopyOfRangeClamps() {
    val reader = MidiByteReader(byteArrayOf(0, 1, 2, 3))
    assertEquals(byteArrayOf(0, 1).toList(), reader.copyOfRange(-2, 2).toList())
    assertEquals(byteArrayOf(2, 3).toList(), reader.copyOfRange(2, 10).toList())
  }

  @Test
  fun testGetRemainingInChunkClampsAtZero() {
    val reader = MidiByteReader(byteArrayOf(0, 1, 2, 3, 4))
    reader.setPosition(0)
    assertEquals(5, reader.getRemainingInChunk(0, 5))

    reader.setPosition(3)
    assertEquals(2, reader.getRemainingInChunk(0, 5))

    reader.setPosition(5)
    assertEquals(0, reader.getRemainingInChunk(0, 5))

    reader.setPosition(7)
    assertEquals(0, reader.getRemainingInChunk(0, 5))
  }

  @Test
  fun testHasMore() {
    val reader = MidiByteReader(byteArrayOf(0))
    assertTrue(reader.hasMore())
    reader.readByte()
    assertFalse(reader.hasMore())
  }
}
