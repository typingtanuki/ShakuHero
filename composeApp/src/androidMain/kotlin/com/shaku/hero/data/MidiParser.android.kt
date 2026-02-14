package com.shaku.hero.data

import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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

/**
 * Android implementation of getting MIDI files from resources
 */
actual suspend fun getMidiFilesFromResources(): List<String> {
    return withContext(Dispatchers.IO) {
        // Return hardcoded list of MIDI files
        // In a production app, you'd want to access the AssetManager properly
        listOf(
            "J95000-Banzai-Bushi",
            "J95000-YanresoHoi",
            "J95002-Noue-Bushi",
            "J95002-UmewaSaitaka",
            "J95004-Doujan",
            "J95004-Saakorasa",
            "J95006-ChidoriMeimei",
            "J95010-NisshinDanpan",
            "J95014-Shashari",
            "J95014-Soushi-Bushi",
            "J95016-Shigin-Cho",
            "JPM001-GonbeGaTanemaku",
            "JPM004-Toka-Ebisu",
            "JPM007-O-Edo-Nihonbashi",
            "JPM009-Suiryo-Bushi",
            "JPM013-Riukiu-Bushi",
            "JPM016-SedoNoDanbatake",
            "JPM021-Inshu-Inaba",
            "JPM024-Kappore",
            "JPM029-YubeYonda"
        )
    }
}
