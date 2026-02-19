package com.shaku.hero.data

import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * MIDI file parser for Shakuhachi songs
 *
 * This parser reads MIDI files and converts them to Shakuhachi notation.
 * The reference is a 1.8 shakuhachi (D4 = 293.66 Hz, MIDI note 50).
 */
object MidiShakuConverter {
    // Dynamically generate Shakuhachi note intervals from the reference (RO)
    private val shakuhachiIntervals: Map<ShakuhachiNoteWithRegister, Int> =
        ShakuhachiNote.allNotes.flatMap { note ->
            ShakuhachiRegister.allRegisters.map { register ->
                val interval = note.intervalFromRo + register.registerShift
                ShakuhachiNoteWithRegister(note, register) to interval
            }
        }.toMap()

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
                        // Convert MIDI notes to Shakuhachi notes with pauses
                        val shakuhachiNotes = convertMidiToShakuhachiNotes(track.notes)

                        if (shakuhachiNotes.isNotEmpty()) {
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
                                    notes = shakuhachiNotes,
                                    difficulty = 2, // Default difficulty for MIDI songs
                                    traditional = true,
                                    composer = null,
                                )

                            songs.add(song)
                        } else {
                            println("Skipping track '${track.name}' in file '$fileName' due to invalid notes")
                        }
                    }
                } catch (e: Exception) {
                    println("Error parsing MIDI file $fileName: ${e.message}")
                }
            }

            songs
        }

    /**
     * Convert MIDI notes to a list of Shakuhachi notes with proper pause durations.
     * Uses start times from MidiNote to calculate accurate silences between notes.
     */
    fun convertMidiToShakuhachiNotes(midiNotes: List<MidiNote>): List<ShakuhachiNoteWithRegister> {
        if (midiNotes.isEmpty()) return emptyList()
        val notes = mutableListOf<ShakuhachiNoteWithRegister>()

        // Sort notes by start time to ensure proper ordering
        val sortedNotes = midiNotes.sortedBy { it.startTime }

        var lowest = sortedNotes[0].midiNumber
        sortedNotes.forEach { note ->
            if (note.midiNumber < lowest) lowest = note.midiNumber
        }

        // Convert MIDI ticks to milliseconds for pause calculation
        // We need to determine the tempo and division from the MIDI file
        // For now, use reasonable defaults: 120 BPM (500ms per beat)
        val msPerBeat = 500L

        for (i in sortedNotes.indices) {
            val midiNote = sortedNotes[i]
            val shakuhachiBase = midiToShakuhachiNote(midiNote.midiNumber, lowest)

            // Calculate pauseDuration: time between end of this note and start of next note
            val thisEndTime = midiNote.startTime + midiNote.duration.toLong()
            val pause =
                if (i < sortedNotes.size - 1) {
                    val nextStartTime = sortedNotes[i + 1].startTime
                    // Calculate the gap in milliseconds
                    // Convert ticks to beats, then to milliseconds
                    // This is a simplification; proper conversion would need tempo info
                    ((nextStartTime - thisEndTime) * msPerBeat / 240.0).toLong()
                } else {
                    0L
                }

            notes.add(
                ShakuhachiNoteWithRegister(
                    note = shakuhachiBase.note,
                    register = shakuhachiBase.register,
                    pauseDuration = pause,
                ),
            )
        }
        return notes
    }

    /**
     * Convert a MIDI note number to Shakuhachi note
     */
    fun midiToShakuhachiNote(
        midiNumber: Int,
        reference: Int,
    ): ShakuhachiNoteWithRegister {
        // Calculate the interval from the reference note (D4 = MIDI 50)
        val interval = midiNumber - reference

        // Find the closest Shakuhachi note
        var closestNote: ShakuhachiNoteWithRegister? = null
        var minDifference = Int.MAX_VALUE

        shakuhachiIntervals.forEach { (note, intervalValue) ->
            val difference = kotlin.math.abs(interval - intervalValue)
            if (difference < minDifference) {
                minDifference = difference
                closestNote = note
            }
        }

        val foundNote: ShakuhachiNoteWithRegister? = closestNote
        if (foundNote == null) {
            throw Exception("No matching Shakuhachi note found for MIDI note $midiNumber (interval $interval)")
        }

        // Map note names to Japanese characters
        return foundNote
    }
}
