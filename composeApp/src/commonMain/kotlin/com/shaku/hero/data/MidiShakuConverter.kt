package com.shaku.hero.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * MIDI file parser for Shakuhachi songs
 *
 * This parser reads MIDI files and converts them to Shakuhachi notation.
 * The reference is a 1.8 shakuhachi (D4 = 293.66 Hz, MIDI note 50).
 */
object MidiShakuConverter {
    // Reference: 1.8 shakuhachi in Otsu register
    private const val REFERENCE_SHAKUHACHI_LENGTH = 1.8f
    private const val REFERENCE_FREQUENCY = 293.66f // D4
    private const val REFERENCE_MIDI_NOTE = 62 // MIDI note for D4

    // Shakuhachi note intervals from the reference (RO)
    private val shakuhachiIntervals =
        mapOf(
            NoteInfo("-", "乙") to -1,
            NoteInfo("ロ", "乙") to 0,
            NoteInfo("ツ", "乙") to 3,
            NoteInfo("レ", "乙") to 5,
            NoteInfo("チ", "乙") to 7,
            NoteInfo("リ", "乙") to 10,
            NoteInfo("ロ", "甲") to 12,
            NoteInfo("ツ", "甲") to 15,
            NoteInfo("レ", "甲") to 17,
            NoteInfo("チ", "甲") to 19,
            NoteInfo("リ", "甲") to 22,
            NoteInfo("ロ", "大甲") to 24,
            NoteInfo("ツ", "大甲") to 27,
            NoteInfo("レ", "大甲") to 29,
            NoteInfo("チ", "大甲") to 31,
            NoteInfo("リ", "大甲") to 34,
            NoteInfo("ロ", "大甲") to 36,
            NoteInfo("-", "大甲") to 37,
        )

    /**
     * Parse MIDI files from the midi directory and create Shakuhachi songs
     */
    suspend fun loadMidiSongs(): List<ShakuhachiSong> =
        withContext(Dispatchers.Default) {
            // Get MIDI files dynamically from resources
            val midiFiles = getMidiFilesFromResources()

            val songs = mutableListOf<ShakuhachiSong>()

            midiFiles.forEach { fileName ->
                try {
                    // Parse the MIDI file
                    val midiData = MidiParser.parseMidiFile("$fileName.mid")

                    // Determine song name from MIDI metadata or fallback to file name
                    val baseSongName =
                        midiData.songName?.takeIf { it.isNotBlank() }
                            ?: fileName.replace('-', ' ')

                    // Create a song for each track in the MIDI file
                    midiData.tracks.forEachIndexed { trackIndex, track ->
                        // Convert MIDI notes to Shakuhachi notation
                        val shakuhachiNotation = convertMidiToShakuhachi(track.notes)

                        if (!shakuhachiNotation.contains("-") && shakuhachiNotation.isNotEmpty()) {
                            // Create unique ID for this track
                            val trackId =
                                if (midiData.tracks.size > 1) "$fileName-track${trackIndex + 1}" else "midi_$fileName"

                            // Prefer instrument name, then track name, then fallback
                            val trackLabel =
                                when {
                                    track.instrumentName != null && track.instrumentName.isNotBlank() ->
                                        track.instrumentName
                                    track.name.isNotBlank() ->
                                        track.name.replace('-', ' ')
                                    else ->
                                        "Track ${trackIndex + 1}"
                                }

                            // Compose the title: Song name + track label if multiple tracks
                            val title =
                                if (midiData.tracks.size > 1) {
                                    "$baseSongName - $trackLabel"
                                } else {
                                    baseSongName
                                }

                            // Create song object for this track
                            val song =
                                ShakuhachiSong(
                                    id = "midi_$trackId",
                                    title = title,
                                    description = "MIDI song: $fileName",
                                    notation = shakuhachiNotation,
                                    difficulty = 2, // Default difficulty for MIDI songs
                                    traditional = true,
                                    composer = null,
                                )

                            songs.add(song)
                        } else {
                            println("Skipping track '${track.name}' in file '$fileName' due to invalid notation: $shakuhachiNotation")
                        }
                    }
                } catch (e: Exception) {
                    println("Error parsing MIDI file $fileName: ${e.message}")
                }
            }

            songs
        }

    /**
     * Convert MIDI notes to Shakuhachi notation
     */
    fun convertMidiToShakuhachi(midiNotes: List<MidiNote>): String {
        val notationBuilder = StringBuilder()

        var lowest = midiNotes[0].midiNumber
        var highest = midiNotes[0].midiNumber

        midiNotes.forEach { note ->
            if (note.midiNumber < lowest) lowest = note.midiNumber
            if (note.midiNumber > highest) highest = note.midiNumber
        }

        if (highest - lowest > 36) {
            println(
                "Warning: MIDI notes range from $lowest to $highest, which exceeds the 3 octave range of the Shakuhachi. Some notes may not be accurately represented.",
            )
            return "-"
        }

        midiNotes.forEach { note ->
            val shakuhachiNote = midiToShakuhachiNote(note.midiNumber, lowest)
            notationBuilder.append(shakuhachiNote.note)
            notationBuilder.append(shakuhachiNote.register)
        }

        return notationBuilder.toString()
    }

    /**
     * Convert a MIDI note number to Shakuhachi note
     */
    fun midiToShakuhachiNote(
        midiNumber: Int,
        reference: Int,
    ): NoteInfo {
        // Calculate the interval from the reference note (D4 = MIDI 50)
        val interval = midiNumber - reference

        // Find the closest Shakuhachi note
        var closestNote: NoteInfo? = null
        var minDifference = Int.MAX_VALUE

        shakuhachiIntervals.forEach { (note, intervalValue) ->
            val difference = kotlin.math.abs(interval - intervalValue)
            if (difference < minDifference) {
                minDifference = difference
                closestNote = note
            }
        }

        val foundNote: NoteInfo? = closestNote
        if (foundNote == null) {
            throw Exception("No matching Shakuhachi note found for MIDI note $midiNumber (interval $interval)")
        }

        if (foundNote.note === "-") {
            println(
                "Warning: MIDI note $midiNumber (interval $interval) does not correspond to a valid Shakuhachi note. Mapped to '-' (rest).",
            )
        }
        // Map note names to Japanese characters
        return foundNote
    }
}
