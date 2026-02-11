package com.shaku.hero.data

import java.io.File
import java.io.FileInputStream
import java.util.jar.JarFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths

/**
 * JVM implementation of file reading for MIDI parser
 */
actual fun readFileAsBytes(filePath: String): ByteArray {
    try {
        // First try to load from classpath (resources)
        val resourcePath = "midi/$filePath"
        val resourceStream = MidiParser::class.java.getResourceAsStream(resourcePath)
        
        if (resourceStream != null) {
            return resourceStream.readBytes()
        }
        
        // Fallback to file system - try multiple locations
        var file = File(filePath)
        if (!file.exists()) {
            // Try in the resources directory (source location)
            val resourcesDir = File("src/commonMain/resources/midi/")
            if (resourcesDir.exists()) {
                file = File(resourcesDir, filePath)
                if (file.exists()) {
                    return file.readBytes()
                }
            }
            
            // Try in the build resources directory
            val buildResourcesDir = File("build/resources/main/midi/")
            if (buildResourcesDir.exists()) {
                file = File(buildResourcesDir, filePath)
                if (file.exists()) {
                    return file.readBytes()
                }
            }
        }
        
        // If we get here and file doesn't exist, throw a better error
        if (!file.exists()) {
            throw Exception("File not found: ${file.absolutePath}")
        }
        
        return file.readBytes()
    } catch (e: Exception) {
        throw Exception("Failed to read MIDI file $filePath: ${e.message}")
    }
}

/**
 * JVM implementation of getting MIDI files from resources
 */
actual suspend fun getMidiFilesFromResources(): List<String> {
    return withContext(Dispatchers.IO) {
        val midiFiles = mutableListOf<String>()
        
        // Try to find MIDI files in the classpath using classloader
        try {
            val classLoader = MidiParser::class.java.classLoader
            val resourceUrl = classLoader.getResource("midi/")
            
            if (resourceUrl != null) {
                val protocol = resourceUrl.protocol
                
                if ("file" == protocol) {
                    // Running from filesystem - can access as directory
                    val resourcePath = Paths.get(resourceUrl.toURI())
                    if (Files.exists(resourcePath)) {
                        Files.list(resourcePath).forEach { path ->
                            if (path.toString().endsWith(".mid")) {
                                val fileName = path.getFileName().toString()
                                midiFiles.add(fileName.removeSuffix(".mid"))
                            }
                        }
                    }
                } else if ("jar" == protocol) {
                    // Running from JAR - need to list resources differently
                    val prefix = "midi/"
                    val resourceStream = classLoader.getResources(prefix)
                    
                    while (resourceStream.hasMoreElements()) {
                        val url = resourceStream.nextElement()
                        if ("jar" == url.protocol) {
                            // Extract JAR file path
                            val jarPath = url.path.substring(5, url.path.indexOf("!/"))
                            val jarFile = File(jarPath)
                            
                            try {
                                JarFile(jarFile).use { jar ->
                                    val entries = jar.entries()
                                    while (entries.hasMoreElements()) {
                                        val entry = entries.nextElement()
                                        if (!entry.isDirectory && entry.name.startsWith(prefix) && entry.name.endsWith(".mid")) {
                                            val fileName = entry.name.substring(prefix.length)
                                            midiFiles.add(fileName.removeSuffix(".mid"))
                                        }
                                    }
                                }
                            } catch (e: Exception) {
                                println("Error reading JAR entries: ${e.message}")
                            }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            println("Error reading MIDI resources from classpath: ${e.message}")
            e.printStackTrace()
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
