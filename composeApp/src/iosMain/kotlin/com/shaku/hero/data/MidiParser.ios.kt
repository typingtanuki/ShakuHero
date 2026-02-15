package com.shaku.hero.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import platform.Foundation.NSData
import platform.Foundation.NSString
import platform.Foundation.NSBundle
import platform.Foundation.NSFileManager
import platform.Foundation.NSUTF8StringEncoding

/**
 * iOS implementation of file reading for MIDI parser
 */
actual fun readFileAsBytes(filePath: String): ByteArray {
    try {
        // Try to load from main bundle resources
        val resourcePath = "midi/$filePath"
        val url = NSBundle.mainBundle.URLForResource(filePath, withExtension = "mid")
        
        if (url != null) {
            val data = NSData.dataWithContentsOfURL(url)
            return data?.toByteArray() ?: throw Exception("Failed to read data from URL")
        } else {
            throw Exception("File not found in bundle: $resourcePath")
        }
    } catch (e: Exception) {
        throw Exception("Failed to read MIDI file $filePath: ${e.message}")
    }
}

/**
 * iOS implementation of getting MIDI files from resources
 */
actual suspend fun getMidiFilesFromResources(): List<String> = withContext(Dispatchers.Default) {
    try {
        // Try to list files in the midi directory within the bundle
        val fileManager = NSFileManager.defaultManager()
        val bundle = NSBundle.mainBundle()
        
        // Get the path to the midi directory in the bundle
        val midiDirPath = bundle.pathForResource("midi", ofType = null)
        
        if (midiDirPath != null) {
            val contents = fileManager.contentsOfDirectoryAtPath(midiDirPath, error = null)
            
            if (contents != null) {
                val midiFiles = contents.filter { 
                    it.endsWith(".mid", ignoreCase = true)
                }.map { 
                    it.removeSuffix(".mid")
                }
                
                return@withContext midiFiles
            }
        }
        
        // Fallback: try to find individual MIDI files by name
        val fallbackFiles = listOf(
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
        
        // Filter to only files that actually exist in the bundle
        val existingFiles = fallbackFiles.filter { fileName ->
            bundle.pathForResource(fileName, ofType = "mid") != null
        }
        
        return@withContext if (existingFiles.isNotEmpty()) existingFiles else fallbackFiles
        
    } catch (e: Exception) {
        println("Error listing MIDI files from bundle: ${e.message}")
        // Fallback to hardcoded list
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
}

// Extension function to convert NSData to ByteArray
private fun NSData.toByteArray(): ByteArray {
    val bytes = ByteArray(this.length.toInt())
    this.getBytes(bytes, length = this.length)
    return bytes
}