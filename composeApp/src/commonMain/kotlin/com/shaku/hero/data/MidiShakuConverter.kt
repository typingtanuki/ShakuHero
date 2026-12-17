package com.shaku.hero.data

import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.round

/**
 * MIDI file parser for Shakuhachi songs
 */
class MidiShakuConverter(
  private val midiParser: MidiParser,
  private val length: ShakuhachiLength = ShakuhachiLength.L_1_8,
  private val transcribeVolumeDynamics: Boolean = true,
) {
  private val roMidi = ShakuhachiLengthToMidiConverter.lengthToRoMidiNote(shakuToCm(length.value))
  private val validNoteDurations = listOf(1, 2, 3, 4, 6, 8, 12, 16, 24)

  private val shakuhachiIntervals: Map<Pair<ShakuhachiNote, ShakuhachiRegister>, Int> =
    ShakuhachiNote.allNotes
      .filter { it != ShakuhachiNote.REST }
      .flatMap { note ->
        ShakuhachiRegister.allRegisters.map { register ->
          val interval = note.intervalFromRo + register.registerShift
          (note to register) to interval
        }
      }.toMap()

  private val intervalsToNotes: Map<Int, List<Pair<ShakuhachiNote, ShakuhachiRegister>>> =
    shakuhachiIntervals.entries
      .groupBy({ it.value }, { it.key })

  private fun quantizeNoteDuration(duration16th: Double): Int = validNoteDurations.minByOrNull { abs(it - duration16th) } ?: 1

  private fun applyRegisterOptimization(notes: List<ShakuhachiNoteWithRegister>): List<ShakuhachiNoteWithRegister> {
    if (notes.isEmpty()) return notes

    val hasKanNotes = notes.any { it.register == ShakuhachiRegister.KAN }
    if (!hasKanNotes) return notes

    val allNotesAreOtsuOrKanRo =
      notes.all {
        it.note == ShakuhachiNote.REST ||
          it.register == ShakuhachiRegister.OTSU ||
          (it.register == ShakuhachiRegister.KAN && it.note == ShakuhachiNote.RO)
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
          )
        }
    }
    return currentNotes
  }

  private fun extractMonophonicLine(notes: List<MidiNote>): List<MidiNote> {
    if (notes.isEmpty()) return notes

    val sourceTicksAvailable = notes.all { note -> note.startTick != null && note.endTick != null }

    data class Event(
      val time: Long,
      val timeMs: Long,
      val positionInSixteenths: Double?,
      val type: Int,
      val note: MidiNote,
    )
    val events =
      notes
        .flatMap { note ->
          val startTime =
            note.startTick
              ?.takeIf { sourceTicksAvailable }
              ?: note.startTimeMs
          val endTime =
            note.endTick
              ?.takeIf { sourceTicksAvailable }
              ?: note.startTimeMs + note.durationMs
          listOf(
            Event(startTime, note.startTimeMs, note.startTimeInSixteenths, 1, note),
            Event(
              endTime,
              note.startTimeMs + note.durationMs,
              note.startTimeInSixteenths?.let { it + (note.durationInSixteenths ?: 0.0) },
              0,
              note,
            ),
          )
        }.sortedWith(compareBy<Event> { it.time }.thenBy { it.type })

    val active = mutableListOf<MidiNote>()
    val result = mutableListOf<MidiNote>()
    var lastTime = events.first().time
    var lastTimeMs = events.first().timeMs
    var lastPositionInSixteenths = events.first().positionInSixteenths
    var lastEmitted: MidiNote? = null
    var lastSourceNote: MidiNote? = null

    fun choose(
      activeNotes: List<MidiNote>,
      last: MidiNote?,
    ): MidiNote? {
      if (activeNotes.isEmpty()) return null
      val lastPitch = last?.let { it.midiNumber + it.pitchBend }
      return activeNotes.maxWithOrNull(
        compareBy<MidiNote> { it.velocity }
          .thenBy { it.durationMs }
          .thenBy { note -> lastPitch?.let { -abs(note.midiNumber + note.pitchBend - it) } ?: 0.0 }
          .thenBy { it.midiNumber },
      )
    }

    fun rebaseExpressionCurve(
      note: MidiNote,
      segmentStart: Double?,
      segmentDuration: Double?,
    ): List<NoteExpressionPoint> {
      if (note.expressionCurve.isEmpty() || segmentStart == null || segmentDuration == null) {
        return note.expressionCurve
      }
      val sourceStart = note.startTimeInSixteenths ?: return note.expressionCurve
      val offset = (segmentStart - sourceStart).coerceAtLeast(0.0)
      val segmentEnd = offset + segmentDuration
      var state =
        NoteExpressionPoint(
          positionInSixteenths = 0.0,
          pitchBend = note.pitchBend,
          vibrato = note.vibrato,
          tremoloAmplitude = note.tremoloAmplitude,
          decay = note.decay,
          expression = note.expression,
          brightness = note.brightness,
          aftertouch = note.aftertouch,
          portamento = note.portamento,
        )
      note.expressionCurve.forEach { point ->
        if (point.positionInSixteenths <= offset) {
          state =
            state.copy(
              pitchBend = point.pitchBend ?: state.pitchBend,
              vibrato = point.vibrato ?: state.vibrato,
              tremoloAmplitude = point.tremoloAmplitude ?: state.tremoloAmplitude,
              decay = point.decay ?: state.decay,
              expression = point.expression ?: state.expression,
              brightness = point.brightness ?: state.brightness,
              aftertouch = point.aftertouch ?: state.aftertouch,
              portamento = point.portamento ?: state.portamento,
            )
        }
      }
      return buildList {
        add(state)
        note.expressionCurve.forEach { point ->
          if (point.positionInSixteenths > offset && point.positionInSixteenths <= segmentEnd) {
            add(point.copy(positionInSixteenths = point.positionInSixteenths - offset))
          }
        }
      }
    }

    fun addSegment(
      note: MidiNote,
      start: Long,
      startTimeMs: Long,
      startPositionInSixteenths: Double?,
      duration: Long,
      durationMs: Int,
      durationInSixteenths: Double?,
      sourceNote: MidiNote,
    ) {
      if (duration <= 0) return
      val endTime = start + duration
      val expressionCurve =
        rebaseExpressionCurve(sourceNote, startPositionInSixteenths, durationInSixteenths)
      val initialExpression = expressionCurve.firstOrNull()
      if (result.isNotEmpty()) {
        val previous = result.last()
        val previousEndMatches =
          if (sourceTicksAvailable) {
            previous.endTick == start
          } else {
            previous.startTimeMs + previous.durationMs == startTimeMs
          }
        if (previousEndMatches && lastSourceNote === sourceNote) {
          val mergedDurationInSixteenths =
            if (previous.durationInSixteenths != null && durationInSixteenths != null) {
              previous.durationInSixteenths + durationInSixteenths
            } else {
              null
            }
          result[result.lastIndex] =
            previous.copy(
              durationMs = previous.durationMs + durationMs,
              durationInSixteenths = mergedDurationInSixteenths,
              endTick = if (sourceTicksAvailable) endTime else previous.endTick,
              expressionCurve =
                if (mergedDurationInSixteenths != null) {
                  rebaseExpressionCurve(
                    sourceNote,
                    previous.startTimeInSixteenths,
                    mergedDurationInSixteenths,
                  )
                } else {
                  previous.expressionCurve
                },
            )
          return
        }
      }
      result.add(
        note.copy(
          startTimeMs = startTimeMs,
          durationMs = durationMs,
          pitchBend = initialExpression?.pitchBend ?: note.pitchBend,
          vibrato = initialExpression?.vibrato ?: note.vibrato,
          tremoloAmplitude = initialExpression?.tremoloAmplitude ?: note.tremoloAmplitude,
          decay = initialExpression?.decay ?: note.decay,
          expression = initialExpression?.expression ?: note.expression,
          brightness = initialExpression?.brightness ?: note.brightness,
          aftertouch = initialExpression?.aftertouch ?: note.aftertouch,
          portamento = initialExpression?.portamento ?: note.portamento,
          startTimeInSixteenths = startPositionInSixteenths,
          durationInSixteenths = durationInSixteenths,
          expressionCurve = expressionCurve,
          startTick = if (sourceTicksAvailable) start else null,
          endTick = if (sourceTicksAvailable) endTime else null,
        ),
      )
    }

    for (event in events) {
      val chosen = choose(active, lastEmitted)
      if (chosen != null && event.time > lastTime) {
        val durationInSixteenths =
          if (lastPositionInSixteenths != null && event.positionInSixteenths != null) {
            event.positionInSixteenths - lastPositionInSixteenths
          } else {
            null
          }
        addSegment(
          chosen,
          lastTime,
          lastTimeMs,
          lastPositionInSixteenths,
          event.time - lastTime,
          (event.timeMs - lastTimeMs).coerceAtLeast(0L).toInt(),
          durationInSixteenths,
          chosen,
        )
        lastEmitted = chosen
        lastSourceNote = chosen
      }

      if (event.type == 1) {
        active.add(event.note)
      } else {
        active.remove(event.note)
      }

      lastTime = event.time
      lastTimeMs = event.timeMs
      lastPositionInSixteenths = event.positionInSixteenths
    }

    return result
  }

  private fun fingeringCost(
    note: ShakuhachiNote,
    register: ShakuhachiRegister,
  ): Int = ShakuhachiSequencePitchMapper.fingeringCost(note, register)

  private fun absolutePitchCost(
    midiNote: MidiNote,
    candidate: Pair<ShakuhachiNote, ShakuhachiRegister>,
  ): Int {
    val shakuhachiMidiPosition =
      roMidi + candidate.first.intervalFromRo + candidate.second.registerShift
    val midiPosition = midiNote.midiNumber.toDouble()
    return ShakuhachiSequencePitchMapper.pitchFitCost(midiPosition, shakuhachiMidiPosition.toDouble())
  }

  private fun transitionCost(
    prevNote: ShakuhachiNote,
    prevRegister: ShakuhachiRegister,
    nextNote: ShakuhachiNote,
    nextRegister: ShakuhachiRegister,
  ): Int = ShakuhachiSequencePitchMapper.transitionCost(prevNote, prevRegister, nextNote, nextRegister)

  fun processFile(filePath: String): MidiFileImportResult =
    processFile(
      filePath,
      stableSourceIdentity = false,
      simplificationMode = MidiNoteSimplificationMode.PRESERVE_ATTACKS,
      pitchFitMode = MidiPitchFitMode.BEST_FIT,
      selectedLength = length,
    )

  fun processImportedFile(
    filePath: String,
    simplificationMode: MidiNoteSimplificationMode = MidiNoteSimplificationMode.PRESERVE_ATTACKS,
    pitchFitMode: MidiPitchFitMode = MidiPitchFitMode.BEST_FIT,
    selectedLength: ShakuhachiLength = length,
  ): MidiFileImportResult =
    processFile(
      filePath,
      true,
      simplificationMode,
      pitchFitMode,
      selectedLength,
    )

  private fun processFile(
    filePath: String,
    stableSourceIdentity: Boolean,
    simplificationMode: MidiNoteSimplificationMode,
    pitchFitMode: MidiPitchFitMode,
    selectedLength: ShakuhachiLength,
  ): MidiFileImportResult {
    val fileName =
      filePath.substringAfterLast('/').substringAfterLast('\\').substringBeforeLast('.')
    val midiData =
      try {
        midiParser.parseMidiFile(filePath)
      } catch (error: UnsupportedMidiFileException) {
        return MidiFileImportResult(
          candidates = emptyList(),
          failure =
            MidiImportFailure(
              MidiImportFailureKind.UNSUPPORTED_FORMAT,
              "Unsupported MIDI file '$fileName': ${error.message ?: "unsupported format or features."}",
            ),
        )
      } catch (error: Exception) {
        return MidiFileImportResult(
          candidates = emptyList(),
          failure =
            MidiImportFailure(
              MidiImportFailureKind.INVALID_FILE,
              "Could not parse MIDI file '$fileName': ${error.message ?: "the file is invalid."}",
            ),
        )
      }
    val songName =
      NameUtils.cleanName(midiData.songName?.takeIf { it.isNotBlank() } ?: fileName) ?: fileName
    val impossibleInstruments =
      MidiXylo + MidiEffects + MidiPercussive + MidiSfx + MidiBass
    val candidateLengths =
      when (pitchFitMode) {
        MidiPitchFitMode.BEST_FIT ->
          listOf(ShakuhachiLength.L_1_8) +
            ShakuhachiLength.allLengths.filter { candidateLength -> candidateLength != ShakuhachiLength.L_1_8 }
        MidiPitchFitMode.SELECTED_LENGTH -> listOf(selectedLength)
      }
    val lengthConverters =
      candidateLengths.map { candidateLength ->
        candidateLength to MidiShakuConverter(midiParser, candidateLength, transcribeVolumeDynamics)
      }
    val validTracks = mutableListOf<TrackInfo>()
    val rejectedTracks = mutableListOf<MidiTrackRejection>()

    midiData.tracks.forEachIndexed { index, track ->
      val sourceTrackIndex = track.sourceTrackIndex ?: index
      val trackLabel =
        "Track ${sourceTrackIndex + 1}" +
          (track.channel?.let { channel -> " · Channel ${channel + 1}" } ?: "")
      val rejectionReason =
        when {
          track.channel == GENERAL_MIDI_PERCUSSION_CHANNEL ->
            "General MIDI percussion channel 10 is not a pitched melody."
          track.instrumentName != null && track.instrumentName in impossibleInstruments ->
            "${track.instrumentName} is a non-melodic instrument patch."
          track.notes.isEmpty() -> "Contains no note events."
          else -> null
        }
      if (rejectionReason != null) {
        rejectedTracks.add(MidiTrackRejection(trackLabel, rejectionReason))
        return@forEachIndexed
      }

      val fitResults =
        lengthConverters.map { conversion ->
          conversion.first to
            conversion.second.convertMidiToShakuhachiNotes(track.notes, track.tempoBPM, simplificationMode)
        }
      val chosenFit =
        fitResults
          .filter { fit -> fit.second.error == null && fit.second.notes.isNotEmpty() }
          .minByOrNull { fit -> fit.second.fitScore ?: Int.MAX_VALUE }
      if (chosenFit == null) {
        val reason =
          fitResults
            .mapNotNull { fit -> fit.second.error }
            .firstOrNull()
            ?: "No supported shakuhachi pitch fit was found."
        rejectedTracks.add(MidiTrackRejection(trackLabel, reason))
        return@forEachIndexed
      }

      validTracks.add(
        TrackInfo(
          track = track,
          notes = chosenFit.second.notes,
          trackName = track.name,
          instrumentName = track.instrumentName,
          recommendedLength = chosenFit.first,
          instrumentPreferenceRank = instrumentPreferenceRank(track.instrumentName),
          fitScore = chosenFit.second.fitScore ?: Int.MAX_VALUE,
          noteTimings = chosenFit.second.noteTimings,
        ),
      )
    }

    if (validTracks.isEmpty()) {
      val detail =
        if (midiData.tracks.isEmpty()) {
          "The file contains no note-bearing tracks."
        } else {
          val reasons =
            rejectedTracks
              .take(3)
              .joinToString("; ") { rejection -> "${rejection.trackLabel}: ${rejection.reason}" }
          val remainingCount = rejectedTracks.size - 3
          "Reasons: $reasons" +
            if (remainingCount > 0) " and $remainingCount more." else "."
        }
      return MidiFileImportResult(
        candidates = emptyList(),
        rejectedTracks = rejectedTracks,
        failure =
          MidiImportFailure(
            MidiImportFailureKind.NO_SUITABLE_TRACKS,
            "No suitable melody tracks found in '$fileName'. $detail",
          ),
      )
    }

    val rankedTracks =
      validTracks.sortedWith(
        compareBy<TrackInfo> { trackInfo -> trackInfo.instrumentPreferenceRank }
          .thenBy { trackInfo -> trackInfo.fitScore }
          .thenBy { trackInfo -> trackInfo.track.sourceTrackIndex ?: Int.MAX_VALUE }
          .thenBy { trackInfo -> trackInfo.track.channel ?: Int.MAX_VALUE },
      )
    val allUsedFeatures = mutableSetOf<String>()
    rankedTracks.forEach { trackInfo ->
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

      val tremolos = notes.map { it.tremoloAmplitude }.filter { it > epsilon }
      if (tremolos.isNotEmpty()) allUsedFeatures.add("tremoloAmplitude (${tremolos.rangeStr()})")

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
      rankedTracks.map { trackInfo ->
        NameUtils.formatTrackName(trackInfo.instrumentName, trackInfo.trackName, songName)
      }
    val candidates =
      rankedTracks.mapIndexed { index, trackInfo ->
        val trackNumber = (trackInfo.track.sourceTrackIndex ?: index) + 1
        val trackNumberLabel = "Track $trackNumber"
        val versionLabel =
          listOfNotNull(
            trackNumberLabel,
            trackNames[index].takeIf { it.isNotBlank() && it != trackNumberLabel },
            trackInfo.track.channel?.let { channel -> "Channel ${channel + 1}" },
          ).joinToString(" · ")
        val song =
          ShakuhachiSong(
            id =
              if (stableSourceIdentity) {
                stableImportedSongId(midiData, trackInfo.track, simplificationMode, trackInfo.recommendedLength)
              } else {
                "midi_${fileName}_track${index + 1}"
              },
            title = songName,
            notes = trackInfo.notes,
            versionLabel = versionLabel,
            difficulty = computeSongComplexity(trackInfo.notes),
            timeSignature = trackInfo.track.timeSignature,
            recommendedLength = trackInfo.recommendedLength,
            tempoChanges =
              trackInfo.track.tempoChanges.map { change ->
                SongTempoChange(change.tick * 4.0 / trackInfo.track.ticksPerQuarterNote, 60_000_000f / change.microsecondsPerQuarter)
              },
            timeSignatureChanges =
              trackInfo.track.timeSignatureChanges.map { change ->
                SongTimeSignatureChange(change.tick * 4.0 / trackInfo.track.ticksPerQuarterNote, change.timeSignature)
              },
            kinkoScoreTiming =
              KinkoScoreTiming.fromMidiEvents(
                trackInfo.notes,
                trackInfo.noteTimings,
                trackInfo.track.timeSignatureChanges
                  .firstOrNull { change -> change.tick == 0L }
                  ?.timeSignature
                  ?: TimeSignature.COMMON_TIME,
                trackInfo.track.timeSignatureChanges.map { change ->
                  SongTimeSignatureChange(change.tick * 4.0 / trackInfo.track.ticksPerQuarterNote, change.timeSignature)
                },
              ),
            initialTempoBpm =
              trackInfo.track.tempoChanges
                .firstOrNull { change -> change.tick == 0L }
                ?.let { change -> 60_000_000f / change.microsecondsPerQuarter }
                ?: 120f,
          )
        MidiTrackCandidate(
          song = song,
          instrumentPreferenceRank = trackInfo.instrumentPreferenceRank,
          fitScore = trackInfo.fitScore,
          recommendationReason = recommendationReason(trackInfo.instrumentPreferenceRank),
        )
      }
    return MidiFileImportResult(candidates, rejectedTracks)
  }

  private fun instrumentPreferenceRank(instrumentName: String?): Int =
    when {
      instrumentName == "Shakuhachi" -> 0
      instrumentName == "Shamisen" || instrumentName == "Koto" -> 1
      instrumentName != null &&
        (
          instrumentName in MidiBrass ||
            instrumentName in MidiReed ||
            instrumentName in MidiPipe ||
            instrumentName == "Harmonica"
        ) -> 2
      instrumentName != null && instrumentName in MidiSynth -> 3
      else -> 4
    }

  private fun recommendationReason(instrumentPreferenceRank: Int): String =
    when (instrumentPreferenceRank) {
      0 -> "Shakuhachi is the preferred instrument family; lower fit scores rank first."
      1 -> "Japanese instruments rank after Shakuhachi; lower fit scores rank first."
      2 -> "Wind instruments rank after Japanese instruments; lower fit scores rank first."
      3 -> "Synth instruments rank after wind instruments; lower fit scores rank first."
      else -> "Other pitched tracks rank after preferred families; lower fit scores rank first."
    }

  private fun stableImportedSongId(
    midiData: MidiData,
    track: MidiTrack,
    simplificationMode: MidiNoteSimplificationMode,
    selectedLength: ShakuhachiLength,
  ): String {
    val fingerprint =
      requireNotNull(midiData.contentFingerprint) {
        "Imported MIDI file is missing its content fingerprint."
      }
    val sourceTrackIndex =
      requireNotNull(track.sourceTrackIndex) {
        "Imported MIDI track is missing its source track index."
      }
    val channel =
      requireNotNull(track.channel) {
        "Imported MIDI track is missing its source channel."
      }
    return "midi_${fingerprint}_${simplificationMode.name.lowercase()}_" +
      "${selectedLength.name.lowercase()}_track${sourceTrackIndex + 1}_channel$channel"
  }

  fun loadMidiSongs(onProgress: (String, Int, Int) -> Unit = { _, _, _ -> }): List<ShakuhachiSong> {
    val songs =
      Json.decodeFromString<List<ShakuhachiSong>>(
        midiParser.readResourceBytes(BUNDLED_SONGS_RESOURCE).decodeToString(),
      )
    onProgress("Bundled songs", 1, 1)
    return songs
  }

  fun loadImportedNotationSongs(): List<ShakuhachiSong> =
    Json.decodeFromString(
      midiParser.readResourceBytes(IMPORTED_NOTATION_INDEX_RESOURCE).decodeToString(),
    )

  fun loadImportedNotationSong(song: ShakuhachiSong): ShakuhachiSong {
    require(song.source == SongSource.IMPORTED) { "Song is not from the imported notation catalog" }
    val resourcePath = requireNotNull(song.notationResourcePath) { "Imported song has no notation resource path" }
    val parsedSong =
      SongNotationParser.parseSongText(
        midiParser.readResourceBytes(resourcePath).decodeToString(),
      )
    return parsedSong.copy(
      id = song.id,
      title = song.title,
      difficulty = song.difficulty,
      source = SongSource.IMPORTED,
      versionLabel = song.versionLabel,
      notationResourcePath = resourcePath,
    )
  }

  fun loadMidiSongsFromMidi(onProgress: (String, Int, Int) -> Unit = { _, _, _ -> }): List<ShakuhachiSong> {
    val midiFiles = midiParser.getMidiFilesFromResources()

    val allSongs =
      midiFiles.flatMapIndexed { index, file ->
        onProgress(file, index + 1, midiFiles.size)
        val candidates = processFile("$file.mid").candidates
        val preferredRank = candidates.firstOrNull()?.instrumentPreferenceRank
        candidates
          .takeWhile { candidate -> candidate.instrumentPreferenceRank == preferredRank }
          .map { candidate -> candidate.song }
      }

    val labelCountsByTitle =
      allSongs
        .groupBy { it.title }
        .mapValues { (_, versions) -> versions.groupingBy { it.versionLabel }.eachCount() }
    val labelIndices = mutableMapOf<Pair<String, String?>, Int>()
    return allSongs.map { song ->
      val labelCount = labelCountsByTitle[song.title]?.get(song.versionLabel) ?: 0
      if (labelCount <= 1) {
        song
      } else {
        val key = song.title to song.versionLabel
        val nextIndex = (labelIndices[key] ?: 0) + 1
        labelIndices[key] = nextIndex
        song.copy(versionLabel = "${song.versionLabel} $nextIndex")
      }
    }
  }

  fun convertMidiToShakuhachiNotes(
    midiNotes: List<MidiNote>,
    tempoBPM: Float,
    simplificationMode: MidiNoteSimplificationMode = MidiNoteSimplificationMode.PRESERVE_ATTACKS,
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

    val msPer16th = (60000.0 / tempoBPM / 4.0)
    val sortedInput = normalizedNotes.sortedBy { it.startTimeMs }
    val monophonicNotes = extractMonophonicLine(sortedInput)
    if (monophonicNotes.isEmpty()) {
      return MidiToShakuConversionResult("No convertible note segments in midi", emptyList())
    }

    val preProcessedNotes = mutableListOf<MidiNote>()
    var current = monophonicNotes[0]

    for (i in 1 until monophonicNotes.size) {
      val next = monophonicNotes[i]
      val currentStartTick = current.startTick
      val currentEndTick = current.endTick
      val nextStartTick = next.startTick
      val gap =
        if (currentEndTick != null && nextStartTick != null) {
          nextStartTick - currentEndTick
        } else {
          next.startTimeMs - (current.startTimeMs + current.durationMs)
        }
      if (
        next.midiNumber == current.midiNumber &&
        (
          gap < 0 ||
            (gap == 0L && simplificationMode == MidiNoteSimplificationMode.MERGE_TOUCHING_REATTACKS)
        )
      ) {
        val nextEndTick = next.endTick
        val mergedEndTick =
          if (currentEndTick != null && nextEndTick != null) {
            maxOf(currentEndTick, nextEndTick)
          } else {
            null
          }
        val newEndTime =
          max(current.startTimeMs + current.durationMs, next.startTimeMs + next.durationMs)
        val mergedDurationInSixteenths =
          if (
            current.startTimeInSixteenths != null &&
            current.durationInSixteenths != null &&
            next.startTimeInSixteenths != null &&
            next.durationInSixteenths != null
          ) {
            max(
              current.startTimeInSixteenths + current.durationInSixteenths,
              next.startTimeInSixteenths + next.durationInSixteenths,
            ) - current.startTimeInSixteenths
          } else {
            null
          }
        current =
          current.copy(
            durationMs = (newEndTime - current.startTimeMs).toInt(),
            durationInSixteenths = mergedDurationInSixteenths,
            endTick = mergedEndTick,
          )
      } else {
        if (gap < 0) {
          current =
            current.copy(
              durationMs = (next.startTimeMs - current.startTimeMs).toInt().coerceAtLeast(1),
              durationInSixteenths =
                if (current.startTimeInSixteenths != null && next.startTimeInSixteenths != null) {
                  (next.startTimeInSixteenths - current.startTimeInSixteenths).coerceAtLeast(0.0)
                } else {
                  null
                },
              endTick =
                if (currentStartTick != null && currentEndTick != null && nextStartTick != null) {
                  nextStartTick
                } else {
                  null
                },
            )
        }
        preProcessedNotes.add(current)
        current = next
      }
    }
    preProcessedNotes.add(current)

    var bestScore = Int.MAX_VALUE
    var bestPitchFit = Int.MAX_VALUE
    var bestCandidate: List<ShakuhachiNoteWithRegister> = emptyList()
    var bestCandidateTimings: List<KinkoNoteTiming> = emptyList()
    var lastError: String? = null

    for (startChoice in shakuhachiIntervals.keys) {
      val prevCosts = mutableMapOf<Pair<ShakuhachiNote, ShakuhachiRegister>, Int>()
      val backPointers = mutableListOf<MutableMap<Pair<ShakuhachiNote, ShakuhachiRegister>, Pair<ShakuhachiNote, ShakuhachiRegister>>>()
      prevCosts[startChoice] =
        fingeringCost(startChoice.first, startChoice.second) +
        absolutePitchCost(preProcessedNotes.first(), startChoice)
      var valid = true

      for (i in 1 until preProcessedNotes.size) {
        val midiInterval = preProcessedNotes[i].midiNumber - preProcessedNotes[i - 1].midiNumber
        val nextCosts = mutableMapOf<Pair<ShakuhachiNote, ShakuhachiRegister>, Int>()
        val nextPrev = mutableMapOf<Pair<ShakuhachiNote, ShakuhachiRegister>, Pair<ShakuhachiNote, ShakuhachiRegister>>()

        prevCosts.forEach { (prevPair, prevCost) ->
          val prevInterval = shakuhachiIntervals[prevPair] ?: return@forEach
          val nextInterval = prevInterval + midiInterval
          val possibleNotes = intervalsToNotes[nextInterval] ?: emptyList()

          for (candidate in possibleNotes) {
            val cost =
              prevCost + transitionCost(prevPair.first, prevPair.second, candidate.first, candidate.second) +
                fingeringCost(candidate.first, candidate.second) +
                absolutePitchCost(preProcessedNotes[i], candidate)
            val existing = nextCosts[candidate]
            if (existing == null || cost < existing) {
              nextCosts[candidate] = cost
              nextPrev[candidate] = prevPair
            }
          }
        }

        if (nextCosts.isEmpty()) {
          lastError = "Note out of range: interval step $midiInterval (midi ${preProcessedNotes[i].midiNumber})"
          valid = false
          break
        }

        backPointers.add(nextPrev)
        prevCosts.clear()
        prevCosts.putAll(nextCosts)
      }

      if (!valid) continue

      val endChoiceEntry = prevCosts.minByOrNull { it.value } ?: continue
      val chosenNotes = mutableListOf<Pair<ShakuhachiNote, ShakuhachiRegister>>()
      var currentPair = endChoiceEntry.key
      chosenNotes.add(currentPair)
      for (i in backPointers.indices.reversed()) {
        val prev = backPointers[i][currentPair] ?: break
        chosenNotes.add(prev)
        currentPair = prev
      }
      chosenNotes.reverse()

      if (chosenNotes.size != preProcessedNotes.size) {
        lastError = "Failed to build full note sequence"
        continue
      }

      val candidate = mutableListOf<ShakuhachiNoteWithRegister>()
      val candidateTimings = mutableListOf<KinkoNoteTiming>()
      var timingCursor = 0
      for (i in preProcessedNotes.indices) {
        val currentMidi = preProcessedNotes[i]
        val (nextNote, nextRegister) = chosenNotes[i]
        val expressionCurve =
          if (transcribeVolumeDynamics) {
            currentMidi.expressionCurve
          } else {
            currentMidi.expressionCurve.map { point -> point.copy(expression = null, tremoloAmplitude = null) }
          }
        val initialExpression = expressionCurve.firstOrNull()

        val noteDuration16th =
          quantizeNoteDuration(currentMidi.durationInSixteenths ?: currentMidi.durationMs / msPer16th)

        val midiStartInSixteenths =
          currentMidi.startTimeInSixteenths?.roundToInt() ?: (currentMidi.startTimeMs / msPer16th).roundToInt()
        val currentStartInSixteenths = maxOf(midiStartInSixteenths, timingCursor)
        val sourceDurationInSixteenths =
          (currentMidi.durationInSixteenths?.roundToInt() ?: (currentMidi.durationMs / msPer16th).roundToInt())
            .coerceAtLeast(1)
        val nextMidi = preProcessedNotes.getOrNull(i + 1)
        val nextMidiStart =
          nextMidi?.let { it.startTimeInSixteenths?.roundToInt() ?: (it.startTimeMs / msPer16th).roundToInt() }
        val currentDurationInSixteenths =
          nextMidiStart
            ?.takeIf { it > currentStartInSixteenths }
            ?.let { minOf(sourceDurationInSixteenths, it - currentStartInSixteenths) }
            ?: sourceDurationInSixteenths
        candidateTimings.add(KinkoNoteTiming(currentStartInSixteenths, currentDurationInSixteenths))
        timingCursor = currentStartInSixteenths + currentDurationInSixteenths
        candidate.add(
          ShakuhachiNoteWithRegister(
            note = nextNote,
            register = nextRegister,
            noteDuration = noteDuration16th,
            vibrato = initialExpression?.vibrato ?: currentMidi.vibrato,
            tremoloAmplitude =
              if (transcribeVolumeDynamics) {
                initialExpression?.tremoloAmplitude ?: currentMidi.tremoloAmplitude
              } else {
                0f
              },
            volume = if (transcribeVolumeDynamics) currentMidi.velocity else 1f,
            attackStrength = if (transcribeVolumeDynamics) currentMidi.velocity else 1f,
            // Zero is common even when the MIDI source supplies no release dynamics.
            releaseStrength =
              if (currentMidi.releaseVelocity == 0f) {
                DEFAULT_MIDI_RELEASE_STRENGTH
              } else {
                currentMidi.releaseVelocity.coerceAtLeast(MIN_MIDI_RELEASE_STRENGTH)
              },
            decay = initialExpression?.decay ?: currentMidi.decay,
            pitchBend = initialExpression?.pitchBend ?: currentMidi.pitchBend,
            expression =
              if (transcribeVolumeDynamics) {
                initialExpression?.expression ?: currentMidi.expression
              } else {
                1f
              },
            brightness = initialExpression?.brightness ?: currentMidi.brightness,
            aftertouch = initialExpression?.aftertouch ?: currentMidi.aftertouch,
            portamento = initialExpression?.portamento ?: currentMidi.portamento,
            expressionCurve = expressionCurve,
          ),
        )

        // Handle gap as a REST note
        if (i < preProcessedNotes.size - 1) {
          val nextStartInSixteenths = nextMidiStart!!.coerceAtLeast(timingCursor)
          val sourceGapDuration = nextStartInSixteenths - timingCursor
          if (sourceGapDuration > 0) {
            candidateTimings.add(
              KinkoNoteTiming(
                currentStartInSixteenths + currentDurationInSixteenths,
                sourceGapDuration,
              ),
            )
            candidate.add(
              ShakuhachiNoteWithRegister(
                note = ShakuhachiNote.REST,
                register = nextRegister, // Keep same register for rest
                noteDuration = sourceGapDuration,
              ),
            )
            timingCursor += sourceGapDuration
          }
        }
      }

      val pitchFit = chosenNotes.indices.sumOf { index -> absolutePitchCost(preProcessedNotes[index], chosenNotes[index]) }
      val optimized = applyRegisterOptimization(candidate)
      val complexity = computeSongComplexity(optimized)
      val cost = endChoiceEntry.value + complexity
      if (cost < bestScore) {
        bestScore = cost
        bestPitchFit = pitchFit
        bestCandidate = optimized
        bestCandidateTimings = candidateTimings
      }
    }

    return if (bestCandidate.isNotEmpty()) {
      MidiToShakuConversionResult(null, normalizeDurations(bestCandidate), bestPitchFit, bestCandidateTimings)
    } else {
      MidiToShakuConversionResult(lastError ?: "No valid conversion found", emptyList())
    }
  }

  private fun Double.roundToInt(): Int = round(this).toInt()

  companion object {
    const val BUNDLED_SONGS_RESOURCE = "bundled-songs.json"
    const val IMPORTED_NOTATION_INDEX_RESOURCE = "imported-notation-index.json"
    private const val DEFAULT_MIDI_RELEASE_STRENGTH = 0.5f
    private const val MIN_MIDI_RELEASE_STRENGTH = 0.25f // 300 ms nominal envelope release.

    fun computeSongComplexity(notes: List<ShakuhachiNoteWithRegister?>): Int {
      if (notes.isEmpty()) return 0
      var complexity = 0
      var lastRegister: ShakuhachiRegister? = null
      for (note in notes) {
        if (note === null || note.note == ShakuhachiNote.REST) continue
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
