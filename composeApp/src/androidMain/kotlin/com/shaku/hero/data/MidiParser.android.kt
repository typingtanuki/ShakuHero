package com.shaku.hero.data

import com.shaku.hero.AndroidContextHolder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * Android implementation of file reading for MIDI parser
 */
actual fun readFileAsBytes(filePath: String): ByteArray {
    try {
        // Get the Android context from the context holder
        val context = AndroidContextHolder.getContext()
        val assetManager = context.assets
        return assetManager.open("midi/$filePath").readBytes()
    } catch (e: IOException) {
        throw Exception("Failed to read MIDI file from assets: ${e.message}")
    }
}

/**
 * Android implementation of getting MIDI files from resources
 */
actual suspend fun getMidiFilesFromResources(): List<String> =
    withContext(Dispatchers.IO) {
        try {
            val context = AndroidContextHolder.getContext()
            val assetManager = context.assets

            // List all files in the midi directory
            val midiFiles =
                assetManager.list("midi")?.filter { it.endsWith(".mid") }?.map {
                    it.removeSuffix(".mid")
                } ?: emptyList()

            midiFiles
        } catch (e: IOException) {
            println("Error listing MIDI files from assets: ${e.message}")
            // Fallback to hardcoded list if asset listing fails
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
                "JPM029-YubeYonda",
            )
        }
    }
