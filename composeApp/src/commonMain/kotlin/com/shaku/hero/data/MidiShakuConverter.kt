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
    // Valid durations in 16th notes (including dotted notes: 1.5x)
    private val validNoteDurations = listOf(1, 2, 3, 4, 6, 8, 12, 16, 24)
    private val validPauseDurations = listOf(0, 1, 2, 3, 4, 6, 8, 12, 16, 24)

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
     */
    fun convertMidiToShakuhachiNotes(
        midiNotes: List<MidiNote>,
        baseSongName: String,
        tempoBPM: Float,
    ): Pair<String?, List<ShakuhachiNoteWithRegister>> {
        if (midiNotes.isEmpty()) return Pair("No notes in midi", emptyList())
        
        // Rejects tracks with less than 10 notes
        if (midiNotes.size < 10) return Pair("Track has less than 10 notes", emptyList())

        // Calculate ms per 16th note
        val msPer16th = (60000.0 / tempoBPM / 4.0)

        // Pre-process: merge tied notes and handle polyphony (truncate overlaps for different notes)
        val sortedInput = midiNotes.sortedBy { it.startTimeMs }
        
        // Polyphony check: multiple notes starting at the same time
        for (i in 0 until sortedInput.size - 1) {
            if (sortedInput[i].startTimeMs == sortedInput[i + 1].startTimeMs && 
                sortedInput[i].midiNumber != sortedInput[i + 1].midiNumber) {
                return Pair("Polyphony detected (multiple notes start at same time)", emptyList())
            }
        }

        val preProcessedNotes = mutableListOf<MidiNote>()
        if (sortedInput.isEmpty()) return Pair("No notes after sorting", emptyList())

        var current = sortedInput[0]

        for (i in 1 until sortedInput.size) {
            val next = sortedInput[i]
            val gap = next.startTimeMs - (current.startTimeMs + current.durationMs)

            // Tie condition: same pitch and they overlap or have no gap
            val isSamePitch = next.midiNumber == current.midiNumber
            val isTied = isSamePitch && gap <= 0

            if (isTied) {
                // Merge: extend duration to cover the next note
                val newEndTime = max(current.startTimeMs + current.durationMs, next.startTimeMs + next.durationMs)
                current = current.copy(durationMs = (newEndTime - current.startTimeMs).toInt())
            } else {
                // Different notes or large gap -> discrete
                if (gap < 0) {
                    // Polyphony/Overlap: different pitch but next starts before current ends
                    // Truncate current note to make them discrete
                    current = current.copy(durationMs = (next.startTimeMs - current.startTimeMs).toInt().coerceAtLeast(1))
                }
                preProcessedNotes.add(current)
                current = next
            }
        }
        preProcessedNotes.add(current)

        val sortedNotes = preProcessedNotes

        var bestScore = Int.MAX_VALUE
        var bestCandidate: List<ShakuhachiNoteWithRegister> = emptyList()
        var invalidReason: String? = null

        for (startNote in shakuhachiIntervals.keys) {
            val candidate = mutableListOf<ShakuhachiNoteWithRegister>()
            var valid = true
            var lastShakuInterval = shakuhachiIntervals[startNote]!!

            for (i in sortedNotes.indices) {
                val currentMidi = sortedNotes[i]

                // Calculate Shakuhachi note/interval
                val nextNote: ShakuhachiNoteWithRegister?
                val nextInterval: Int
                if (i == 0) {
                    nextNote = startNote
                    nextInterval = lastShakuInterval
                } else {
                    val midiInterval = currentMidi.midiNumber - sortedNotes[i - 1].midiNumber
                    nextInterval = lastShakuInterval + midiInterval
                    val possibleNotes = shakuhachiIntervals.filter { it.value == nextInterval }.keys

                    // Prefer non-meri notes
                    val preferred =
                        possibleNotes.filter { !it.note.isMeri() && !it.note.isDaiMeri() }
                            .ifEmpty { possibleNotes.filter { !it.note.isDaiMeri() } }
                            .ifEmpty { possibleNotes }

                    nextNote = preferred.firstOrNull()
                }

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

                // Convert ms to 16th notes for note and pause
                val noteDuration16th = quantizeNoteDuration(currentMidi.durationMs / msPer16th)

                val pauseMs =
                    if (i < sortedNotes.size - 1) {
                        val gap = sortedNotes[i + 1].startTimeMs - (currentMidi.startTimeMs + currentMidi.durationMs)
                        max(0.0, gap.toDouble()).toLong()
                    } else {
                        0L
                    }
                val pauseDuration16th = quantizePauseDuration(pauseMs / msPer16th)

                candidate.add(
                    ShakuhachiNoteWithRegister(
                        note = nextNote.note,
                        register = nextNote.register,
                        noteDuration = noteDuration16th,
                        pauseDuration = pauseDuration16th,
                    ),
                )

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
                lastRegister = note.register
            }

            if (noteMode == "DM") {
                complexity += 15
            } else if (noteMode == "M") {
                complexity += 3
            }
        }

        return if (notes.isEmpty()) 0 else round(complexity.toDouble() / notes.size).toInt()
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

        shakuhachiIntervals.forEach { (note, intervalValue) ->
            val difference = kotlin.math.abs(interval - intervalValue)
            if (difference == 0) {
                closestNote = note
            }
        }

        return closestNote
    }
}
