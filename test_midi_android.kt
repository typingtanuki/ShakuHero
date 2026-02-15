/**
 * Test script to verify MIDI file loading on Android
 * This can be run in an Android environment to test the MIDI file access
 */

import com.shaku.hero.AndroidContextHolder
import com.shaku.hero.data.getMidiFilesFromResources
import com.shaku.hero.data.readFileAsBytes
import kotlinx.coroutines.runBlocking

fun main() {
    println("Testing MIDI file loading on Android...")
    
    // This would normally be called from MainActivity
    // AndroidContextHolder.initialize(applicationContext)
    
    try {
        // Test getting MIDI files list
        val midiFiles = runBlocking {
            getMidiFilesFromResources()
        }
        
        println("Found ${midiFiles.size} MIDI files:")
        midiFiles.forEach { fileName ->
            println("  - $fileName")
        }
        
        // Test reading a specific MIDI file
        if (midiFiles.isNotEmpty()) {
            val testFile = midiFiles[0]
            println("\nTesting reading file: $testFile")
            
            try {
                val fileBytes = readFileAsBytes("$testFile.mid")
                println("Successfully read ${fileBytes.size} bytes from $testFile")
                
                // Check if it looks like a valid MIDI file
                if (fileBytes.size >= 4) {
                    val signature = String(fileBytes.copyOfRange(0, 4))
                    println("MIDI signature: $signature")
                    if (signature == "MThd") {
                        println("✓ Valid MIDI file signature found")
                    } else {
                        println("✗ Invalid MIDI file signature")
                    }
                }
            } catch (e: Exception) {
                println("Error reading file $testFile: ${e.message}")
            }
        }
        
        println("\nMIDI file loading test completed!")
        
    } catch (e: Exception) {
        println("Error during MIDI file loading test: ${e.message}")
        e.printStackTrace()
    }
}