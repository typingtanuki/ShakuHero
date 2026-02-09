package com.shaku.hero.data

import java.io.File

/**
 * Android implementation of file reading for MIDI parser
 */
actual fun readFileAsBytes(filePath: String): ByteArray {
    try {
        val file = File(filePath)
        return file.readBytes()
    } catch (e: Exception) {
        throw Exception("Failed to read MIDI file: ${e.message}")
    }
}