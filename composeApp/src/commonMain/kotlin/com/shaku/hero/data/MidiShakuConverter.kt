package com.shaku.hero.data

import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.round

/**
 * MIDI file parser for Shakuhachi songs
 *
 * This parser reads MIDI files and converts them to Shakuhachi notation.
 * The reference is a 1.8 shakuhachi (D4 = 293.66 Hz, MIDI note 50).
 */
object MidiShakuConverter {
    // Valid durations in 16th notes
    private val validNoteDurations = listOf(1, 2, 4, 8, 16)
    private val validPauseDurations = listOf(0, 1, 2, 4, 8, 16)

    // Dynamically generate Shakuhachi note intervals from the reference (RO)
    private val shakuhachiIntervals: Map<ShakuhachiNoteWithRegister, Int> =
        ShakuhachiNote.allNotes.flatMap { note ->
            ShakuhachiRegister.allRegisters.map { register ->
                val interval = note.intervalFromRo + register.registerShift
                ShakuhachiNoteWithRegister(note, register, 0, 0) to interval
            }
        }.toMap()

    private fun quantizeNoteDuration(duration16th: Double): Int {
        return validNoteDurations.minByOrNull { abs(it - duration16th) } ?: 1
    }

    private fun quantizePauseDuration(duration16th: Double): Int {
        return validPauseDurations.minByOrNull { abs(it - duration16th) } ?: 0
    }

