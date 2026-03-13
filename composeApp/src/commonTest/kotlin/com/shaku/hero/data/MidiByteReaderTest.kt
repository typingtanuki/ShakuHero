package com.shaku.hero.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MidiByteReaderTest {
  @Test
  fun testReadByte() {
    val reader = MidiByteReader(byteArrayOf(0x01, 0xFF.toByte()))
    assertEquals(0x01, reader.readByte())
    assertEquals(0xFF, reader.readByte())
    assertEquals(0, reader.readByte()) // EOF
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
  }

  @Test
  fun testReadString() {
    val reader = MidiByteReader("MThd".encodeToByteArray())
    assertEquals("MThd", reader.readString(4))
    assertEquals("", reader.readString(1))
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
  fun testHasMore() {
    val reader = MidiByteReader(byteArrayOf(0))
    assertTrue(reader.hasMore())
    reader.readByte()
    assertFalse(reader.hasMore())
  }
}
