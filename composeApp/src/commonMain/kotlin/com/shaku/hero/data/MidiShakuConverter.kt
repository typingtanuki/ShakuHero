package com.shaku.hero.data

import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.round

/**
 * MIDI file parser for Shakuhachi songs
 */
object MidiShakuConverter {
  private val validNoteDurations = listOf(1, 2, 3, 4, 6, 8, 12, 16, 24)
  private val validPauseDurations = listOf(0, 1, 2, 3, 4, 6, 8, 12, 16, 24)

  private val shakuhachiIntervals: Map<ShakuhachiNoteWithRegister, Int> =
    ShakuhachiNote.allNotes
      .flatMap { note ->
        ShakuhachiRegister.allRegisters.map { register ->
          val interval = note.intervalFromRo + register.registerShift
          ShakuhachiNoteWithRegister(note, register, 0, 0) to interval
        }
      }.toMap()

  private fun quantizeNoteDuration(duration16th: Double): Int = validNoteDurations.minByOrNull { abs(it - duration16th) } ?: 1

  private fun quantizePauseDuration(duration16th: Double): Int = validPauseDurations.minByOrNull { abs(it - duration16th) } ?: 0

  private fun formatName(
    track: TrackInfo,
    songName: String,
  ): String {
    val instrument = cleanName(track.instrumentName)
    val trackName = cleanName(track.trackName)

    return listOf(instrument, trackName)
      .filter { !it.isNullOrBlank() }
      .distinct()
      .filter { it?.lowercase() != songName.lowercase() }
      .joinToString(separator = " - ")
  }

  private fun cleanName(name: String?): String? {
    if (name.isNullOrBlank()) {
      return null
    }

    val cleaned =
      name
        .split(Regex("[- _\\t]"))
        .filter { it.isNotEmpty() }
        .joinToString(" ") { word ->
          word
            .replace(Regex("([a-z])([A-Z])"), "$1 $2")
            .split(" ")
            .filter { it.isNotEmpty() }
            .joinToString(" ") { it.replaceFirstChar { char -> char.uppercase() } }
        }
    return cleaned.trim().takeIf { it.isNotEmpty() }
  }

  private fun applyRegisterOptimization(notes: List<ShakuhachiNoteWithRegister>): List<ShakuhachiNoteWithRegister> {
    if (notes.isEmpty()) return notes

    val hasKanNotes = notes.any { it.register == ShakuhachiRegister.KAN }
    if (!hasKanNotes) return notes

    val allNotesAreOtsuOrKanRo =
      notes.all {
        it.register == ShakuhachiRegister.OTSU || (it.register == ShakuhachiRegister.KAN && it.note == ShakuhachiNote.RO)
      }

    if (allNotesAreOtsuOrKanRo) {
      return notes.map {
        if (it.register == ShakuhachiRegister.KAN && it.note == ShakuhachiNote.RO) {
          it.copy(note = ShakuhachiNote.HI, register = ShakuhachiRegister.OTSU)
        } else {
          it
        }
      }
    }
    return notes
  }

