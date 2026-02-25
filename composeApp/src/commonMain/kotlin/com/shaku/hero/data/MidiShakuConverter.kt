package com.shaku.hero.data

import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlin.math.max
import kotlin.math.round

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
                ShakuhachiNoteWithRegister(note, register, 0, 0) to interval
            }
        }.toMap()

    fun processTrack(
        trackIndex: Int,
        track: MidiTrack,
        baseSongName: String,
    ): List<ShakuhachiSong> {
        // Convert MIDI notes to Shakuhachi notes with pauses
        val (cause, shakuhachiNotes) = convertMidiToShakuhachiNotes(track.notes, baseSongName, track.tempoBPM)
        if (cause != null) {
            println("Skipping track '${track.name}' in file '$baseSongName': $cause")
            return emptyList()
        }

        if (shakuhachiNotes.isEmpty()) {
            println("Skipping track '${track.name}' in file '$baseSongName': Blank")
            return emptyList()
        }

        // Create unique ID for this track
        val trackId = "${baseSongName}_track${trackIndex + 1}"

        // Prefer instrument name, then track name, then fallback
        val trackLabel =
            when {
                !track.instrumentName.isNullOrBlank() ->
                    track.instrumentName

                track.name.isNotBlank() ->
                    track.name.replace('-', ' ')

                else ->
                    "Track ${trackIndex + 1}"
            }

        // Compose the title: Song name + track label if multiple tracks
        val title = "$baseSongName - $trackLabel"

        // Create song object for this track
        return listOf(
            ShakuhachiSong(
                id = "midi_$trackId",
                title = title,
                notes = shakuhachiNotes,
                difficulty = computeSongComplexity(shakuhachiNotes),
            ),
        )
    }

    fun processFile(fileName: String): List<ShakuhachiSong> {
        val songs = mutableListOf<ShakuhachiSong>()
        try {
            // Parse the MIDI file
            val midiData = MidiParser.parseMidiFile("$fileName.mid")

            // Determine song name from MIDI metadata or fallback to file name
            val baseSongName =
                midiData.songName?.takeIf { it.isNotBlank() }
                    ?: fileName.replace('-', ' ')

            // Create a song for each track in the MIDI file
            midiData.tracks.forEachIndexed { trackIndex, track ->
                songs.addAll(processTrack(trackIndex, track, baseSongName))
            }
        } catch (e: Exception) {
            println("Error parsing MIDI file $fileName: ${e.message}")
        }
        return songs
    }

    /**
     * Parse MIDI files from the midi directory and create Shakuhachi songs
     */
    fun loadMidiSongs(): List<ShakuhachiSong> {
        // Get MIDI files dynamically from resources
        val midiFiles: List<String> = getMidiFilesFromResources()

        val songs = mutableListOf<ShakuhachiSong>()

        midiFiles.forEach { fileName ->
            songs.addAll(processFile(fileName))
        }

        return songs
    }

    /**
     * Convert MIDI notes to a list of Shakuhachi notes with proper pause durations.
     * Uses start times from MidiNote to calculate accurate silences between notes.
     */
    fun convertMidiToShakuhachiNotes(
        midiNotes: List<MidiNote>,
        baseSongName: String,
        tempoBPM: Float,
    ): Pair<String?, List<ShakuhachiNoteWithRegister>> {
        if (midiNotes.isEmpty()) return Pair("No notes in midi", emptyList())
        val notesVariations = mutableListOf<MutableList<ShakuhachiNoteWithRegister>>()

        // Sort notes by start time to ensure proper ordering
        val sortedNotes = midiNotes.sortedBy { it.startTimeMs }

        // Use MIDI 50 (D4) as the reference note for a 1.8 shakuhachi (RO)
        // This is the standard tuning for traditional shakuhachi music
        val referenceMidiNote = 50

        var lowest = sortedNotes[0].midiNumber
        var highest = sortedNotes[0].midiNumber
        sortedNotes.forEach { note ->
            if (note.midiNumber < lowest) lowest = note.midiNumber
            if (note.midiNumber > highest) highest = note.midiNumber
        }
        var earliest = sortedNotes[0].startTimeMs

        val shakuhachiRange =
            ShakuhachiRegister.DAI_KAN.registerShift * ShakuhachiNote.HI.intervalFromRo - ShakuhachiNote.RO_M.intervalFromRo
        val songRange = highest - lowest
        val start = 0
        val end = (shakuhachiRange - songRange)

        for (i in sortedNotes.indices) {
            val midiNote = sortedNotes[i]

            // Calculate when this note should start (in milliseconds from song beginning)
            val noteStartMs = midiNote.startTimeMs - earliest

            // Calculate pauseDuration: time to wait after this note ends before playing next note
            // This is the difference between next note's start time and current note's end time
            val thisEndTime = midiNote.startTimeMs + midiNote.durationMs - earliest
            val pause: Long =
                if (i < sortedNotes.size - 1) {
                    val nextStartTime = sortedNotes[i + 1].startTimeMs - earliest
                    // Calculate the gap in beats, then convert to milliseconds
                    max(0.0, nextStartTime.toDouble() - thisEndTime.toDouble()).toLong()
                } else {
                    1L
                }

            if (pause <= 0L) {
                return Pair("Polyphony detected", emptyList())
            }

            for (i in start..end) {
                while (notesVariations.size < i + 1) {
                    notesVariations.add(mutableListOf<ShakuhachiNoteWithRegister>())
                }

                val shakuhachiBase = midiToShakuhachiNote(midiNote.midiNumber, lowest + i)

                var entry: MutableList<ShakuhachiNoteWithRegister> = notesVariations[i]
                entry.add(
                    ShakuhachiNoteWithRegister(
                        note = shakuhachiBase.note,
                        register = shakuhachiBase.register,
                        noteDuration = midiNote.durationMs.toLong(),
                        pauseDuration = pause,
                    ),
                )
            }
        }

        var bestScore = 100000
        var best = emptyList<ShakuhachiNoteWithRegister>()
        for (entry in notesVariations) {
            val complexity = computeSongComplexity(entry)
            if (complexity < bestScore) {
                bestScore = complexity
                best = entry
            }
        }

        return Pair(null, best)
    }

    fun computeSongComplexity(notes: List<ShakuhachiNoteWithRegister>): Int {
        var complexity = 0
        var lastRegister: ShakuhachiRegister? = null
        var lastMode: String? = null

        for (note in notes) {
            if (lastRegister == null) {
                lastRegister = note.register
            }

            val noteMode =
                if (note.note.isDaiMeri()) {
                    "DM"
                } else if (note.note.isMeri()) {
                    "M"
                } else {
                    ""
                }
            if (lastMode == null) {
                lastMode = noteMode
            }

            if (lastRegister != note.register) {
                if (note.register === ShakuhachiRegister.KAN) {
                    complexity += 10
                } else if (note.register === ShakuhachiRegister.DAI_KAN) {
                    complexity += 100
                }
            }

            if (lastMode != noteMode) {
                if (noteMode == "DM") {
                    complexity += 10
                } else if (noteMode == "M") {
                    complexity += 3
                }
            }
        }

        return round(complexity.toDouble() / notes.size).toInt()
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

        val foundNote: ShakuhachiNoteWithRegister =
            closestNote
                ?: throw Exception("No matching Shakuhachi note found for MIDI note $midiNumber (interval $interval)")

        // Map note names to Japanese characters
        return foundNote
    }
}
