package com.shaku.hero.data

/**
 * Utility class for reading MIDI byte data
 */
class MidiByteReader(private val bytes: ByteArray) {
    var pos: Int = 0
        private set

    val size: Int get() = bytes.size

    fun skip(n: Int) {
        pos += n
    }

    fun setPosition(newPos: Int) {
        pos = newPos
    }

    fun readByte(): Int = bytes[pos++].toInt() and 0xFF

    fun readShort(): Int {
        val value = ((bytes[pos].toInt() and 0xFF) shl 8) or
                (bytes[pos + 1].toInt() and 0xFF)
        pos += 2
        return value
    }

    fun readInt(): Int {
        val value = ((bytes[pos].toInt() and 0xFF) shl 24) or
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
            if (byte and 0x80 == 0) break
        }
        return value
    }

    fun readString(length: Int): String {
        val str = bytes.copyOfRange(pos, pos + length).decodeToString()
        pos += length
        return str
    }

    fun copyOfRange(start: Int, end: Int): ByteArray = bytes.copyOfRange(start, end)

    fun hasMore(): Boolean = pos < bytes.size

    fun getRemainingInChunk(chunkStart: Int, chunkSize: Int): Int {
        return (chunkStart + chunkSize) - pos
    }
}