  fun processFile(fileName: String): List<ShakuhachiSong> {
    val songs = mutableListOf<ShakuhachiSong>()
    try {
      val midiData = MidiParser.parseMidiFile("$fileName.mid")
      val songName =
        cleanName(midiData.songName?.takeIf { it.isNotBlank() } ?: fileName) ?: fileName

      val validTracks =
        midiData.tracks.mapNotNull { track ->
          val result = convertMidiToShakuhachiNotes(track.notes, songName, track.tempoBPM)
          if (result.error == null && result.notes.isNotEmpty()) {
            TrackInfo(track, result.notes, track.name, track.instrumentName)
          } else {
            val trackId = listOfNotNull(track.name.takeIf { it.isNotBlank() }, track.instrumentName).joinToString(" / ")
            println("Skipping track '$trackId' in $fileName: ${result.error}")
            null
          }
        }

      if (validTracks.isEmpty()) {
        println("No valid tracks found in $fileName")
        return emptyList()
      }

      val trackNames = validTracks.map { formatName(it, songName) }
      val trackNameCounts = trackNames.groupingBy { it }.eachCount()
      val trackNameIndices = mutableMapOf<String, Int>()

      validTracks.forEachIndexed { index, trackInfo ->
        val rawTrackName = trackNames[index]
        val isSingleTrack = validTracks.size == 1

        val title =
          when {
            isSingleTrack || rawTrackName.isBlank() -> songName
            trackNameCounts[rawTrackName]!! > 1 -> {
              val idx = trackNameIndices.getOrPut(rawTrackName) { 0 } + 1
              trackNameIndices[rawTrackName] = idx
              "$songName - $rawTrackName $idx"
            }
            else -> "$songName - $rawTrackName"
          }

        songs.add(
          ShakuhachiSong(
            id = "midi_${fileName}_track${index + 1}",
            title = title,
            notes = trackInfo.notes,
            difficulty = computeSongComplexity(trackInfo.notes),
          ),
        )
      }
    } catch (e: Exception) {
      println("Error parsing MIDI file $fileName: ${e.message}")
    }
    return songs
  }

  fun loadMidiSongs(): List<ShakuhachiSong> {
    val midiFiles: List<String> = getMidiFilesFromResources()
    val allSongs = midiFiles.flatMap { processFile(it) }

    val result = mutableListOf<ShakuhachiSong>()
    allSongs.groupBy { it.title }.forEach { (_, songsWithTitle) ->
      if (songsWithTitle.size > 1) {
        songsWithTitle.forEachIndexed { index, song ->
          result.add(song.copy(title = "${song.title} ${index + 1}"))
        }
      } else {
        result.addAll(songsWithTitle)
      }
    }
    return result
  }