    fun processTrack(
        trackIndex: Int,
        track: MidiTrack,
        baseSongName: String,
        isSingleTrack: Boolean,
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

        // Compose the title: Song name only if single track, otherwise song name + track label
        val title =
            if (isSingleTrack) {
                baseSongName
            } else {
                "$baseSongName - $trackLabel"
            }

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
            // First pass: count how many tracks will produce valid songs
            var validTrackCount = 0
            midiData.tracks.forEach { track ->
                val (cause, shakuhachiNotes) = convertMidiToShakuhachiNotes(track.notes, baseSongName, track.tempoBPM)
                if (cause == null && shakuhachiNotes.isNotEmpty()) {
                    validTrackCount++
                }
            }

            // Second pass: process tracks with the correct isSingleTrack flag
            val isSingleTrack = validTrackCount == 1
            midiData.tracks.forEachIndexed { trackIndex, track ->
                songs.addAll(processTrack(trackIndex, track, baseSongName, isSingleTrack))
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
     * Candidate generation now allows any Shakuhachi note as reference for the first MIDI note.
     */
    fun convertMidiToShakuhachiNotes(
        midiNotes: List<MidiNote>,
        baseSongName: String,
        tempoBPM: Float,
    ): Pair<String?, List<ShakuhachiNoteWithRegister>> {
        if (midiNotes.isEmpty()) return Pair("No notes in midi", emptyList())

        // Sort notes by start time to ensure proper ordering
        val sortedNotes = midiNotes.sortedBy { it.startTimeMs }
        val earliest = sortedNotes[0].startTimeMs

        // Calculate ms per 16th note
        val msPer16th = (60000.0 / tempoBPM / 4.0)

        var bestScore = Int.MAX_VALUE
        var bestCandidate: List<ShakuhachiNoteWithRegister> = emptyList()
        var invalidReason: String? = null

        for (startNote in shakuhachiIntervals.keys) {
            val candidate = mutableListOf<ShakuhachiNoteWithRegister>()
            val pause0Ms: Long =
                if (sortedNotes.size > 1) {
                    val nextStartTime = sortedNotes[1].startTimeMs - earliest
                    val thisEndTime = sortedNotes[0].startTimeMs + sortedNotes[0].durationMs - earliest
                    max(0.0, nextStartTime.toDouble() - thisEndTime.toDouble()).toLong()
                } else {
                    0L
                }
            if (pause0Ms < 0L) {
                invalidReason = "Polyphony detected"
                continue
            }
            val noteDuration16th = quantizeNoteDuration(sortedNotes[0].durationMs / msPer16th)
            val pauseDuration16th = quantizePauseDuration(pause0Ms / msPer16th)
            candidate.add(
                ShakuhachiNoteWithRegister(
                    note = startNote.note,
                    register = startNote.register,
                    noteDuration = noteDuration16th,
                    pauseDuration = pauseDuration16th,
                ),
            )
            var valid = true
            var lastMidi = sortedNotes[0].midiNumber
            var lastShakuInterval = shakuhachiIntervals[startNote]!!

            for (i in 1 until sortedNotes.size) {
                val midiInterval = sortedNotes[i].midiNumber - lastMidi
                val nextInterval = lastShakuInterval + midiInterval
                val possibleNotes = shakuhachiIntervals.filter { it.value == nextInterval }.keys

                // Prefer non-meri notes
                val preferred =
                    possibleNotes.filter { !it.note.isMeri() && !it.note.isDaiMeri() }
                        .ifEmpty { possibleNotes.filter { !it.note.isDaiMeri() } }
                        .ifEmpty { possibleNotes }

                val nextNote = preferred.firstOrNull()
                // Range check: OTSU RO (lowest) to DAI_KAN HI (highest)
                val minInterval = ShakuhachiRegister.OTSU.registerShift + ShakuhachiNote.RO.intervalFromRo
                val maxInterval = ShakuhachiRegister.DAI_KAN.registerShift + ShakuhachiNote.HI.intervalFromRo
                if (nextNote == null) {
                    invalidReason = "No valid Shakuhachi note for interval"
                    valid = false
                    break
                }
                if (nextInterval < minInterval || nextInterval > maxInterval) {
                    invalidReason = "Note out of shakuhachi range"
                    valid = false
                    break
                }

                val thisEndTime = sortedNotes[i].startTimeMs + sortedNotes[i].durationMs - earliest
                val pause: Long =
                    if (i < sortedNotes.size - 1) {
                        val nextStartTime = sortedNotes[i + 1].startTimeMs - earliest
                        max(0.0, nextStartTime.toDouble() - thisEndTime.toDouble()).toLong()
                    } else {
                        1L
                    }
                if (pause <= 0L) {
                    invalidReason = "Polyphony detected"
                    valid = false
                    break
                }

                // Convert ms to 16th notes for note and pause
                val noteDuration16th = quantizeNoteDuration(sortedNotes[i].durationMs / msPer16th)
                val pauseDuration16th = quantizePauseDuration(pause / msPer16th)
                candidate.add(
                    ShakuhachiNoteWithRegister(
                        note = nextNote.note,
                        register = nextNote.register,
                        noteDuration = noteDuration16th,
                        pauseDuration = pauseDuration16th,
                    ),
                )
                lastMidi = sortedNotes[i].midiNumber
                lastShakuInterval = nextInterval
            }

            if (valid && candidate.size == sortedNotes.size) {
                val complexity = computeSongComplexity(candidate)
                if (complexity < bestScore) {
                    bestScore = complexity
                    bestCandidate = candidate
                }
            }
        }

        return if (bestCandidate.isNotEmpty()) {
            Pair(null, bestCandidate)
        } else {
            Pair(invalidReason ?: "No valid candidate found", emptyList())
        }
    }

    // Helper function for cartesian product
    // No longer needed with new algorithm

    fun computeSongComplexity(notes: List<ShakuhachiNoteWithRegister?>): Int {
        var complexity = 0
        var lastRegister: ShakuhachiRegister? = null

        for (note in notes) {
            if (note === null) {
                return 100000
            }

            val noteMode =
                if (note.note.isDaiMeri()) {
                    "DM"
                } else if (note.note.isMeri()) {
                    "M"
                } else {
                    ""
                }

            if (lastRegister != note.register) {
                if (note.register === ShakuhachiRegister.KAN) {
                    complexity += 5
                } else if (note.register === ShakuhachiRegister.DAI_KAN) {
                    complexity += 100
                }
            }

            if (noteMode == "DM") {
                complexity += 15
            } else if (noteMode == "M") {
                complexity += 3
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
    ): ShakuhachiNoteWithRegister? {
        // Calculate the interval from the reference note (D4 = MIDI 50)
        val interval = midiNumber - reference

        // Find the closest Shakuhachi note
        var closestNote: ShakuhachiNoteWithRegister? = null
        var minDifference = Int.MAX_VALUE

        shakuhachiIntervals.forEach { (note, intervalValue) ->
            val difference = kotlin.math.abs(interval - intervalValue)
            if (difference == 0) {
                closestNote = note
            }
        }

        return closestNote
    }
}
