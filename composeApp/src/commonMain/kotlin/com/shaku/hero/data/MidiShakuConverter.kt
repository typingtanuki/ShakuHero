package com.shaku.hero.data

import com.shaku.hero.data.ShakuhachiRegister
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
                ShakuhachiNoteWithRegister(note, register, 0, 0) to interval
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
                        val shakuhachiNotes = convertMidiToShakuhachiNotes(track.notes, baseSongName)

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
    fun convertMidiToShakuhachiNotes(
        midiNotes: List<MidiNote>,
        baseSongName: String
    ): List<ShakuhachiNoteWithRegister> {
        if (midiNotes.isEmpty()) return emptyList()
        val notesDirect = mutableListOf<ShakuhachiNoteWithRegister>()
        val notesLowest = mutableListOf<ShakuhachiNoteWithRegister>()

        // Sort notes by start time to ensure proper ordering
        val sortedNotes = midiNotes.sortedBy { it.startTime }

        // Use MIDI 50 (D4) as the reference note for a 1.8 shakuhachi (RO)
        // This is the standard tuning for traditional shakuhachi music
        val referenceMidiNote = 50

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
            val shakuhachiBaseDirect = midiToShakuhachiNote(midiNote.midiNumber, referenceMidiNote)
            val shakuhachiBaseLowest = midiToShakuhachiNote(midiNote.midiNumber, lowest + 1)

            // Calculate pauseDuration: time between end of this note and start of next note
            val thisEndTime = midiNote.startTime * msPerBeat + midiNote.duration.toLong()
            val pause =
                if (i < sortedNotes.size - 1) {
                    val nextStartTime = sortedNotes[i + 1].startTime * msPerBeat
                    // Calculate the gap in milliseconds
                    Math.max(0, (nextStartTime - thisEndTime).toLong())
                } else {
                    0L
                }

            notesDirect.add(
                ShakuhachiNoteWithRegister(
                    note = shakuhachiBaseDirect.note,
                    register = shakuhachiBaseDirect.register,
                    noteDuration = midiNote.duration.toLong(),
                    pauseDuration = pause,
                ),
            )
            notesLowest.add(
                ShakuhachiNoteWithRegister(
                    note = shakuhachiBaseLowest.note,
                    register = shakuhachiBaseLowest.register,
                    noteDuration = midiNote.duration.toLong(),
                    pauseDuration = pause,
                ),
            )
        }

        println(baseSongName)
        var complexityDirect = computeSongComplexity(notesDirect)
        println(complexityDirect)
        var complexityLowest = computeSongComplexity(notesLowest)
        println(complexityLowest)


        if (complexityDirect < complexityLowest) {
            return notesDirect
        }
        return notesLowest
    }

    fun computeSongComplexity(notes: List<ShakuhachiNoteWithRegister>): Int {
        var complexity = 0;
        var otsu = 0;
        var kan = 0;
        var daikan = 0;
        var normal = 0;
        var meri = 0;
        var daimeri = 0;

        for (note in notes) {
            var noteComplexity = 1;
            if (note.register === ShakuhachiRegister.KAN) {
                noteComplexity = 5;
                kan++;
            } else if (note.register === ShakuhachiRegister.DAI_KAN) {
                noteComplexity = 50;
                daikan++;
            } else {
                otsu++;
            }

            if (note.note.isDaiMeri()) {
                noteComplexity *= 5;
                daimeri++;
            } else if (note.note.isMeri()) {
                noteComplexity *= 2;
                meri++;
            } else {
                normal++;
            }

            if (noteComplexity > 1) {
                complexity += noteComplexity;
            }
        }

        println("Otsu: $otsu / Kan: $kan / DKan: $daikan")
        println("Normal: $normal / Meri: $meri / DMeri: $daimeri")
        return Math.round(complexity.toDouble() / notes.size).toInt();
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