  fun convertMidiToShakuhachiNotes(
    midiNotes: List<MidiNote>,
    baseSongName: String,
    tempoBPM: Float,
  ): MidiToShakuConversionResult {
    if (midiNotes.isEmpty()) return MidiToShakuConversionResult("No notes in midi", emptyList())

    val detected = mutableSetOf<String>()
    for (n in midiNotes) {
      if (n.velocity > 0.8f) detected.add("strong attacks")
      if (n.tremolo > 0f) detected.add("tremolo")
      if (n.pitchBend != 0f) detected.add("pitch bend")
      if (n.expression < 0.9f) detected.add("volume changes")
    }
    if (detected.isNotEmpty()) {
      println("Song: $baseSongName, Features: ${detected.joinToString(", ")}")
    }

    if (midiNotes.size < 10) return MidiToShakuConversionResult("Track has too few notes (${midiNotes.size})", emptyList())

    val msPer16th = (60000.0 / tempoBPM / 4.0)
    val sortedInput = midiNotes.sortedBy { it.startTimeMs }

    if (sortedInput.isEmpty()) return MidiToShakuConversionResult("No notes after sorting", emptyList())

    val preProcessedNotes = mutableListOf<MidiNote>()
    var current = sortedInput[0]

    for (i in 1 until sortedInput.size) {
      val next = sortedInput[i]
      val gap = next.startTimeMs - (current.startTimeMs + current.durationMs)
      if (next.midiNumber == current.midiNumber && gap <= 0) {
        val newEndTime = max(current.startTimeMs + current.durationMs, next.startTimeMs + next.durationMs)
        current = current.copy(durationMs = (newEndTime - current.startTimeMs).toInt())
        preProcessedNotes.add(current)
      } else {
        if (gap < 0) {
          current = current.copy(durationMs = (next.startTimeMs - current.startTimeMs).toInt().coerceAtLeast(1))
        }
        preProcessedNotes.add(current)
        current = next
      }
    }
    preProcessedNotes.add(current)

    if (midiNotes.size != preProcessedNotes.size) {
      println("In $baseSongName, midi had ${midiNotes.size} notes, but preProcessedNotes had ${preProcessedNotes.size}")
    }

    var bestScore = Int.MAX_VALUE
    var bestCandidate: List<ShakuhachiNoteWithRegister> = emptyList()
    var lastError: String? = null

    for (startNote in shakuhachiIntervals.keys) {
      val candidate = mutableListOf<ShakuhachiNoteWithRegister>()
      var valid = true
      var lastShakuInterval = shakuhachiIntervals[startNote]!!

      for (i in preProcessedNotes.indices) {
        val currentMidi = preProcessedNotes[i]
        val nextNote: ShakuhachiNoteWithRegister?
        val nextInterval: Int
        if (i == 0) {
          nextNote = startNote
          nextInterval = lastShakuInterval
        } else {
          val midiInterval = currentMidi.midiNumber - preProcessedNotes[i - 1].midiNumber
          nextInterval = lastShakuInterval + midiInterval
          val possibleNotes = shakuhachiIntervals.filter { it.value == nextInterval }.keys
          val preferred =
            possibleNotes
              .filter { !it.note.isMeri() && !it.note.isDaiMeri() }
              .ifEmpty { possibleNotes.filter { !it.note.isDaiMeri() } }
              .ifEmpty { possibleNotes }
          nextNote = preferred.firstOrNull()
        }

        if (nextNote == null ||
          nextInterval < (ShakuhachiRegister.OTSU.registerShift + ShakuhachiNote.RO.intervalFromRo) ||
          nextInterval > (ShakuhachiRegister.DAI_KAN.registerShift + ShakuhachiNote.HI.intervalFromRo)
        ) {
          lastError =
            if (nextNote == null) {
              "No Shakuhachi note for interval $nextInterval (midi ${currentMidi.midiNumber})"
            } else {
              "Note out of range: interval $nextInterval (midi ${currentMidi.midiNumber})"
            }
          valid = false
          break
        }

        val noteDuration16th = quantizeNoteDuration(currentMidi.durationMs / msPer16th)
        val pauseMs =
          if (i < preProcessedNotes.size - 1) {
            max(0.0, (preProcessedNotes[i + 1].startTimeMs - (currentMidi.startTimeMs + currentMidi.durationMs)).toDouble()).toLong()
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
            vibrato = currentMidi.vibrato,
            tremolo = currentMidi.tremolo,
            attackStrength = currentMidi.velocity,
            releaseStrength = currentMidi.releaseVelocity,
            decay = currentMidi.decay,
            pitchBend = currentMidi.pitchBend,
            expression = currentMidi.expression,
            brightness = currentMidi.brightness,
            aftertouch = currentMidi.aftertouch,
            portamento = currentMidi.portamento,
          ),
        )
        lastShakuInterval = nextInterval
      }

      if (valid && candidate.size == preProcessedNotes.size) {
        val optimized = applyRegisterOptimization(candidate)
        val complexity = computeSongComplexity(optimized)
        if (complexity < bestScore) {
          bestScore = complexity
          bestCandidate = optimized
        }
      }
    }

    return if (bestCandidate.isNotEmpty()) {
      MidiToShakuConversionResult(null, bestCandidate)
    } else {
      MidiToShakuConversionResult(lastError ?: "No valid conversion found", emptyList())
    }
  }

  fun computeSongComplexity(notes: List<ShakuhachiNoteWithRegister?>): Int {
    var complexity = 0
    var lastRegister: ShakuhachiRegister? = null
    for (note in notes) {
      if (note === null) return 100000
      if (lastRegister != note.register) {
        complexity +=
          if (note.register === ShakuhachiRegister.KAN) {
            5
          } else if (note.register === ShakuhachiRegister.DAI_KAN) {
            100
          } else {
            0
          }
        lastRegister = note.register
      }
      complexity +=
        if (note.note.isDaiMeri()) {
          15
        } else if (note.note.isMeri()) {
          3
        } else {
          0
        }
    }
    return if (notes.isEmpty()) 0 else round(complexity.toDouble() / notes.size).toInt()
  }
}
