package com.shaku.hero.data

import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.round

/**
 * MIDI file parser for Shakuhachi songs
 */
class MidiShakuConverter(
  private val midiParser: MidiParser,
) {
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

  private val intervalsToNotes: Map<Int, List<ShakuhachiNoteWithRegister>> =
    shakuhachiIntervals.entries
      .groupBy({ it.value }, { it.key })

  private fun quantizeNoteDuration(duration16th: Double): Int = validNoteDurations.minByOrNull { abs(it - duration16th) } ?: 1

  private fun quantizePauseDuration(duration16th: Double): Int = validPauseDurations.minByOrNull { abs(it - duration16th) } ?: 0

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

  private fun normalizeDurations(notes: List<ShakuhachiNoteWithRegister>): List<ShakuhachiNoteWithRegister> {
    if (notes.isEmpty()) return notes
    var currentNotes = notes
    while (currentNotes.all { it.noteDuration < 4 }) {
      currentNotes =
        currentNotes.map {
          it.copy(
            noteDuration = it.noteDuration * 2,
            pauseDuration = it.pauseDuration * 2,
          )
        }
    }
    return currentNotes
  }

  fun listTrackForInstrument(
    tracks: List<TrackInfo>,
    possibleInstruments: List<String>,
  ): List<TrackInfo> =
    tracks.mapNotNull { track ->
      val instrumentMatch = track.instrumentName in possibleInstruments

      if (!instrumentMatch) {
        null
      } else {
        track
      }
    }

  fun processFile(filePath: String): List<ShakuhachiSong> {
    val songs = mutableListOf<ShakuhachiSong>()
    try {
      val midiData = midiParser.parseMidiFile(filePath)
      val fileName =
        filePath.substringAfterLast('/').substringAfterLast('\\').substringBeforeLast('.')
      val songName =
        NameUtils.cleanName(midiData.songName?.takeIf { it.isNotBlank() } ?: fileName) ?: fileName

      val validTracks: List<TrackInfo> =
        midiData.tracks.mapNotNull { track ->
          val impossibleInstruments =
            MidiXylo + MidiEffects + MidiPercussive + MidiSfx + MidiBass
          val instrumentMatch =
            track.instrumentName == null || track.instrumentName !in impossibleInstruments

          val result = convertMidiToShakuhachiNotes(track.notes, track.tempoBPM)

          val trackId =
            listOfNotNull(
              track.name.takeIf { it.isNotBlank() },
              track.instrumentName,
            ).joinToString(" / ")

          if (!instrumentMatch) {
            null
          } else if (result.error == null && result.notes.isNotEmpty()) {
            TrackInfo(track, result.notes, track.name, track.instrumentName)
          } else {
            println("Skipping track '$trackId' in $fileName: ${result.error}")
            null
          }
        }

      val tracksForShakuhachi: List<TrackInfo> =
        listTrackForInstrument(
          validTracks,
          listOf("Shakuhachi"),
        )

      val tracksForJapaneseInstruments: List<TrackInfo> =
        listTrackForInstrument(
          validTracks,
          listOf("Shamisen", "Koto"),
        )

      val tracksForWindInstruments: List<TrackInfo> =
        listTrackForInstrument(
          validTracks,
          MidiBrass + MidiReed + MidiPipe + listOf("Harmonica"),
        )

      val tracksForSynth: List<TrackInfo> =
        listTrackForInstrument(
          validTracks,
          MidiSynth,
        )

      val parsedTrack: List<TrackInfo> =
        tracksForShakuhachi.ifEmpty {
          tracksForJapaneseInstruments.ifEmpty {
            tracksForWindInstruments.ifEmpty {
              tracksForSynth.ifEmpty {
                validTracks
              }
            }
          }
        }

      if (parsedTrack.isEmpty()) {
        println("No valid tracks found in $fileName")
        return emptyList()
      }

      val allUsedFeatures = mutableSetOf<String>()
      parsedTrack.forEach { trackInfo ->
        val epsilon = 0.01f
        val notes = trackInfo.notes

        fun Float.fmt() = (round(this * 100f) / 100f).toString()
        fun List<Float>.rangeStr(): String {
          val min = minOf { it }
          val max = maxOf { it }
          return if (abs(min - max) < epsilon) min.fmt() else "${min.fmt()}..${max.fmt()}"
        }

        val vibratos = notes.map { it.vibrato }.filter { it > epsilon }
        if (vibratos.isNotEmpty()) allUsedFeatures.add("vibrato (${vibratos.rangeStr()})")

        val tremolos = notes.map { it.tremolo }.filter { it > epsilon }
        if (tremolos.isNotEmpty()) allUsedFeatures.add("tremolo (${tremolos.rangeStr()})")

        val decays = notes.map { it.decay }.filter { it > epsilon }
        if (decays.isNotEmpty()) allUsedFeatures.add("decay (${decays.rangeStr()})")

        val pitchBends = notes.map { it.pitchBend }
        if (pitchBends.any { abs(it) > epsilon }) allUsedFeatures.add("pitchBend (${pitchBends.rangeStr()})")

        val brightnesses = notes.map { it.brightness }
        if (brightnesses.any { abs(it - 0.5f) > epsilon }) allUsedFeatures.add("brightness (${brightnesses.rangeStr()})")

        val aftertouches = notes.map { it.aftertouch }.filter { it > epsilon }
        if (aftertouches.isNotEmpty()) allUsedFeatures.add("aftertouch (${aftertouches.rangeStr()})")

        if (notes.any { it.portamento }) allUsedFeatures.add("portamento")
      }

      if (allUsedFeatures.isNotEmpty()) {
        println("File '$fileName' uses: ${allUsedFeatures.sorted().joinToString(", ")}")
      }

      val trackNames =
        parsedTrack.map { NameUtils.formatTrackName(it.instrumentName, it.trackName, songName) }
      val trackNameCounts = trackNames.groupingBy { it }.eachCount()
      val trackNameIndices = mutableMapOf<String, Int>()

      parsedTrack.forEachIndexed { index, trackInfo ->
        val rawTrackName = trackNames[index]
        val isSingleTrack = parsedTrack.size == 1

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
            timeSignature = trackInfo.track.timeSignature,
          ),
        )
      }
    } catch (e: Exception) {
      println("Error parsing MIDI file $filePath: ${e.message}")
    }
    return songs
  }

  fun loadMidiSongs(): List<ShakuhachiSong> {
    val midiFiles: List<String> = midiParser.getMidiFilesFromResources()
    val allSongs = midiFiles.flatMap { processFile(it + ".mid") }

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
    tempoBPM: Float,
  ): MidiToShakuConversionResult {
    if (midiNotes.isEmpty()) return MidiToShakuConversionResult("No notes in midi", emptyList())

    // Normalize volume (velocity) of the loudest note to 1.0 (attackStrength)
    val maxVelocity = midiNotes.maxOfOrNull { it.velocity } ?: 0f
    val velocityScale = if (maxVelocity > 0f) 1.0f / maxVelocity else 1.0f

    // Normalize expression of the loudest note to 1.0
    val maxExpression = midiNotes.maxOfOrNull { it.expression } ?: 0f
    val expressionScale = if (maxExpression > 0f) 1.0f / maxExpression else 1.0f

    val normalizedNotes =
      midiNotes.map {
        it.copy(
          velocity = (it.velocity * velocityScale).coerceAtMost(1.0f),
          expression = (it.expression * expressionScale).coerceAtMost(1.0f),
        )
      }

    if (normalizedNotes.size < 10) {
      return MidiToShakuConversionResult(
        "Track has too few notes (${normalizedNotes.size})",
        emptyList(),
      )
    }

    var first: Int? = null
    var allSame = true
    for (note in normalizedNotes) {
      if (first == null) {
        first = note.midiNumber
        continue
      }
      if (first != note.midiNumber) {
        allSame = false
        break
      }
    }
    if (allSame) {
      return MidiToShakuConversionResult(
        "Track has only one note $first repeated ${normalizedNotes.size} times",
        emptyList(),
      )
    }

    val msPer16th = (60000.0 / tempoBPM / 4.0)
    val sortedInput = normalizedNotes.sortedBy { it.startTimeMs }

    val preProcessedNotes = mutableListOf<MidiNote>()
    var current = sortedInput[0]

    for (i in 1 until sortedInput.size) {
      val next = sortedInput[i]
      val gap = next.startTimeMs - (current.startTimeMs + current.durationMs)
      if (next.midiNumber == current.midiNumber && gap <= 0) {
        val newEndTime =
          max(current.startTimeMs + current.durationMs, next.startTimeMs + next.durationMs)
        current = current.copy(durationMs = (newEndTime - current.startTimeMs).toInt())
        preProcessedNotes.add(current)
      } else {
        if (gap < 0) {
          current =
            current.copy(
              durationMs = (next.startTimeMs - current.startTimeMs).toInt().coerceAtLeast(1),
            )
        }
        preProcessedNotes.add(current)
        current = next
      }
    }
    preProcessedNotes.add(current)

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
          val possibleNotes = intervalsToNotes[nextInterval] ?: emptyList()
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
          lastError = "Note out of range: interval $nextInterval (midi ${currentMidi.midiNumber})"
          valid = false
          break
        }

        val noteDuration16th = quantizeNoteDuration(currentMidi.durationMs / msPer16th)
        val pauseMs =
          if (i < preProcessedNotes.size - 1) {
            max(
              0.0,
              (preProcessedNotes[i + 1].startTimeMs - (currentMidi.startTimeMs + currentMidi.durationMs)).toDouble(),
            ).toLong()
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
      MidiToShakuConversionResult(null, normalizeDurations(bestCandidate))
    } else {
      MidiToShakuConversionResult(lastError ?: "No valid conversion found", emptyList())
    }
  }

  companion object {
    fun computeSongComplexity(notes: List<ShakuhachiNoteWithRegister?>): Int {
      if (notes.isEmpty()) return 0
      var complexity = 0
      var lastRegister: ShakuhachiRegister? = null
      for (note in notes) {
        if (note === null) continue
        if (lastRegister != note.register) {
          complexity +=
            when (note.register) {
              ShakuhachiRegister.KAN -> 5
              ShakuhachiRegister.DAI_KAN -> 100
              else -> 0
            }
          lastRegister = note.register
        }
        complexity +=
          when {
            note.note.isDaiMeri() -> 15
            note.note.isMeri() -> 3
            else -> 0
          }
      }
      return round(complexity.toDouble() / notes.size).toInt()
    }
  }
}
