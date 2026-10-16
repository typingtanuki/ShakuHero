package com.shaku.hero.data

/**
 * Utility class for reading MIDI byte data
 */
class MidiByteReader(
  private val bytes: ByteArray,
) {
  var pos: Int = 0
    private set

  private var limit: Int = bytes.size

  val size: Int get() = bytes.size

  fun setLimit(newLimit: Int) {
    require(newLimit in 0..bytes.size) { "Invalid MIDI read limit: $newLimit" }
    limit = newLimit
  }

  fun skip(n: Int) {
    val newPos = pos.toLong() + n
    require(n >= 0 && newPos <= limit) { "Unexpected end of MIDI data at offset $pos" }
    setPosition(newPos.toInt())
  }

  fun setPosition(newPos: Int) {
    pos =
      if (newPos < 0 || newPos > limit) {
        // Protect against negative positions or skipping way past EOF
        newPos.coerceIn(0, bytes.size)
      } else {
        newPos
      }
  }

  fun readByte(): Int {
    require(pos < limit) { "Unexpected end of MIDI data at offset $pos" }
    return bytes[pos++].toInt() and 0xFF
  }

  fun readShort(): Int {
    require(pos + 1 < limit) { "Unexpected end of MIDI data at offset $pos" }
    val value =
      ((bytes[pos].toInt() and 0xFF) shl 8) or
        (bytes[pos + 1].toInt() and 0xFF)
    pos += 2
    return value
  }

  fun readInt(): Int {
    require(pos + 3 < limit) { "Unexpected end of MIDI data at offset $pos" }
    val value =
      ((bytes[pos].toInt() and 0xFF) shl 24) or
        ((bytes[pos + 1].toInt() and 0xFF) shl 16) or
        ((bytes[pos + 2].toInt() and 0xFF) shl 8) or
        (bytes[pos + 3].toInt() and 0xFF)
    pos += 4
    return value
  }

  fun readVariableLengthQuantity(): Int {
    var value = 0
    for (i in 0..3) {
      val byte = readByte()
      value = (value shl 7) or (byte and 0x7F)
      if (byte and 0x80 == 0) return value
    }
    throw IllegalArgumentException("Invalid MIDI variable-length quantity: exceeds four bytes")
  }

  fun readString(length: Int): String {
    if (length <= 0) return ""
    require(length <= limit - pos) { "Unexpected end of MIDI data at offset $pos" }
    val safeLength = length.coerceAtMost(limit - pos)
    if (safeLength <= 0) return ""

    val str = bytes.copyOfRange(pos, pos + safeLength).decodeToString()
    pos += safeLength
    return str
  }

  fun copyOfRange(
    start: Int,
    end: Int,
  ): ByteArray {
    val safeStart = start.coerceIn(0, bytes.size)
    val safeEnd = end.coerceIn(safeStart, bytes.size)
    return bytes.copyOfRange(safeStart, safeEnd)
  }

  fun hasMore(): Boolean = pos < limit

  fun getRemainingInChunk(
    chunkStart: Int,
    chunkSize: Int,
  ): Int {
    val end = chunkStart + chunkSize
    return (end - pos).coerceAtLeast(0)
  }
}
