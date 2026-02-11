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
        val midiFiles = mutableListOf<String>()
        
        // For Android, check if MIDI files exist in assets or raw resources
        try {
            // Try to list files from assets/midi directory
            val assetManager = android.content.Context::class.java.getMethod("getAssets", null)
                .invoke(com.shaku.hero.MainActivity.currentContext) as android.content.res.AssetManager
            
            try {
                val fileList = assetManager.list("midi")
                if (fileList != null) {
                    for (fileName in fileList) {
                        if (fileName.endsWith(".mid")) {
                            midiFiles.add(fileName.removeSuffix(".mid"))
                        }
                    }
                }
            } catch (e: Exception) {
                // If midi directory doesn't exist, fall back to hardcoded list
                println("No MIDI files found in assets/midi: ${e.message}")
            }
        } catch (e: Exception) {
            println("Error accessing assets: ${e.message}")
        }
        
        // Fallback to hardcoded list if no files found
        if (midiFiles.isEmpty()) {
            return@withContext listOf(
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
        
        midiFiles
    }
}
