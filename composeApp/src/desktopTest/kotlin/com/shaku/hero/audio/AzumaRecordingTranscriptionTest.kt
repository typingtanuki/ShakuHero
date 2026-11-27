package com.shaku.hero.audio

import com.shaku.hero.data.JvmAudioFileReader
import com.shaku.hero.data.JvmMidiResourceReader
import com.shaku.hero.data.MidiParser
import com.shaku.hero.data.MidiShakuConverter
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiPitchDatabase
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.ShakuhachiSong
import com.shaku.hero.data.ShakuhachiSongDatabase
import com.shaku.hero.data.SongNotationParser
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import com.shaku.hero.viewmodel.HeroUiState
import java.io.File
import javax.sound.sampled.AudioSystem
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AzumaRecordingTranscriptionTest {
  private companion object {
    const val BASELINE_FRAME_SIZE = 2048
    const val BASELINE_HOP_SIZE = 512
    const val MINIMUM_WINDOW_RELIABILITY_PERCENT = 94f
    const val MAX_PITCH_ERROR_CENTS = 100f
    const val MAX_DURATION_ERROR_PERCENT = 200.0
    const val MAX_REST_COUNT_DIFFERENCE = 1
    const val MAX_NOTE_COUNT_DIFFERENCE_PERCENT = 25.0
    const val MAX_RELATIVE_CENTS_ERROR = 100.0
    const val MIN_RELATIVE_PITCH_MATCH_PERCENT = 60.0
    const val MIN_GOT_PRODUCTION_PITCH_MATCH_PERCENT = 0.1f
    const val MIN_GOT_SCORE_MATCH_PERCENT = 30f
    const val MAX_GOT_PITCH_GAP_MS = 1_000
    const val MAX_VOLUME_ERROR_DB = 6f
    const val MIN_POWER_THRESHOLD = 0.005f

    // YIN's direct periodicity threshold is CMNDF 0.15; weaker fallback minima are not reference pitches.
    const val MIN_REFERENCE_PITCH_CONFIDENCE = 0.85f

    private val bundledSongs by lazy {
      ShakuhachiSongDatabase(MidiShakuConverter(MidiParser(JvmMidiResourceReader()))).getAllSongs()
    }
  }

  @Test
  fun chikuhoFudaijiChoshiTranscriptionToneRenderingMatchesPitchAndVolume() =
    runRecordingDiagnostic("ChikuhoFudaijiChoshi.wav", "Chikuho-ryū Fudaiji Chōshi")

  @Test
  fun minyoAraumiTranscriptionToneRenderingMatchesPitchAndVolume() = runRecordingDiagnostic("MinyoAraumi.wav", "Min-yō Araumi")

  @Test
  fun seienSanYaTranscriptionToneRenderingMatchesPitchAndVolume() = runRecordingDiagnostic("SeienSanYa.wav", "Seien-ryū San-ya")

  @Test
  fun taizanKyushuReiboTranscriptionToneRenderingMatchesPitchAndVolume() =
    runRecordingDiagnostic(
      "Taizan-ha-対山派-Kyūshū_Reibo-Taizan_Ha.wav",
      "Taizan-ha Kyūshū Reibo",
    )

  @Test
  fun tozanAsaKazeTranscriptionToneRenderingMatchesPitchAndVolume() =
    runRecordingDiagnostic(
      "Tozan-ryū-都山流-Asa_Kaze.wav",
      "Tozan-ryū Asa Kaze",
    )

  @Test
  fun tozanUmibeNoYubaeTranscriptionToneRenderingMatchesPitchAndVolume() =
    runRecordingDiagnostic(
      "Tozan-ryū-都山流-Umibe_no_Yubae.wav",
      "Tozan-ryū Umibe no Yubae",
    )

  @Test
  fun tozanZuikoTranscriptionToneRenderingMatchesPitchAndVolume() =
    runRecordingDiagnostic(
      "Tozan-ryū-都山流-Zuiko.wav",
      "Tozan-ryū Zuiko",
    )

  @Test
  fun uedaOchibaTranscriptionToneRenderingMatchesPitchAndVolume() =
    runRecordingDiagnostic(
      "Ueda-ryū-Ochiba-Ueda_Ryu.wav",
      "Ueda-ryū Ochiba",
    )

  @Test
  fun lamentOfTheStormRepeatedScoreTranscribesPassage() =
    runRecordingDiagnostic(
      "GOT-Lament-of-the-Storm.wav",
      "Lament Of The Storm - GOT",
      bundledSongId = "lament-of-the-storm",
    )

  @Test
  fun shadowsInTheFogRepeatedScoreTranscribesPassage() =
    runRecordingDiagnostic(
      "GOT-Shadows-In-The-Fog.wav",
      "Shadows In The Fog - GOT",
      bundledSongId = "shadows-in-the-fog",
    )

  @Test
  fun theSunsWarmEmbraceRepeatedScoreTranscribesPassage() =
    runRecordingDiagnostic(
      "GOT-The-Suns-Warm-Embrace.wav",
      "The Sun's Warm Embrace - GOT",
      bundledSongId = "sun-warm-embrace",
    )

  @Test
  fun passageAlignmentMatchesEquivalentFingeringsButRejectsDifferentPitches() {
    val expected =
      listOf(
        ShakuhachiNote.RO to ShakuhachiRegister.KAN,
        ShakuhachiNote.TSU to ShakuhachiRegister.KAN,
        ShakuhachiNote.RE to ShakuhachiRegister.KAN,
      )
    val equivalent =
      listOf(
        ShakuhachiNote.HI to ShakuhachiRegister.OTSU,
        ShakuhachiNote.TSU to ShakuhachiRegister.KAN,
        ShakuhachiNote.RE to ShakuhachiRegister.KAN,
      )
    assertEquals(3, alignScorePassage(expected, equivalent).matchedNoteCount)
    val wrongPitch = equivalent.toMutableList()
    wrongPitch[0] = ShakuhachiNote.HI_M to ShakuhachiRegister.OTSU
    assertEquals(2, alignScorePassage(expected, wrongPitch).matchedNoteCount)
  }

  @Test
  fun measuredDurationsUseTheScoreGridTempo() {
    assertEquals(1.6, measuredDurationInGridUnits(300.0, 80), 0.0001)
    assertEquals(2.0, measuredDurationInGridUnits(300.0, 100), 0.0001)
  }

  @Test
  fun gotTranscriptionSixteenthGridFeatureDiagnostic() {
    val gotRecordings =
      listOf(
        "GOT-Lament-of-the-Storm.wav" to "lament-of-the-storm",
        "GOT-Shadows-In-The-Fog.wav" to "shadows-in-the-fog",
        "GOT-The-Suns-Warm-Embrace.wav" to "sun-warm-embrace",
      )
    val songDatabase = ShakuhachiSongDatabase(MidiShakuConverter(MidiParser(JvmMidiResourceReader())))
    val gridBpm = HeroUiState().bpm
    gotRecordings.forEach { recordingAndSong ->
      val recordingFile = File("../media/test_data/${recordingAndSong.first}")
      assertTrue(recordingFile.isFile, "Missing GOT recording: ${recordingFile.path}")
      val transcription = AudioFileTranscriber(JvmAudioFileReader()).transcribe(recordingFile.path, ShakuhachiLength.L_1_8)
      val reference =
        songDatabase.getSongById(recordingAndSong.second)
          ?: error("Missing bundled GOT score ${recordingAndSong.second}")
      val sourceAudio = readMonoPcm16(recordingFile)
      val sourcePyinFrames =
        PyinPitchDetector(frameSizeSamples = 4_096).analyze(
          sourceAudio.samples,
          sourceAudio.sampleRate,
          hopSizeSamples = 512,
        )
      if (recordingAndSong.second == "lament-of-the-storm") {
        sourcePyinFrames
          .filter { frame ->
            val centerMs = (frame.startSample + 2_048) * 1_000.0 / sourceAudio.sampleRate
            centerMs in 3_500.0..7_000.0
          }.filterIndexed { index, _ -> index % 8 == 0 }
          .forEach { frame ->
            val centerMs = (frame.startSample + 2_048) * 1_000.0 / sourceAudio.sampleRate
            val candidates =
              frame.candidates.joinToString { candidate ->
                "${candidate.pitchHz?.roundToInt() ?: 0}Hz:${(candidate.probability * 100).roundToInt()}%"
              }
            println(
              "Lament pYIN ${centerMs.roundToInt()}ms selected=${frame.selected.pitchHz?.roundToInt()}Hz " +
                "candidates=[$candidates] rms=${frame.signalRms}",
            )
          }
      }
      val sourcePitchWindows =
        pitchWindows(sourceAudio.samples, sourceAudio.sampleRate, BASELINE_FRAME_SIZE, BASELINE_HOP_SIZE)
      val actualEvents =
        transcription.untransposedNotes.filter { note -> note.note != ShakuhachiNote.PHRASE_END && note.noteDuration > 0 }
      printSixteenthGridFeatureDiagnostic(
        trackName = recordingAndSong.first,
        reference = reference,
        actualEvents = actualEvents,
        knownVibratoNoteNumbers = if (recordingAndSong.second == "sun-warm-embrace") setOf(2, 5, 8) else emptySet(),
        sourcePitchWindows = sourcePitchWindows,
        sourceAudioSamples = sourceAudio.samples,
        sourcePyinFrames = sourcePyinFrames,
        sourceSampleRate = sourceAudio.sampleRate,
        gridBpm = gridBpm,
        actualLength = transcription.length,
      )
    }
  }

  @Test
  fun pyinTranscriptionMatchesBundledGotNoteDurationsWithoutPitchChecks() {
    val gotRecordings =
      listOf(
        "GOT-Shadows-In-The-Fog.wav" to "shadows-in-the-fog",
        "GOT-The-Suns-Warm-Embrace.wav" to "sun-warm-embrace",
      )
    val songDatabase = ShakuhachiSongDatabase(MidiShakuConverter(MidiParser(JvmMidiResourceReader())))
    val failures = mutableListOf<String>()

    gotRecordings.forEach { recordingAndSong ->
      val recordingFile = File("../media/test_data/${recordingAndSong.first}")
      assertTrue(recordingFile.isFile, "Missing GOT recording: ${recordingFile.path}")
      // This score-alignment diagnostic uses cleanup; default transcription preserves uncertain events.
      val transcription =
        AudioFileTranscriber(JvmAudioFileReader())
          .transcribe(
            recordingFile.path,
            ShakuhachiLength.L_1_8,
            cleanupMode = TranscriptionCleanupMode.AGGRESSIVE,
          )
      val reference =
        songDatabase.getSongById(recordingAndSong.second)
          ?: error("Missing bundled GOT score ${recordingAndSong.second}")
      val playerDefaultBpm = HeroUiState().bpm
      val expectedEventIndices =
        reference.notes.indices.filter { index ->
          val note = reference.notes[index]
          note.note != ShakuhachiNote.PHRASE_END && note.noteDuration > 0
        }
      val expectedDurationMs =
        expectedEventIndices.map { index ->
          reference
            .durationMsAt(
              reference.noteStartInSixteenths(index),
              reference.noteDurationInSixteenths(index),
              playerDefaultBpm.toFloat(),
              reference.notes[index].measuredDurationMs,
            ).toDouble()
        }
      val actualEvents =
        transcription.notes.filter { note -> note.note != ShakuhachiNote.PHRASE_END && note.noteDuration > 0 }
      val actualEventDurationsMs =
        actualEvents.map { note ->
          note.measuredDurationMs?.toDouble() ?: note.noteDuration * 15_000.0 / transcription.bpm
        }

      val comparison =
        bestDurationWindow(
          expectedDurationMs,
          expectedEventIndices.count { index -> reference.notes[index].note == ShakuhachiNote.REST },
          actualEvents,
          transcription.bpm,
          playerDefaultBpm,
        )
      val passageStartMs = transcription.leadingSilenceMs + actualEventDurationsMs.take(comparison.startIndex).sum()
      val passageEndMs = transcription.leadingSilenceMs + actualEventDurationsMs.take(comparison.endIndexExclusive).sum()
      val restEventTimesMs =
        actualEvents.indices.mapNotNull { index ->
          if (index in comparison.startIndex until comparison.endIndexExclusive && actualEvents[index].note == ShakuhachiNote.REST) {
            val startMs = transcription.leadingSilenceMs + actualEventDurationsMs.take(index).sum()
            "$startMs+${actualEventDurationsMs[index]}"
          } else {
            null
          }
        }
      if (abs(comparison.actualRestCount - comparison.expectedRestCount) > MAX_REST_COUNT_DIFFERENCE) {
        failures.add(
          "${recordingAndSong.first}: REST count ${comparison.actualRestCount}, expected ${comparison.expectedRestCount}",
        )
      }
      println(
        "${recordingAndSong.first} duration-only match at player default $playerDefaultBpm BPM " +
          "(source BPM ${transcription.bpm}): " +
          "meanError=${"%.1f".format(comparison.meanAbsoluteErrorPercent)}%, " +
          "worstError=${"%.1f".format(comparison.worstAbsoluteErrorPercent)}%, " +
          "passage=${"%.0f".format(comparison.actualTotalDurationMs)}ms/" +
          "${"%.0f".format(comparison.expectedTotalDurationMs)}ms, " +
          "rests=${comparison.actualRestCount}/${comparison.expectedRestCount}, " +
          "events=${expectedDurationMs.size}, passageNotes=${comparison.startIndex}..${comparison.endIndexExclusive}, " +
          "sourceWindow=${(passageStartMs - 4_000.0).coerceAtLeast(0.0)}..${passageEndMs + 4_000.0}ms, " +
          "restEventStart+durationMs=$restEventTimesMs",
      )
      if (
        comparison.meanAbsoluteErrorPercent > MAX_DURATION_ERROR_PERCENT ||
        comparison.passageDurationErrorPercent > MAX_DURATION_ERROR_PERCENT
      ) {
        val selectedEvents = actualEvents.subList(comparison.startIndex, comparison.endIndexExclusive)
        val actualProfile =
          selectedEvents.mapIndexed { index, event ->
            "${if (event.note == ShakuhachiNote.REST) "R" else "N"}:${"%.0f".format(comparison.actualEventDurationsMs[index])}"
          }
        val expectedProfile = comparison.expectedEventDurationsMs.map { durationMs -> "%.0f".format(durationMs) }
        failures.add(
          "${recordingAndSong.first}: note error ${"%.1f".format(comparison.meanAbsoluteErrorPercent)}%, " +
            "passage-duration error ${"%.1f".format(comparison.passageDurationErrorPercent)}%, " +
            "expected ms=$expectedProfile, actual event ms at $playerDefaultBpm BPM=$actualProfile",
        )
      }
    }
    assertTrue(failures.isEmpty(), "GOT duration-only comparison failed: ${failures.joinToString()}")
  }

  @Test
  fun pyinNoteCountIsSimilarBeforeRelativeCentsAreCompared() {
    val gotRecordings =
      listOf(
        "GOT-Shadows-In-The-Fog.wav" to "shadows-in-the-fog",
        "GOT-The-Suns-Warm-Embrace.wav" to "sun-warm-embrace",
      )
    val songDatabase = ShakuhachiSongDatabase(MidiShakuConverter(MidiParser(JvmMidiResourceReader())))
    val failures = mutableListOf<String>()

    gotRecordings.forEach { recordingAndSong ->
      val recordingFile = File("../media/test_data/${recordingAndSong.first}")
      assertTrue(recordingFile.isFile, "Missing GOT recording: ${recordingFile.path}")
      val transcription = AudioFileTranscriber(JvmAudioFileReader()).transcribeContinuousMelody(recordingFile.path, ShakuhachiLength.L_1_8)
      val reference =
        songDatabase.getSongById(recordingAndSong.second)
          ?: error("Missing bundled GOT score ${recordingAndSong.second}")
      val expected = relativePitchCents(reference.notes, ShakuhachiLength.L_1_8)
      val actual = relativePitchCents(transcription.notes, transcription.length)
      val alignment = alignRelativeCents(expected, actual)
      val countDifference = abs(alignment.actualNoteCount - expected.size)
      val allowedCountDifference = maxOf(2, (expected.size * MAX_NOTE_COUNT_DIFFERENCE_PERCENT / 100.0).roundToInt())
      val noteCountMatches = countDifference <= allowedCountDifference
      println(
        "${recordingAndSong.first} note-count match: expected=${expected.size}, " +
          "matched-passage=${alignment.actualNoteCount}, transcription-BPM=${transcription.bpm}, length=${transcription.length}, " +
          "tuning=${transcription.recordingTuning}, " +
          "allowed=±$allowedCountDifference, " +
          "range=${alignment.actualStartIndex}..${alignment.actualStartIndex + alignment.actualNoteCount}",
      )
      if (!noteCountMatches) {
        failures.add(
          "${recordingAndSong.first}: matched passage has ${alignment.actualNoteCount} notes; " +
            "expected ${expected.size} ± $allowedCountDifference",
        )
      }
      if (noteCountMatches) {
        println(
          "${recordingAndSong.first} relative-cents F1: " +
            "${alignment.alignmentF1Percent}%, recall=${alignment.pitchRecallPercent}% " +
            "(${alignment.matchedCount}/${expected.size}), " +
            "first-note normalized, tolerance=${MAX_RELATIVE_CENTS_ERROR.toInt()}c",
        )
        if (alignment.alignmentF1Percent < MIN_RELATIVE_PITCH_MATCH_PERCENT) {
          failures.add(
            "${recordingAndSong.first}: relative-cents F1 ${alignment.alignmentF1Percent}% " +
              "(${alignment.matchedCount}/${expected.size})",
          )
        }
      } else {
        println("${recordingAndSong.first} relative-cents skipped: matched-passage note count differs")
      }
    }
    assertTrue(
      failures.isEmpty(),
      "GOT note-count or relative-cents comparison failed: ${failures.joinToString()}",
    )
  }

  private fun runPassageAlignedDiagnostic(
    recordingFile: File,
    trackName: String,
    bundledSongId: String,
  ) {
    assertTrue(recordingFile.isFile, "Missing test recording: ${recordingFile.path}")
    val recording = readMonoPcm16(recordingFile)
    val preferredLength = ShakuhachiLength.L_1_8
    val tempoEstimate = TempoDetector.detect(recording.samples, recording.sampleRate)
    val detectedBpm = TempoDetector.bpmOrDefault(tempoEstimate)
    val production = AudioFileTranscriber(JvmAudioFileReader()).transcribe(recordingFile.path, preferredLength)
    val length = production.length
    println(
      "$trackName pYIN fit: length=${production.length.value}, tuning=${production.recordingTuning}, " +
        "playableKeyShift=${production.notationTranspositionSemitones} semitones (source-pitch comparison below)",
    )
    val referenceSong =
      bundledSongs.singleOrNull { song -> song.id == bundledSongId } ?: error("Missing bundled reference song $bundledSongId")
    val expectedPassage = pitchSequence(referenceSong.notes)
    val sourceWindow = selectSourceWindow(recording.samples, recording.sampleRate)
    val sourceWindows =
      pitchWindows(
        recording.samples,
        recording.sampleRate,
        sourceWindow.first,
        sourceWindow.second,
        minimumConfidence = MIN_REFERENCE_PITCH_CONFIDENCE,
      )
    val candidates =
      listOf(40, 50, 60, 70, 80, FluteTranscriptionEngine.TranscriptionConfig.MAX_BPM)
        .map { maxBpm -> maxBpm to detectedBpm.coerceIn(FluteTranscriptionEngine.TranscriptionConfig.MIN_BPM, maxBpm) }
        .distinctBy { candidate -> candidate.second }
    var productionComparison: WindowComparison? = null
    var productionScoreMatchPercent = 0f
    var productionPassageDurationMs = 0.0
    var productionVolumeNoteCount = 0
    var multiPassComparison: WindowComparison? = null
    var multiPassScoreMatchPercent = 0f
    var multiPassPassageDurationMs = 0.0
    var multiPassVolumeNoteCount = 0

    fun transcribeWithYin(
      bpm: Int,
      multiPass: Boolean,
    ): Pair<List<ShakuhachiNoteWithRegister>, Long> {
      val session =
        FluteTranscriptionEngine().createSession(
          FluteTranscriptionEngine.TranscriptionConfig(length, bpm, multiPass),
          recording.sampleRate,
        )
      session.addSamples(recording.samples)
      return session.finish() to session.leadingSilenceMs
    }

    candidates.forEach { candidate ->
      val maxBpm = candidate.first
      val bpm = candidate.second
      val transcriptions =
        if (bpm == production.bpm) {
          listOf(
            false to (production.untransposedNotes to production.leadingSilenceMs),
            true to transcribeWithYin(bpm, multiPass = true),
          )
        } else {
          listOf(false to transcribeWithYin(bpm, multiPass = false))
        }
      transcriptions.forEach { mode ->
        val multiPass = mode.first
        val transcription = mode.second.first
        val leadingSilenceMs = mode.second.second
        val notationText = SongNotationParser.toNotationString(transcription, null)
        val notationNotes = SongNotationParser.parseNotation(notationText).second
        assertEquals(
          pitchSequence(transcription),
          pitchSequence(notationNotes),
          "Notation export changed pitch sequence for $trackName at $bpm BPM",
        )
        assertEquals(transcription.size, notationNotes.size, "Notation export changed event count for $trackName at $bpm BPM")
        assertEquals(
          transcription.map { note -> note.noteDuration },
          notationNotes.map { note -> note.noteDuration },
          "Notation export changed note durations for $trackName at $bpm BPM",
        )
        assertEquals(
          transcription.map { note -> note.volumeFadeCount to note.volumeCrescendoCount },
          notationNotes.map { note -> note.volumeFadeCount to note.volumeCrescendoCount },
          "Notation export changed volume ramps for $trackName at $bpm BPM",
        )

        val actualEvents = indexedPitchEvents(notationNotes)
        val alignment = alignScorePassage(expectedPassage, actualEvents.map { event -> event.first })
        assertTrue(alignment.matchedNoteCount > 0, "No bundled score passage matched the transcription for $trackName at $bpm BPM")
        val passageRange =
          actualEvents[alignment.actualStartEvent].second..actualEvents[alignment.actualEndEventExclusive - 1].second
        val sourcePassageStartMs =
          leadingSilenceMs +
            transcription.take(passageRange.first).sumOf { note ->
              note.measuredDurationMs?.toDouble() ?: note.noteDuration * 15_000.0 / bpm
            }
        val sourcePassageEndMs =
          leadingSilenceMs +
            transcription.take(passageRange.last + 1).sumOf { note ->
              note.measuredDurationMs?.toDouble() ?: note.noteDuration * 15_000.0 / bpm
            }
        if (!multiPass && bpm == production.bpm) {
          printScorePassageEventDiagnostics(trackName, expectedPassage, actualEvents, notationNotes, alignment, bpm)
        }
        val scoreMatchPercent = alignment.scoreMatchPercent
        val rendered = ToneGeneratorTestRenderer.renderNotes(notationNotes, length, bpm, recording.sampleRate)
        val renderedWindows =
          pitchWindows(rendered, recording.sampleRate, sourceWindow.first, sourceWindow.second, measureQuietTones = true)
        val alignedWindows =
          passageAlignedWindows(
            sourceWindows,
            renderedWindows,
            transcription,
            notationNotes,
            passageRange,
            leadingSilenceMs,
            bpm,
            recording.sampleRate,
            sourceWindow.first,
            sourceWindow.second,
          )
        val comparison = compareWindows(alignedWindows.first, alignedWindows.second, sourceWindow.second, recording.sampleRate)
        val sourcePassageDurationMs =
          (passageRange.first..passageRange.last).sumOf { noteIndex ->
            transcription[noteIndex].measuredDurationMs?.toDouble()
              ?: transcription[noteIndex].noteDuration * 15_000.0 / bpm
          }
        val renderedPassageDurationMs =
          (passageRange.first..passageRange.last).sumOf { noteIndex ->
            notationNotes[noteIndex].noteDuration * 15_000.0 / bpm
          }
        val volumeNoteCount =
          notationNotes.count { note ->
            note.volume < 0.95f || note.volumeFadeCount > 0 || note.volumeCrescendoCount > 0
          }
        println(
          "$trackName passage mode=${if (multiPass) "multi-pass" else "baseline"}: " +
            "rawTempo=${tempoEstimate?.bpm ?: "default"} confidence=${tempoEstimate?.confidence ?: 0f}, " +
            "maxBpm=$maxBpm bpm=$bpm, " +
            "score=${alignment.matchedNoteCount}/${expectedPassage.size} (${"%.1f".format(scoreMatchPercent)}%), " +
            "passageNotes=${passageRange.first}..${passageRange.last}, " +
            "passageDuration=${"%.1f".format(sourcePassageDurationMs / 1000.0)}s/" +
            "${"%.1f".format(renderedPassageDurationMs / 1000.0)}s, " +
            "window=${sourceWindow.first} samples (${sourceWindow.first * 1000 / recording.sampleRate}ms), " +
            "pitchCoverage=${"%.1f".format(comparison.pitchCoveragePercent)}% " +
            "(${comparison.pairedPitchWindows}/${comparison.sourcePitchWindows}), " +
            "pitchMatch=${"%.1f".format(comparison.pitchMatchPercent)}%, " +
            "volumeMatch=${"%.1f".format(comparison.volumeMatchPercent)}%, " +
            "sourceWindow=${(sourcePassageStartMs - 4_000.0).coerceAtLeast(0.0).toLong()}.." +
            "${(sourcePassageEndMs + 4_000.0).toLong()}ms, " +
            "longestPitchGap=${comparison.longestPitchGapMs}ms, volumeNotes=$volumeNoteCount",
        )
        if (bpm == production.bpm) {
          if (multiPass) {
            multiPassComparison = comparison
            multiPassScoreMatchPercent = scoreMatchPercent
            multiPassPassageDurationMs = renderedPassageDurationMs
            multiPassVolumeNoteCount = volumeNoteCount
          } else {
            productionComparison = comparison
            productionScoreMatchPercent = scoreMatchPercent
            productionPassageDurationMs = renderedPassageDurationMs
            productionVolumeNoteCount = volumeNoteCount
          }
        }
      }
    }

    val refinedComparison = multiPassComparison ?: error("Multi-pass transcription was not evaluated.")
    println(
      "$trackName multi-pass delta: " +
        "scoreMatch=${"%.1f".format(multiPassScoreMatchPercent - productionScoreMatchPercent)}pp, " +
        "pitchCoverage=${"%.1f".format(refinedComparison.pitchCoveragePercent - (productionComparison?.pitchCoveragePercent ?: 0f))}pp, " +
        "pitchMatch=${"%.1f".format(refinedComparison.pitchMatchPercent - (productionComparison?.pitchMatchPercent ?: 0f))}pp, " +
        "volumeMatch=${"%.1f".format(refinedComparison.volumeMatchPercent - (productionComparison?.volumeMatchPercent ?: 0f))}pp, " +
        "longestPitchGap=${refinedComparison.longestPitchGapMs - (productionComparison?.longestPitchGapMs ?: 0)}ms, " +
        "duration=${"%.1f".format((multiPassPassageDurationMs - productionPassageDurationMs) / 1000.0)}s, " +
        "volumeNotes=${multiPassVolumeNoteCount - productionVolumeNoteCount}",
    )

    val minimumPitchMatchPercent =
      if (bundledSongId == "lament-of-the-storm") 60f else MIN_GOT_PRODUCTION_PITCH_MATCH_PERCENT
    println("$trackName pitch-match gate: $minimumPitchMatchPercent%")
    val defaultComparison = productionComparison ?: error("Production BPM was not included in the clamp experiment.")
    assertTrue(defaultComparison.pitchCoveragePercent >= 70f, "Passage pitch coverage below 70%: $defaultComparison")
    assertTrue(
      defaultComparison.pitchMatchPercent >= minimumPitchMatchPercent,
      "Passage pitch match below $minimumPitchMatchPercent%: $defaultComparison",
    )
    println("$trackName score-match gate: $MIN_GOT_SCORE_MATCH_PERCENT%")
    assertTrue(
      productionScoreMatchPercent >= MIN_GOT_SCORE_MATCH_PERCENT,
      "Bundled passage score match below $MIN_GOT_SCORE_MATCH_PERCENT%: $productionScoreMatchPercent%",
    )
    assertTrue(productionPassageDurationMs > 0.0, "The transcribed score passage has no duration for $trackName")
    println("$trackName pitch-gap gate: ${MAX_GOT_PITCH_GAP_MS}ms")
    assertTrue(
      defaultComparison.longestPitchGapMs <= MAX_GOT_PITCH_GAP_MS,
      "Passage has an excessively long pitch gap: $defaultComparison",
    )
  }

  private fun indexedPitchEvents(notes: List<ShakuhachiNoteWithRegister>): List<Pair<Pair<ShakuhachiNote, ShakuhachiRegister>, Int>> {
    val result = mutableListOf<Pair<Pair<ShakuhachiNote, ShakuhachiRegister>, Int>>()
    notes.forEachIndexed { index, note ->
      if (note.note == ShakuhachiNote.REST || note.note == ShakuhachiNote.PHRASE_END) return@forEachIndexed
      val pitch = note.note to note.register
      if (result.lastOrNull()?.first != pitch) result.add(pitch to index)
    }
    return result
  }

  // shortcut: search a bounded one-passage window; upgrade to score/audio DTW if note fragmentation exceeds 1.5× the reference.
  private fun alignScorePassage(
    expected: List<Pair<ShakuhachiNote, ShakuhachiRegister>>,
    actual: List<Pair<ShakuhachiNote, ShakuhachiRegister>>,
  ): ScorePassageAlignment {
    val expectedIntervals = expected.map { pitch -> pitch.first.intervalFromRo + pitch.second.registerShift }
    val actualIntervals = actual.map { pitch -> pitch.first.intervalFromRo + pitch.second.registerShift }
    val minimumWindowSize = maxOf(1, expected.size / 2)
    val maximumWindowSize = minOf(actual.size, maxOf(minimumWindowSize, expected.size * 3 / 2))
    var bestMatchedPairs = emptyList<Pair<Int, Int>>()
    for (windowSize in minimumWindowSize..maximumWindowSize) {
      for (start in 0..actual.size - windowSize) {
        val matches =
          longestCommonSubsequenceEventIndices(
            expectedIntervals,
            actualIntervals.subList(start, start + windowSize),
          ).map { pair -> pair.first to pair.second + start }
        val bestSpan =
          bestMatchedPairs.lastOrNull()?.second?.minus(bestMatchedPairs.first().second) ?: Int.MAX_VALUE
        val matchSpan = matches.lastOrNull()?.second?.minus(matches.firstOrNull()?.second ?: 0) ?: Int.MAX_VALUE
        if (matches.size > bestMatchedPairs.size || matches.size == bestMatchedPairs.size && matchSpan < bestSpan) {
          bestMatchedPairs = matches
        }
      }
    }
    return ScorePassageAlignment(
      actualStartEvent = bestMatchedPairs.firstOrNull()?.second ?: 0,
      actualEndEventExclusive = (bestMatchedPairs.lastOrNull()?.second ?: -1) + 1,
      matchedNoteCount = bestMatchedPairs.size,
      scoreMatchPercent = if (expected.isEmpty()) 0f else bestMatchedPairs.size * 100f / expected.size,
      matchedPairs = bestMatchedPairs,
    )
  }

  private fun printScorePassageEventDiagnostics(
    trackName: String,
    expected: List<Pair<ShakuhachiNote, ShakuhachiRegister>>,
    actual: List<Pair<Pair<ShakuhachiNote, ShakuhachiRegister>, Int>>,
    actualNotes: List<ShakuhachiNoteWithRegister>,
    alignment: ScorePassageAlignment,
    bpm: Int,
  ) {
    val matchedScoreIndices = alignment.matchedPairs.map { pair -> pair.first }.toSet()
    val matchedActualIndices = alignment.matchedPairs.map { pair -> pair.second }.toSet()
    val passageIndices = alignment.actualStartEvent until alignment.actualEndEventExclusive

    fun pitchLabel(pitch: Pair<ShakuhachiNote, ShakuhachiRegister>): String = "${pitch.first}/${pitch.second}"

    val expectedEvents =
      expected.mapIndexed { index, pitch ->
        "$index=${pitchLabel(pitch)}${if (index in matchedScoreIndices) "" else "*"}"
      }
    val detectedEvents =
      passageIndices.map { eventIndex ->
        val event = actual[eventIndex]
        val note = actualNotes[event.second]
        val durationMs = note.measuredDurationMs ?: note.noteDuration * 15_000.0 / bpm
        "$eventIndex=${pitchLabel(event.first)}(${event.second},${"%.0f".format(durationMs)}ms)" +
          if (eventIndex in matchedActualIndices) "" else "*"
      }
    val missingScoreEvents =
      expected.indices
        .filter { index -> index !in matchedScoreIndices }
        .joinToString { index -> "$index=${pitchLabel(expected[index])}" }
    val extraDetectedEvents =
      passageIndices
        .filter { index -> index !in matchedActualIndices }
        .joinToString { index -> "$index=${pitchLabel(actual[index].first)}" }
    val matchedEvents =
      alignment.matchedPairs.joinToString { pair ->
        "${pair.first}=${pitchLabel(expected[pair.first])} -> " +
          "${pair.second}=${pitchLabel(actual[pair.second].first)}"
      }

    println("$trackName score alignment (exact-pitch LCS; * = unmatched)")
    println("$trackName human events: ${expectedEvents.joinToString(" | ")}")
    println("$trackName detected passage: ${detectedEvents.joinToString(" | ")}")
    println("$trackName matched events: $matchedEvents")
    println("$trackName missing human events: ${missingScoreEvents.ifEmpty { "none" }}")
    println("$trackName extra detected events: ${extraDetectedEvents.ifEmpty { "none" }}")
  }

  private fun selectSourceWindow(
    source: FloatArray,
    sampleRate: Int,
  ): Pair<Int, Int> {
    val baseline =
      pitchWindows(source, sampleRate, BASELINE_FRAME_SIZE, BASELINE_HOP_SIZE, minimumConfidence = MIN_REFERENCE_PITCH_CONFIDENCE)
    val candidates = listOf(128, 192, 256, 320, 384, 512, 768, 1024, 1536, BASELINE_FRAME_SIZE)
    val diagnostics = mutableListOf<String>()
    candidates.forEach { windowSize ->
      val hopSize = minOf(windowSize / 2, BASELINE_HOP_SIZE)
      val windows = pitchWindows(source, sampleRate, windowSize, hopSize, minimumConfidence = MIN_REFERENCE_PITCH_CONFIDENCE)
      val reliability = pitchReliability(baseline, windows, windowSize, hopSize)
      diagnostics.add("$windowSize samples: ${"%.1f".format(reliability)}%")
      if (reliability >= MINIMUM_WINDOW_RELIABILITY_PERCENT) return windowSize to hopSize
    }
    error("No source window matched the 2048-sample baseline reliably: ${diagnostics.joinToString()}")
  }

  private fun passageAlignedWindows(
    sourceWindows: List<PitchWindow>,
    renderedWindows: List<PitchWindow>,
    sourceNotes: List<ShakuhachiNoteWithRegister>,
    renderedNotes: List<ShakuhachiNoteWithRegister>,
    passageRange: IntRange,
    leadingSilenceMs: Long,
    bpm: Int,
    sampleRate: Int,
    frameSize: Int,
    hopSize: Int,
  ): Pair<List<PitchWindow>, List<PitchWindow>> {
    val alignedSource = mutableListOf<PitchWindow>()
    val alignedRendered = mutableListOf<PitchWindow>()
    var sourceStartMs = leadingSilenceMs.toDouble()
    var renderedStartSample = 0
    var renderedWindowIndex = 0
    sourceNotes.indices.forEach { noteIndex ->
      val sourceNote = sourceNotes[noteIndex]
      val renderedNote = renderedNotes[noteIndex]
      val sourceDurationMs = sourceNote.measuredDurationMs?.toDouble() ?: sourceNote.noteDuration * 15_000.0 / bpm
      val renderedSampleCount = ((renderedNote.noteDuration * 15_000.0 / bpm).toLong() * sampleRate / 1000.0).roundToInt()
      val renderedEndSample = renderedStartSample + renderedSampleCount
      if (noteIndex in passageRange && sourceDurationMs > 0.0 && renderedSampleCount > 0) {
        while (
          renderedWindowIndex < renderedWindows.size &&
          renderedWindows[renderedWindowIndex].startSample + frameSize / 2 < renderedStartSample
        ) {
          renderedWindowIndex++
        }
        while (renderedWindowIndex < renderedWindows.size) {
          val renderedWindow = renderedWindows[renderedWindowIndex]
          val renderedCenterSample = renderedWindow.startSample + frameSize / 2
          if (renderedCenterSample >= renderedEndSample) break
          val progress = (renderedCenterSample - renderedStartSample).toDouble() / renderedSampleCount
          val sourceCenterSample = (sourceStartMs + sourceDurationMs * progress) * sampleRate / 1000.0
          val sourceIndex =
            ((sourceCenterSample - frameSize / 2.0) / hopSize)
              .roundToInt()
              .coerceIn(0, sourceWindows.lastIndex)
          alignedSource.add(sourceWindows[sourceIndex].copy(startSample = renderedWindow.startSample))
          alignedRendered.add(renderedWindow)
          renderedWindowIndex++
        }
      }
      sourceStartMs += sourceDurationMs
      renderedStartSample = renderedEndSample
    }
    return alignedSource to alignedRendered
  }

  private fun runRecordingDiagnostic(
    recordingName: String,
    trackName: String,
    bundledSongId: String? = null,
  ) {
    val recordingFile = File("../media/test_data/$recordingName")
    if (bundledSongId != null) {
      runPassageAlignedDiagnostic(recordingFile, trackName, bundledSongId)
    } else {
      runRecordingDiagnostic(recordingFile, trackName)
    }
  }

  private fun runRecordingDiagnostic(
    recordingFile: File,
    trackName: String,
  ) {
    val recording = readMonoPcm16(recordingFile)
    val bpm = 80
    val candidateFrames =
      PyinPitchDetector(frameSizeSamples = 4096).analyze(
        recording.samples,
        recording.sampleRate,
        hopSizeSamples = 512,
      )

    fun rms(
      start: Int,
      end: Int,
    ): Float {
      var sumSquares = 0.0
      var count = 0
      for (index in start until end.coerceAtMost(recording.samples.size)) {
        val sample = recording.samples[index].toDouble()
        sumSquares += sample * sample
        count++
      }
      return if (count == 0) 0f else sqrt(sumSquares / count).toFloat()
    }
    val diagnosticFrames =
      candidateFrames.map { frame ->
        PitchFrameEvidence(
          startSample = frame.startSample,
          frameSize = 4096,
          pitch = frame.selected.pitchHz,
          confidence = frame.selected.probability,
          shortRms = rms(frame.startSample, frame.startSample + 512),
          frameRms = frame.signalRms,
        )
      }
    val transcriptionResult =
      AudioFileTranscriber(JvmAudioFileReader()).transcribeSamples(
        recording.samples,
        recording.sampleRate,
        preferredLength = ShakuhachiLength.L_1_8,
        bpmOverride = bpm,
      )
    val length = transcriptionResult.length
    val transcription = transcriptionResult.untransposedNotes
    val notationText = SongNotationParser.toNotationString(transcription, null)
    val notationNotes = SongNotationParser.parseNotation(notationText).second
    assertEquals(pitchSequence(transcription), pitchSequence(notationNotes), "Notation export changed pitch sequence for $trackName")
    assertEquals(
      transcription.map { note -> note.volumeFadeCount to note.volumeCrescendoCount },
      notationNotes.map { note -> note.volumeFadeCount to note.volumeCrescendoCount },
      "Notation export changed volume ramps for $trackName",
    )
    val rendered = ToneGeneratorTestRenderer.renderNotes(notationNotes, length, bpm, recording.sampleRate)
    val flatRendered =
      ToneGeneratorTestRenderer.renderNotes(
        notationNotes.map { note -> note.copy(volume = 1f, volumeFadeCount = 0, volumeCrescendoCount = 0) },
        length,
        bpm,
        recording.sampleRate,
      )
    val startingVolumeRendered =
      ToneGeneratorTestRenderer.renderNotes(
        notationNotes.map { note -> note.copy(volumeFadeCount = 0, volumeCrescendoCount = 0) },
        length,
        bpm,
        recording.sampleRate,
      )
    val sourceStart =
      firstVoicedSample(recording.samples, recording.sampleRate)
        ?: error("No voiced start was detected in $trackName.")
    val renderedStart =
      firstVoicedSample(rendered, recording.sampleRate)
        ?: error("No voiced start was detected in the rendered transcription.")

    val sourceFromOnset = recording.samples.copyOfRange(sourceStart, recording.samples.size)
    val renderedFromOnset = rendered.copyOfRange(renderedStart, rendered.size)
    val windowSelection = selectShortestReliableWindow(sourceFromOnset, renderedFromOnset, recording.sampleRate)
    val sourceTrailingSilenceMs =
      trailingLowVolumeMs(windowSelection.sourceWindows, sourceFromOnset.size, windowSelection.windowSize, recording.sampleRate)
    val renderedTrailingSilenceMs =
      trailingLowVolumeMs(windowSelection.renderedWindows, renderedFromOnset.size, windowSelection.windowSize, recording.sampleRate)
    val comparison =
      compareWindows(
        windowSelection.sourceWindows,
        windowSelection.renderedWindows,
        windowSelection.hopSize,
        recording.sampleRate,
      )
    val flatRenderedStart =
      firstVoicedSample(flatRendered, recording.sampleRate)
        ?: error("No voiced start was detected in the flat-volume transcription.")
    val flatRenderedFromOnset = flatRendered.copyOfRange(flatRenderedStart, flatRendered.size)
    val flatWindows =
      pitchWindows(
        flatRenderedFromOnset,
        recording.sampleRate,
        windowSelection.windowSize,
        windowSelection.hopSize,
      )
    val flatComparison =
      compareWindows(
        windowSelection.sourceWindows,
        flatWindows,
        windowSelection.hopSize,
        recording.sampleRate,
      )
    val startingVolumeStart =
      firstVoicedSample(startingVolumeRendered, recording.sampleRate)
        ?: error("No voiced start was detected in the starting-volume transcription.")
    val startingVolumeFromOnset = startingVolumeRendered.copyOfRange(startingVolumeStart, startingVolumeRendered.size)
    val startingVolumeWindows =
      pitchWindows(
        startingVolumeFromOnset,
        recording.sampleRate,
        windowSelection.windowSize,
        windowSelection.hopSize,
      )
    val startingVolumeComparison =
      compareWindows(
        windowSelection.sourceWindows,
        startingVolumeWindows,
        windowSelection.hopSize,
        recording.sampleRate,
      )
    val harmonicDiagnostics =
      compareHarmonicEnvelopes(
        sourceSamples = sourceFromOnset,
        sourceWindows = windowSelection.sourceWindows,
        variants =
          listOf(
            HarmonicVariant("dynamic", renderedFromOnset, windowSelection.renderedWindows),
            HarmonicVariant("starting-only", startingVolumeFromOnset, startingVolumeWindows),
            HarmonicVariant("flat", flatRenderedFromOnset, flatWindows),
          ),
        transcription = notationNotes,
        bpm = bpm,
        sampleRate = recording.sampleRate,
        frameSize = windowSelection.windowSize,
      )
    val gapStartSample = sourceStart + comparison.longestPitchGapStartSample
    val frameDiagnostics =
      formatPitchFramesAroundGap(
        diagnosticFrames,
        sourceStart,
        gapStartSample,
        comparison.longestPitchGapMs,
        recording.sampleRate,
        length,
      )
    val gapStartMs = comparison.longestPitchGapStartSample * 1000.0 / recording.sampleRate
    val gapEndMs = gapStartMs + comparison.longestPitchGapMs
    val gapEvents = transcriptionEventsOverlapping(notationNotes, gapStartMs, gapEndMs, bpm)
    val baselineGapWindows =
      pitchWindows(sourceFromOnset, recording.sampleRate, BASELINE_FRAME_SIZE, BASELINE_HOP_SIZE)
    val baselineGapIndex =
      (comparison.longestPitchGapStartSample.toFloat() / BASELINE_HOP_SIZE).roundToInt()
    val baselineGapPitch = baselineGapWindows.getOrNull(baselineGapIndex)?.pitch
    val closestGapTarget =
      ShakuhachiPitchDatabase
        .findClosestPitchWithRegister(comparison.longestPitchGapSourcePitch, length)
        ?.pitch
    val closestGapTargetDescription =
      closestGapTarget?.let { pitch ->
        "${pitch.note}/${pitch.register} @ ${"%.1f".format(pitch.frequency)} Hz " +
          "(${"%.0f".format(centsDifference(comparison.longestPitchGapSourcePitch, pitch.frequency))}c)"
      } ?: "none"
    val gapWindowEndSample =
      comparison.longestPitchGapStartSample +
        comparison.longestPitchGapMs * recording.sampleRate / 1000
    val sourceGapRms =
      median(
        windowSelection.sourceWindows
          .filter { window ->
            window.startSample >= comparison.longestPitchGapStartSample &&
              window.startSample < gapWindowEndSample
          }.map { window -> window.rms },
      )
    val medianSourcePitchRms =
      median(windowSelection.sourceWindows.filter { window -> window.pitch != null }.map { window -> window.rms })
    val gapLevelVsMedianPitchDb = 20f * log10(sourceGapRms / medianSourcePitchRms)
    val pitchErrorDiagnostics =
      summarizePitchErrors(
        windowSelection.sourceWindows,
        windowSelection.renderedWindows,
        notationNotes,
        bpm,
        recording.sampleRate,
        windowSelection.windowSize,
        length,
      )
    val noteCount =
      notationNotes.count { note ->
        note.note != ShakuhachiNote.REST && note.note != ShakuhachiNote.PHRASE_END
      }
    val notationVolumeNoteCount =
      notationNotes.count { note ->
        note.volume < 0.95f || note.volumeFadeCount > 0 || note.volumeCrescendoCount > 0
      }
    val volumeFadeMarkers = notationText.count { marker -> marker == 'v' }
    val volumeCrescendoMarkers = notationText.count { marker -> marker == '^' }
    println(
      "$trackName window comparison: bpm=$bpm, " +
        "recordingDuration=${"%.1f".format(recording.samples.size.toDouble() / recording.sampleRate)}s, " +
        "renderedDuration=${"%.1f".format(rendered.size.toDouble() / recording.sampleRate)}s, " +
        "skippedLeadingSilence=${sourceStart * 1000 / recording.sampleRate}ms/" +
        "${renderedStart * 1000 / recording.sampleRate}ms, " +
        "trailingLowVolume=${sourceTrailingSilenceMs}ms/${renderedTrailingSilenceMs}ms, notes=$noteCount, " +
        "notationChars=${notationText.length}, " +
        "volumeNotationNotes=$notationVolumeNoteCount (v=$volumeFadeMarkers,^=$volumeCrescendoMarkers), " +
        "window=${windowSelection.windowSize} samples (${windowSelection.windowSize * 1000 / recording.sampleRate}ms), " +
        "hop=${windowSelection.hopSize * 1000 / recording.sampleRate}ms, " +
        "testedWindows=${windowSelection.testedCandidates.joinToString()}, " +
        "baselinePitchReliability=${"%.1f".format(windowSelection.reliabilityPercent)}%, " +
        "sourcePitchWindows=${comparison.sourcePitchWindows}, " +
        "generatedPitchWindows=${comparison.generatedPitchWindows}, " +
        "pitchCoverage=${"%.1f".format(comparison.pitchCoveragePercent)}% " +
        "(${comparison.pairedPitchWindows}/${comparison.sourcePitchWindows}), " +
        "pitchMatch=${"%.1f".format(comparison.pitchMatchPercent)}% " +
        "(${comparison.matchedPitchWindows}/${comparison.pairedPitchWindows}), " +
        "volumeCoverageAware=${"%.1f".format(comparison.volumeMatchPercent)}% " +
        "(${comparison.matchedVolumeWindows}/${comparison.comparedVolumeWindows}), " +
        "volumeBothVoiced=${"%.1f".format(comparison.bothVoicedVolumeMatchPercent)}% " +
        "(${comparison.matchedBothVoicedVolumeWindows}/${comparison.bothVoicedVolumeWindows}), " +
        "volumePitchMatched=${"%.1f".format(comparison.pitchMatchedVolumeMatchPercent)}% " +
        "(${comparison.matchedPitchMatchedVolumeWindows}/${comparison.pitchMatchedVolumeWindows}), " +
        "broadbandVariants=dynamic:${"%.1f".format(comparison.volumeMatchPercent)}%, " +
        "starting:${"%.1f".format(startingVolumeComparison.volumeMatchPercent)}%, " +
        "flat:${"%.1f".format(flatComparison.volumeMatchPercent)}%), " +
        "longestPitchGap=${comparison.longestPitchGapMs}ms at ${gapStartMs.roundToInt()}ms after onset, " +
        "sourcePitch=${"%.1f".format(comparison.longestPitchGapSourcePitch)}Hz, events=$gapEvents, " +
        "baselineGapPitch=${baselineGapPitch?.let { pitch -> "%.1f".format(pitch) } ?: "none"}, " +
        "closestGapTarget=$closestGapTargetDescription, " +
        "gapLevel=${"%.1f".format(gapLevelVsMedianPitchDb)}dB vs median pitched window, " +
        "frameDiagnostics=$frameDiagnostics, " +
        "pitchErrorGroups=$pitchErrorDiagnostics, " +
        "harmonicEnvelope=${harmonicDiagnostics.joinToString()}, " +
        "worstPitchError=${"%.0f".format(comparison.worstPitchErrorCents)}c, " +
        "worstVolumeError=${"%.1f".format(comparison.worstVolumeErrorDb)}dB",
    )
    assertTrue(transcription.isNotEmpty(), "$trackName transcription is empty.")
    assertTrue(rendered.isNotEmpty(), "The transcription generated no audio.")
  }

  private fun printSixteenthGridFeatureDiagnostic(
    trackName: String,
    reference: ShakuhachiSong,
    knownVibratoNoteNumbers: Set<Int>,
    actualEvents: List<ShakuhachiNoteWithRegister>,
    sourcePitchWindows: List<PitchWindow>,
    sourcePyinFrames: List<PyinPitchDetector.FrameResult>,
    sourceSampleRate: Int,
    sourceAudioSamples: FloatArray,
    gridBpm: Int,
    actualLength: ShakuhachiLength,
  ) {
    val scorePitchCents =
      ShakuhachiPitchDatabase
        .getPitchesWithRegister(ShakuhachiLength.L_1_8)
        .associate { pitch -> (pitch.note to pitch.register) to 1200.0 * log10(pitch.frequency.toDouble()) / log10(2.0) }
    val actualPitchCents =
      ShakuhachiPitchDatabase
        .getPitchesWithRegister(actualLength)
        .associate { pitch -> (pitch.note to pitch.register) to 1200.0 * log10(pitch.frequency.toDouble()) / log10(2.0) }
    val scoreEvents =
      reference.notes.mapIndexedNotNull { index, note ->
        val duration = reference.noteDurationInSixteenths(index)
        if (note.note == ShakuhachiNote.PHRASE_END || duration <= 0.0) {
          null
        } else {
          val start = reference.noteStartInSixteenths(index)
          GridTimedNote(start, start + duration, note, scorePitchCents[note.note to note.register])
        }
      }
    val generatedEvents =
      buildList {
        var start = 0.0
        actualEvents.forEach { note ->
          val durationInSixteenths =
            note.measuredDurationMs?.toDouble()?.let { durationMs ->
              measuredDurationInGridUnits(durationMs, gridBpm)
            } ?: note.noteDuration.toDouble()
          val end = start + durationInSixteenths
          if (note.note != ShakuhachiNote.PHRASE_END && durationInSixteenths > 0.0) {
            add(GridTimedNote(start, end, note, actualPitchCents[note.note to note.register]))
          }
          start = end
        }
      }
    val scoreEnd = scoreEvents.maxOfOrNull { event -> event.end } ?: 0.0
    val cellCount = ceil(scoreEnd).toInt()
    val scoreCells = (0 until cellCount).map { cell -> timedGridNoteAt(scoreEvents, cell + 0.5) }
    val featureCells =
      linkedMapOf(
        "pitch-cells" to mutableSetOf<Int>(),
        "note-starts" to mutableSetOf<Int>(),
        "long-note-ends" to mutableSetOf<Int>(),
        "register-changes" to mutableSetOf<Int>(),
        "meri-cells" to mutableSetOf<Int>(),
        "repeated-pitch-starts" to mutableSetOf<Int>(),
        "short-notes" to mutableSetOf<Int>(),
        "large-leaps" to mutableSetOf<Int>(),
        "source-vibrato-like" to mutableSetOf<Int>(),
        "human-vibrato-notes" to mutableSetOf<Int>(),
      )
    var previousPitchEvent: GridTimedNote? = null
    scoreEvents.forEach { event ->
      if (event.note.note == ShakuhachiNote.REST) return@forEach
      val startCell = floor(event.start).toInt().coerceIn(0, cellCount - 1)
      val endCell = (ceil(event.end).toInt() - 1).coerceIn(0, cellCount - 1)
      val coveredCells = (floor(event.start).toInt().coerceAtLeast(0) until ceil(event.end).toInt().coerceAtMost(cellCount))
      featureCells.getValue("pitch-cells").addAll(coveredCells)
      featureCells.getValue("note-starts").add(startCell)
      if (event.end - event.start <= 1.0) featureCells.getValue("short-notes").addAll(coveredCells)
      if (event.end - event.start >= 4.0) featureCells.getValue("long-note-ends").add(endCell)
      if (event.note.note.isMeri()) featureCells.getValue("meri-cells").addAll(coveredCells)
      if (event.note.vibrato > 0f || event.note.yuri || event.note.expressionCurve.any { point -> point.vibrato != null }) {
        featureCells.getValue("vibrato-annotated").addAll(coveredCells)
      }
      val previous = previousPitchEvent
      if (previous != null && abs(previous.end - event.start) <= 0.001) {
        if (previous.note.register != event.note.register) featureCells.getValue("register-changes").add(startCell)
        if (previous.note.note == event.note.note && previous.note.register == event.note.register) {
          featureCells.getValue("repeated-pitch-starts").add(startCell)
        }
        val previousCents = previous.cents
        val currentCents = event.cents
        if (previousCents != null && currentCents != null && abs(currentCents - previousCents) >= 700.0) {
          featureCells.getValue("large-leaps").add(startCell)
        }
      }
      previousPitchEvent = event
    }

    fun evaluate(offset: Double): GridOffsetEvaluation {
      val deltas = mutableListOf<Double>()
      scoreCells.indices.forEach { cell ->
        val expected = scoreCells[cell]
        val actual = timedGridNoteAt(generatedEvents, offset + cell + 0.5)
        if (expected?.cents != null && actual?.cents != null) deltas.add(actual.cents - expected.cents)
      }
      deltas.sort()
      val pitchShiftCents = if (deltas.isEmpty()) 0.0 else deltas[deltas.size / 2]
      var stateMatches = 0
      var pitchMatches = 0
      var pairedPitchCells = 0
      scoreCells.indices.forEach { cell ->
        val expectedSounding = scoreCells[cell]?.note?.note?.let { note -> note != ShakuhachiNote.REST } == true
        val actual = timedGridNoteAt(generatedEvents, offset + cell + 0.5)
        val actualSounding = actual?.note?.note?.let { note -> note != ShakuhachiNote.REST } == true
        if (expectedSounding == actualSounding) stateMatches++
        val expected = scoreCells[cell]
        val expectedCents = expected?.cents
        val actualCents = actual?.cents
        if (expectedSounding && actualSounding && expectedCents != null && actualCents != null) {
          pairedPitchCells++
          if (abs(actualCents - expectedCents - pitchShiftCents) <= MAX_RELATIVE_CENTS_ERROR) pitchMatches++
        }
      }
      val denominator = (cellCount + pairedPitchCells).coerceAtLeast(1)
      return GridOffsetEvaluation(offset, pitchShiftCents, (stateMatches + pitchMatches).toDouble() / denominator)
    }

    val generatedEnd = generatedEvents.maxOfOrNull { event -> event.end } ?: 0.0
    var best = evaluate(0.0)
    var offset = 0.25
    while (offset + scoreEnd <= generatedEnd) {
      val candidate = evaluate(offset)
      if (candidate.score > best.score) best = candidate
      offset += 0.25
    }
    val pyinHopSamples =
      sourcePyinFrames.getOrNull(1)?.startSample?.minus(sourcePyinFrames.first().startSample) ?: 512

    fun evaluateAudioOffset(candidateOffset: Double): GridOffsetEvaluation {
      val pitchDeltas = mutableListOf<Double>()
      scoreCells.indices.forEach { cell ->
        val expectedCents = scoreCells[cell]?.cents ?: return@forEach
        val centerSample =
          (candidateOffset + cell + 0.5) * 15_000.0 / gridBpm * sourceSampleRate / 1_000.0
        val frameIndex =
          ((centerSample - sourcePyinFrames.first().startSample - 2_048) / pyinHopSamples)
            .roundToInt()
            .coerceIn(0, sourcePyinFrames.lastIndex)
        sourcePyinFrames[frameIndex].selected.pitchHz?.let { pitchHz ->
          pitchDeltas.add(1_200.0 * log10(pitchHz.toDouble()) / log10(2.0) - expectedCents)
        }
      }
      pitchDeltas.sort()
      val pitchShiftCents = pitchDeltas.getOrNull(pitchDeltas.size / 2) ?: 0.0
      var targetMassTotal = 0.0
      scoreCells.indices.forEach { cell ->
        val expected = scoreCells[cell]
        val centerSample =
          (candidateOffset + cell + 0.5) * 15_000.0 / gridBpm * sourceSampleRate / 1_000.0
        val frameIndex =
          ((centerSample - sourcePyinFrames.first().startSample - 2_048) / pyinHopSamples)
            .roundToInt()
            .coerceIn(0, sourcePyinFrames.lastIndex)
        val frame = sourcePyinFrames[frameIndex]
        val expectedPitch = expected?.cents?.plus(pitchShiftCents)
        targetMassTotal +=
          frame.candidates.sumOf { candidate ->
            val pitchHz = candidate.pitchHz
            if (expectedPitch == null) {
              if (pitchHz == null) candidate.probability.toDouble() else 0.0
            } else if (pitchHz != null) {
              val candidateCents = 1_200.0 * log10(pitchHz.toDouble()) / log10(2.0)
              if (abs(candidateCents - expectedPitch) <= MAX_RELATIVE_CENTS_ERROR) candidate.probability.toDouble() else 0.0
            } else {
              0.0
            }
          }
      }
      val score = targetMassTotal / cellCount.coerceAtLeast(1)
      return GridOffsetEvaluation(candidateOffset, pitchShiftCents, score)
    }
    val sourceDurationSixteenths = sourceAudioSamples.size * 1_000.0 / sourceSampleRate / (15_000.0 / gridBpm)
    var bestAudioAlignment = evaluateAudioOffset(0.0)
    var audioOffset = pyinHopSamples * gridBpm / (15.0 * sourceSampleRate)
    val audioOffsetStep = audioOffset
    while (audioOffset + scoreEnd <= sourceDurationSixteenths) {
      val candidate = evaluateAudioOffset(audioOffset)
      if (candidate.score > bestAudioAlignment.score) bestAudioAlignment = candidate
      audioOffset += audioOffsetStep
    }
    println(
      "$trackName raw-audio pYIN alignment: offset=${"%.2f".format(bestAudioAlignment.offset)} sixteenths, " +
        "pitchShift=${"%.0f".format(bestAudioAlignment.pitchShiftCents)}c, score=${"%.3f".format(bestAudioAlignment.score)}",
    )
    val generatedPitchEvents =
      generatedEvents.filter { event -> event.note.note != ShakuhachiNote.REST && event.cents != null }
    val alignedPitchPairs = mutableListOf<Pair<GridTimedNote, GridTimedNote>>()
    var nextActualPitchIndex = 0
    scoreEvents
      .filter { event -> event.note.note != ShakuhachiNote.REST && event.cents != null }
      .forEach { scoreEvent ->
        val expectedPitchCents = scoreEvent.cents ?: return@forEach
        val expectedStart = bestAudioAlignment.offset + scoreEvent.start
        while (
          nextActualPitchIndex < generatedPitchEvents.size &&
          generatedPitchEvents[nextActualPitchIndex].start < expectedStart - 4.0
        ) {
          nextActualPitchIndex++
        }
        var bestIndex = -1
        var bestStartError = Double.POSITIVE_INFINITY
        for (actualIndex in nextActualPitchIndex until generatedPitchEvents.size) {
          val actualEvent = generatedPitchEvents[actualIndex]
          if (actualEvent.start > expectedStart + 4.0) break
          val actualPitchCents = actualEvent.cents ?: continue
          val pitchError =
            abs((actualPitchCents - expectedPitchCents) - bestAudioAlignment.pitchShiftCents)
          val startError = abs(actualEvent.start - expectedStart)
          if (pitchError <= MAX_RELATIVE_CENTS_ERROR && startError < bestStartError) {
            bestIndex = actualIndex
            bestStartError = startError
          }
        }
        if (bestIndex >= 0) {
          alignedPitchPairs.add(scoreEvent to generatedPitchEvents[bestIndex])
          nextActualPitchIndex = bestIndex + 1
        }
      }
    val alignedEventStartErrors =
      alignedPitchPairs.map { pair ->
        pair.second.start - (bestAudioAlignment.offset + pair.first.start)
      }
    val alignedEventEndErrors =
      alignedPitchPairs
        .filter { pair -> pair.first.end - pair.first.start >= 4.0 }
        .map { pair ->
          pair.second.end - (bestAudioAlignment.offset + pair.first.end)
        }
    val targetPitchEventCount =
      scoreEvents.count { event -> event.note.note != ShakuhachiNote.REST && event.cents != null }
    val meanAbsoluteStartError =
      if (alignedEventStartErrors.isEmpty()) {
        Double.NaN
      } else {
        alignedEventStartErrors.map { error -> abs(error) }.average()
      }
    val meanAbsoluteEndError =
      if (alignedEventEndErrors.isEmpty()) {
        Double.NaN
      } else {
        alignedEventEndErrors.map { error -> abs(error) }.average()
      }
    println(
      "$trackName raw-audio event alignment: pairs=${alignedPitchPairs.size}/$targetPitchEventCount, " +
        "start=${"%.2f".format(meanAbsoluteStartError)} sixteenths, " +
        "long-end=${"%.2f".format(meanAbsoluteEndError)} sixteenths " +
        "(${alignedEventEndErrors.size} matched long notes)",
    )

    fun targetMass(
      frameIndex: Int,
      event: GridTimedNote,
      pitchShiftCents: Double,
    ): Double {
      val expectedCents = event.cents?.plus(pitchShiftCents)
      return (
        sourcePyinFrames[frameIndex]
          .candidates
          .sumOf { candidate ->
            val pitchHz = candidate.pitchHz
            if (expectedCents == null) {
              if (pitchHz == null) candidate.probability.toDouble() else 0.0
            } else if (pitchHz != null) {
              val candidateCents = 1_200.0 * log10(pitchHz.toDouble()) / log10(2.0)
              if (abs(candidateCents - expectedCents) <= MAX_RELATIVE_CENTS_ERROR) {
                candidate.probability.toDouble()
              } else {
                0.0
              }
            } else {
              0.0
            }
          }
      ).coerceAtLeast(0.00001)
    }

    val rawBoundaryByScoreEvent = mutableMapOf<Int, Double>()
    val searchRadiusFrames = (4.0 / audioOffsetStep).roundToInt()
    val evidenceFrameCount = 3
    var lastBoundaryFrame = evidenceFrameCount
    for (eventIndex in 1 until scoreEvents.size) {
      val previousEvent = scoreEvents[eventIndex - 1]
      val currentEvent = scoreEvents[eventIndex]
      val previousPitch = previousEvent.cents
      val currentPitch = currentEvent.cents
      if (previousPitch == null && currentPitch == null) continue
      if (previousPitch != null && currentPitch != null && abs(previousPitch - currentPitch) < 50.0) continue
      val expectedBoundary = bestAudioAlignment.offset + currentEvent.start
      val expectedSample =
        expectedBoundary * 15_000.0 / gridBpm * sourceSampleRate / 1_000.0
      val nominalFrame =
        ((expectedSample - sourcePyinFrames.first().startSample - 2_048) / pyinHopSamples)
          .roundToInt()
      val firstCandidate = maxOf(lastBoundaryFrame + 1, nominalFrame - searchRadiusFrames, evidenceFrameCount)
      val lastCandidate =
        minOf(nominalFrame + searchRadiusFrames, sourcePyinFrames.lastIndex - evidenceFrameCount)
      var bestFrame = -1
      var bestMargin = 0.0
      for (boundaryFrame in firstCandidate..lastCandidate) {
        var forwardScore = 0.0
        var reverseScore = 0.0
        for (evidenceIndex in 1..evidenceFrameCount) {
          val beforeFrame = boundaryFrame - evidenceIndex
          val afterFrame = boundaryFrame + evidenceIndex - 1
          forwardScore +=
            ln(targetMass(beforeFrame, previousEvent, bestAudioAlignment.pitchShiftCents)) +
            ln(targetMass(afterFrame, currentEvent, bestAudioAlignment.pitchShiftCents))
          reverseScore +=
            ln(targetMass(beforeFrame, currentEvent, bestAudioAlignment.pitchShiftCents)) +
            ln(targetMass(afterFrame, previousEvent, bestAudioAlignment.pitchShiftCents))
        }
        val margin = forwardScore - reverseScore
        if (margin > bestMargin) {
          bestFrame = boundaryFrame
          bestMargin = margin
        }
      }
      if (bestFrame >= 0) {
        val frame = sourcePyinFrames[bestFrame]
        val boundaryMs = (frame.startSample + 2_048) * 1_000.0 / sourceSampleRate
        rawBoundaryByScoreEvent[eventIndex] = boundaryMs / (15_000.0 / gridBpm)
        lastBoundaryFrame = bestFrame
      }
    }
    val refinedBoundaryShifts =
      rawBoundaryByScoreEvent.map { entry ->
        abs(entry.value - (bestAudioAlignment.offset + scoreEvents[entry.key].start))
      }
    val pitchChangeBoundaryCount =
      (1 until scoreEvents.size).count { eventIndex ->
        val previousPitch = scoreEvents[eventIndex - 1].cents
        val currentPitch = scoreEvents[eventIndex].cents
        (previousPitch == null) != (currentPitch == null) ||
          (previousPitch != null && currentPitch != null && abs(previousPitch - currentPitch) >= 50.0)
      }
    val refinedBoundaryPairs = mutableListOf<Pair<Int, GridTimedNote>>()
    var nextRefinedActualIndex = 0
    rawBoundaryByScoreEvent.toSortedMap().forEach { entry ->
      val eventIndex = entry.key
      val boundary = entry.value
      val scoreEvent = scoreEvents[eventIndex]
      val expectedPitch = scoreEvent.cents ?: return@forEach
      for (actualIndex in nextRefinedActualIndex until generatedPitchEvents.size) {
        val actualEvent = generatedPitchEvents[actualIndex]
        if (actualEvent.start < boundary - 4.0) continue
        if (actualEvent.start > boundary + 4.0) break
        val actualPitch = actualEvent.cents ?: continue
        if (abs(actualPitch - expectedPitch - bestAudioAlignment.pitchShiftCents) <= MAX_RELATIVE_CENTS_ERROR) {
          refinedBoundaryPairs.add(eventIndex to actualEvent)
          nextRefinedActualIndex = actualIndex + 1
          break
        }
      }
    }
    val refinedStartErrors =
      refinedBoundaryPairs.mapNotNull { pair ->
        rawBoundaryByScoreEvent[pair.first]?.let { boundary -> pair.second.start - boundary }
      }
    val refinedLongEndErrors =
      refinedBoundaryPairs.mapNotNull { pair ->
        val eventIndex = pair.first
        val actualEvent = pair.second
        val scoreEvent = scoreEvents[eventIndex]
        if (scoreEvent.end - scoreEvent.start < 4.0) return@mapNotNull null
        rawBoundaryByScoreEvent[eventIndex + 1]?.let { boundary -> actualEvent.end - boundary }
      }

    fun meanAbsoluteError(errors: List<Double>): Double = if (errors.isEmpty()) Double.NaN else errors.map { error -> abs(error) }.average()
    val sortedBoundaryShifts = refinedBoundaryShifts.sorted()
    val medianAbsoluteGridShift =
      sortedBoundaryShifts.getOrNull(sortedBoundaryShifts.size / 2) ?: Double.NaN
    println(
      "$trackName local pYIN transitions: oriented=${rawBoundaryByScoreEvent.size}/$pitchChangeBoundaryCount, " +
        "median absolute grid shift=${"%.2f".format(medianAbsoluteGridShift)}, " +
        "matched=${refinedBoundaryPairs.size}, " +
        "start=${"%.2f".format(meanAbsoluteError(refinedStartErrors))}, " +
        "long-end=${"%.2f".format(meanAbsoluteError(refinedLongEndErrors))} " +
        "(${refinedLongEndErrors.size} matched long notes)",
    )

    val outcomes =
      scoreCells.indices.map { cell ->
        val expected = scoreCells[cell]
        val actual = timedGridNoteAt(generatedEvents, best.offset + cell + 0.5)
        val expectedSounding = expected?.note?.note?.let { note -> note != ShakuhachiNote.REST } == true
        val actualSounding = actual?.note?.note?.let { note -> note != ShakuhachiNote.REST } == true
        val stateMismatch = expectedSounding != actualSounding
        val pairedPitch = expectedSounding && actualSounding && expected.cents != null && actual.cents != null
        val pitchMismatch =
          pairedPitch && abs(actual.cents - expected.cents - best.pitchShiftCents) > MAX_RELATIVE_CENTS_ERROR
        GridCellOutcome(stateMismatch, pairedPitch, pitchMismatch)
      }
    val targetPitchEvents = scoreEvents.filter { event -> event.note.note != ShakuhachiNote.REST }
    val contourDiagnostics =
      targetPitchEvents.mapIndexed { index, event ->
        val contour =
          pitchContourVariation(
            sourcePitchWindows,
            startMs = (best.offset + event.start) * 15_000.0 / gridBpm,
            endMs = (best.offset + event.end) * 15_000.0 / gridBpm,
            sampleRate = sourceSampleRate,
            expectedPitchCents = event.cents?.plus(best.pitchShiftCents),
          )
        GridPitchContour(index + 1, event, contour)
      }
    val highVariationEvents =
      contourDiagnostics
        .filter { diagnostic -> diagnostic.contour.detrendedRangeCents >= 300.0 }
        .sortedByDescending { diagnostic -> diagnostic.contour.detrendedRangeCents }
    println(
      "$trackName high-variation YIN notes (>=300c detrended): " +
        "${highVariationEvents.size}/${targetPitchEvents.size}",
    )
    highVariationEvents.forEach { diagnostic ->
      val contour = diagnostic.contour
      println(
        "$trackName high-variation note ${diagnostic.noteNumber}: " +
          "${diagnostic.event.note.note}/${diagnostic.event.note.register}, " +
          "length=${"%.1f".format(diagnostic.event.end - diagnostic.event.start)} sixteenths, " +
          "range=${"%.1f".format(contour.detrendedRangeCents)}c, " +
          "near-target=${contour.nearTargetFrames}/${contour.voicedFrames}, " +
          "octave-shift=${contour.octaveShiftFrames}",
      )
    }
    val vibratoLikeEvents =
      contourDiagnostics.filter { diagnostic ->
        diagnostic.event.end - diagnostic.event.start >= 2.0 && diagnostic.contour.isVibratoLike
      }
    vibratoLikeEvents.forEach { diagnostic ->
      val cells =
        floor(diagnostic.event.start).toInt().coerceAtLeast(0) until
          ceil(diagnostic.event.end).toInt().coerceAtMost(cellCount)
      featureCells.getValue("source-vibrato-like").addAll(cells)
    }
    val humanVibratoCells = featureCells.getValue("human-vibrato-notes")
    knownVibratoNoteNumbers.forEach { noteNumber ->
      val diagnostic = contourDiagnostics.getOrNull(noteNumber - 1) ?: return@forEach
      val event = diagnostic.event
      val contour = diagnostic.contour
      val noteStartMs = (best.offset + event.start) * 15_000.0 / gridBpm
      val noteEndMs = (best.offset + event.end) * 15_000.0 / gridBpm
      val expectedPitchCents = event.cents?.plus(best.pitchShiftCents)
      val notePyinFrames =
        sourcePyinFrames.filter { frame ->
          val frameCenterMs = (frame.startSample + 2_048) * 1000.0 / sourceSampleRate
          frameCenterMs >= noteStartMs && frameCenterMs < noteEndMs
        }
      val pyinCandidateMatches =
        notePyinFrames.count { frame ->
          frame.candidates.any { candidate ->
            val pitchHz = candidate.pitchHz
            expectedPitchCents != null &&
              pitchHz != null &&
              abs(1200.0 * log10(pitchHz.toDouble()) / log10(2.0) - expectedPitchCents) <= 100.0
          }
        }
      val pyinSelectedMatches =
        notePyinFrames.count { frame ->
          val pitchHz = frame.selected.pitchHz
          expectedPitchCents != null &&
            pitchHz != null &&
            abs(1200.0 * log10(pitchHz.toDouble()) / log10(2.0) - expectedPitchCents) <= 100.0
        }
      var expectedSalienceWins = 0
      var salienceRatioTotal = 0.0
      var salienceFrameCount = 0
      notePyinFrames.forEach { frame ->
        val expected = expectedPitchCents?.let { cents -> 2.0.pow(cents / 1_200.0).toFloat() } ?: return@forEach
        val selected = frame.selected.pitchHz ?: return@forEach
        val expectedSalience = harmonicSalience(sourceAudioSamples, frame.startSample, sourceSampleRate, expected)
        val selectedSalience = harmonicSalience(sourceAudioSamples, frame.startSample, sourceSampleRate, selected)
        if (expectedSalience >= selectedSalience) expectedSalienceWins++
        salienceRatioTotal += expectedSalience / selectedSalience.coerceAtLeast(1e-12)
        salienceFrameCount++
      }
      val selectedPitchOffsetBins =
        notePyinFrames
          .mapNotNull { frame ->
            val pitchHz = frame.selected.pitchHz ?: return@mapNotNull null
            val expected = expectedPitchCents ?: return@mapNotNull null
            ((1200.0 * log10(pitchHz.toDouble()) / log10(2.0) - expected) / 100.0).roundToInt() * 100
          }.groupingBy { offset -> offset }
          .eachCount()
          .entries
          .sortedByDescending { entry -> entry.value }
          .take(5)
          .joinToString { entry -> "${entry.key}c:${entry.value}" }
      val candidatePitchOffsetBins =
        notePyinFrames
          .flatMap { frame ->
            frame.candidates.mapNotNull { candidate ->
              val pitchHz = candidate.pitchHz ?: return@mapNotNull null
              val expected = expectedPitchCents ?: return@mapNotNull null
              ((1200.0 * log10(pitchHz.toDouble()) / log10(2.0) - expected) / 100.0).roundToInt() * 100
            }
          }.groupingBy { offset -> offset }
          .eachCount()
          .entries
          .sortedByDescending { entry -> entry.value }
          .take(5)
          .joinToString { entry -> "${entry.key}c:${entry.value}" }
      val cells =
        floor(event.start).toInt().coerceAtLeast(0) until ceil(event.end).toInt().coerceAtMost(cellCount)
      humanVibratoCells.addAll(cells)
      val stateErrors = cells.count { cell -> outcomes[cell].stateMismatch }
      val pairedPitches = cells.count { cell -> outcomes[cell].pairedPitch }
      val pitchErrors = cells.count { cell -> outcomes[cell].pitchMismatch }
      println(
        "$trackName human-vibrato note $noteNumber: ${event.note.note}/${event.note.register}, " +
          "length=${"%.1f".format(event.end - event.start)} sixteenths, " +
          "state=$stateErrors/${cells.count()}, pitch=$pitchErrors/$pairedPitches, " +
          "YIN contour=${contour.voicedFrames} frames, range=${"%.1f".format(contour.detrendedRangeCents)}c, " +
          "median-offset=${contour.medianOffsetCents?.let { cents -> "%.1f".format(cents) } ?: "n/a"}c, " +
          "near-target=${contour.nearTargetFrames}/${contour.voicedFrames}, " +
          "octave-shift=${contour.octaveShiftFrames}, reversals=${contour.directionChanges}, " +
          "heuristic=${contour.isVibratoLike}, " +
          "pYIN target candidates=$pyinCandidateMatches/${notePyinFrames.size}, " +
          "selected=$pyinSelectedMatches/${notePyinFrames.size}, " +
          "harmonic-salience expected>=selected=$expectedSalienceWins/$salienceFrameCount, " +
          "mean-ratio=${if (salienceFrameCount > 0) "%.2f".format(salienceRatioTotal / salienceFrameCount) else "n/a"}, " +
          "selected-offsets=[$selectedPitchOffsetBins], candidate-offsets=[$candidatePitchOffsetBins]",
      )
    }
    val nonVibratoLongCells =
      targetPitchEvents
        .withIndex()
        .filter { indexed -> indexed.index + 1 !in knownVibratoNoteNumbers && indexed.value.end - indexed.value.start >= 2.0 }
        .flatMap { indexed ->
          floor(indexed.value.start).toInt().coerceAtLeast(0) until
            ceil(indexed.value.end).toInt().coerceAtMost(cellCount)
        }.toSet()
    if (knownVibratoNoteNumbers.isNotEmpty()) {
      val humanErrors = humanVibratoCells.count { cell -> outcomes[cell].stateMismatch || outcomes[cell].pitchMismatch }
      val otherErrors = nonVibratoLongCells.count { cell -> outcomes[cell].stateMismatch || outcomes[cell].pitchMismatch }
      println(
        "$trackName human-vibrato comparison: annotated=$humanErrors/${humanVibratoCells.size}, " +
          "other-long-notes=$otherErrors/${nonVibratoLongCells.size}",
      )
    }
    val stateErrorCount = outcomes.count { outcome -> outcome.stateMismatch }
    val pairedPitchCount = outcomes.count { outcome -> outcome.pairedPitch }
    val pitchErrorCount = outcomes.count { outcome -> outcome.pitchMismatch }
    println(
      "$trackName 16th-grid: offset=${"%.2f".format(best.offset)} sixteenths, " +
        "scoreCells=$cellCount, selectedLength=${"%.1f".format(scoreEnd)} sixteenths, " +
        "stateErrors=$stateErrorCount/$cellCount (${"%.1f".format(stateErrorCount * 100.0 / cellCount)}%), " +
        "pitchErrors=$pitchErrorCount/$pairedPitchCount " +
        "(${"%.1f".format(pitchErrorCount * 100.0 / pairedPitchCount.coerceAtLeast(1))}%), " +
        "globalPitchShift=${"%.0f".format(best.pitchShiftCents)}c, " +
        "YIN-vibrato-like=${vibratoLikeEvents.size}/${targetPitchEvents.count { event -> event.end - event.start >= 2.0 }}",
    )
    featureCells.forEach { (feature, cells) ->
      val stateErrors = cells.count { cell -> outcomes[cell].stateMismatch }
      val pairedPitches = cells.count { cell -> outcomes[cell].pairedPitch }
      val pitchErrors = cells.count { cell -> outcomes[cell].pitchMismatch }
      val combinedErrors = cells.count { cell -> outcomes[cell].stateMismatch || outcomes[cell].pitchMismatch }
      println(
        "$trackName 16th-grid feature $feature: state=$stateErrors/${cells.size}, " +
          "pitch=$pitchErrors/$pairedPitches, combined=$combinedErrors/${cells.size} " +
          "(${"%.1f".format(combinedErrors * 100.0 / cells.size.coerceAtLeast(1))}%)",
      )
    }

    val actualStarts =
      generatedEvents
        .filter { event -> event.note.note != ShakuhachiNote.REST }
        .map { event -> event.start - best.offset }
    val actualEnds =
      generatedEvents
        .filter { event -> event.note.note != ShakuhachiNote.REST }
        .map { event -> event.end - best.offset }
    val startErrors =
      targetPitchEvents.map { event ->
        actualStarts.minOfOrNull { start -> abs(start - event.start) } ?: Double.POSITIVE_INFINITY
      }
    val longEndErrors =
      targetPitchEvents
        .filter { event -> event.end - event.start >= 4.0 }
        .map { event ->
          actualEnds.minOfOrNull { end -> abs(end - event.end) } ?: Double.POSITIVE_INFINITY
        }
    val signedStartErrors =
      targetPitchEvents.map { event ->
        actualStarts.minByOrNull { start -> abs(start - event.start) }?.minus(event.start) ?: 0.0
      }
    val signedLongEndErrors =
      targetPitchEvents
        .filter { event -> event.end - event.start >= 4.0 }
        .map { event ->
          actualEnds.minByOrNull { end -> abs(end - event.end) }?.minus(event.end) ?: 0.0
        }
    val medianStartError = signedStartErrors.sorted()[signedStartErrors.size / 2]
    val medianLongEndError = signedLongEndErrors.sorted()[signedLongEndErrors.size / 2]
    println(
      "$trackName 16th-grid boundaries: note-start mean=${"%.2f".format(startErrors.average())}, " +
        "within-half-sixteenth=${startErrors.count { error -> error <= 0.5 }}/${startErrors.size}; " +
        "long-note-end mean=${"%.2f".format(longEndErrors.average())}, " +
        "within-half-sixteenth=${longEndErrors.count { error -> error <= 0.5 }}/${longEndErrors.size}; " +
        "signed start mean/median=${"%.2f".format(signedStartErrors.average())}/${"%.2f".format(medianStartError)}, " +
        "long-end=${"%.2f".format(signedLongEndErrors.average())}/${"%.2f".format(medianLongEndError)}",
    )

    val rawAudioStarts =
      generatedEvents
        .filter { event -> event.note.note != ShakuhachiNote.REST }
        .map { event -> event.start }
    val rawAudioEnds =
      generatedEvents
        .filter { event -> event.note.note != ShakuhachiNote.REST }
        .map { event -> event.end }
    val rawAudioStartErrors =
      targetPitchEvents.map { event ->
        rawAudioStarts.minOfOrNull { start -> abs(start - bestAudioAlignment.offset - event.start) }
          ?: Double.POSITIVE_INFINITY
      }
    val rawAudioLongEndErrors =
      targetPitchEvents
        .filter { event -> event.end - event.start >= 4.0 }
        .map { event ->
          rawAudioEnds.minOfOrNull { end -> abs(end - bestAudioAlignment.offset - event.end) }
            ?: Double.POSITIVE_INFINITY
        }
    println(
      "$trackName raw-audio-aligned boundaries: starts=${"%.2f".format(rawAudioStartErrors.average())} " +
        "sixteenths (${rawAudioStartErrors.count { error -> error <= 0.5 }}/${rawAudioStartErrors.size} within 0.5), " +
        "long-ends=${"%.2f".format(rawAudioLongEndErrors.average())} sixteenths " +
        "(${rawAudioLongEndErrors.count { error -> error <= 0.5 }}/${rawAudioLongEndErrors.size} within 0.5)",
    )
  }

  private fun pitchContourVariation(
    windows: List<PitchWindow>,
    startMs: Double,
    endMs: Double,
    sampleRate: Int,
    expectedPitchCents: Double?,
  ): PitchContourVariation {
    val pitchCents =
      windows.mapNotNull { window ->
        val centerMs = (window.startSample + BASELINE_FRAME_SIZE / 2) * 1000.0 / sampleRate
        val pitch = window.pitch
        if (centerMs < startMs || centerMs >= endMs || pitch == null || pitch <= 0f) {
          null
        } else {
          1200.0 * log10(pitch.toDouble()) / log10(2.0)
        }
      }
    val nearTargetFrames =
      expectedPitchCents?.let { expected -> pitchCents.count { cents -> abs(cents - expected) <= 100.0 } } ?: 0
    val octaveShiftFrames =
      expectedPitchCents?.let { expected ->
        pitchCents.count { cents -> abs(abs(cents - expected) - 1_200.0) <= 100.0 }
      } ?: 0
    val medianPitchCents = pitchCents.sorted().getOrNull(pitchCents.size / 2)
    val medianOffsetCents = medianPitchCents?.let { median -> expectedPitchCents?.let { expected -> median - expected } }
    if (pitchCents.size < 6) {
      return PitchContourVariation(
        pitchCents.size,
        0.0,
        0,
        medianOffsetCents,
        nearTargetFrames,
        octaveShiftFrames,
      )
    }
    val first = pitchCents.first()
    val slope = (pitchCents.last() - first) / (pitchCents.size - 1)
    val detrended =
      pitchCents.mapIndexed { index, cents -> cents - (first + slope * index) }
    val excursion = (detrended.maxOrNull() ?: 0.0) - (detrended.minOrNull() ?: 0.0)
    var previousDirection = 0
    var directionChanges = 0
    detrended.zipWithNext().forEach { points ->
      val change = points.second - points.first
      if (abs(change) >= 8.0) {
        val direction = if (change > 0.0) 1 else -1
        if (previousDirection != 0 && direction != previousDirection) directionChanges++
        previousDirection = direction
      }
    }
    return PitchContourVariation(
      pitchCents.size,
      excursion,
      directionChanges,
      medianOffsetCents,
      nearTargetFrames,
      octaveShiftFrames,
    )
  }

  private fun timedGridNoteAt(
    events: List<GridTimedNote>,
    position: Double,
  ): GridTimedNote? = events.firstOrNull { event -> position >= event.start && position < event.end }

  private fun bestDurationWindow(
    expectedDurationMs: List<Double>,
    expectedRestCount: Int,
    actualEvents: List<ShakuhachiNoteWithRegister>,
    sourceBpm: Int,
    playerDefaultBpm: Int,
  ): DurationWindowComparison {
    require(expectedDurationMs.isNotEmpty()) { "The reference score has no timed events" }
    require(actualEvents.size >= expectedDurationMs.size) { "Transcription has fewer timed events than the reference score" }
    require(sourceBpm > 0 && playerDefaultBpm > 0) { "Playback tempos must be positive" }
    var best: DurationWindowComparison? = null
    for (start in 0..actualEvents.size - expectedDurationMs.size) {
      val window = actualEvents.subList(start, start + expectedDurationMs.size)
      val actualDurationMs =
        window.map { event ->
          if (event.measuredDurationMs != null) {
            event.measuredDurationMs.toDouble() * sourceBpm.toDouble() / playerDefaultBpm
          } else {
            event.noteDuration * 15_000.0 / playerDefaultBpm
          }
        }
      val errors =
        expectedDurationMs.indices.map { index ->
          abs(actualDurationMs[index] - expectedDurationMs[index]) / expectedDurationMs[index] * 100.0
        }
      val comparison =
        DurationWindowComparison(
          startIndex = start,
          endIndexExclusive = start + expectedDurationMs.size,
          meanAbsoluteErrorPercent = errors.average(),
          worstAbsoluteErrorPercent = errors.maxOrNull() ?: Double.POSITIVE_INFINITY,
          expectedRestCount = expectedRestCount,
          actualRestCount = window.count { event -> event.note == ShakuhachiNote.REST },
          expectedTotalDurationMs = expectedDurationMs.sum(),
          actualTotalDurationMs = actualDurationMs.sum(),
          expectedEventDurationsMs = expectedDurationMs,
          actualEventDurationsMs = actualDurationMs,
        )
      if (best == null || comparison.meanAbsoluteErrorPercent < best.meanAbsoluteErrorPercent) best = comparison
    }
    return best ?: error("No valid duration-only passage alignment was found")
  }

  private fun relativePitchCents(
    notes: List<ShakuhachiNoteWithRegister>,
    length: ShakuhachiLength,
  ): List<Double> {
    val frequencies =
      ShakuhachiPitchDatabase
        .getPitchesWithRegister(length)
        .associate { pitch -> (pitch.note to pitch.register) to pitch.frequency.toDouble() }
    val noteEvents = notes.filter { note -> note.note != ShakuhachiNote.REST && note.note != ShakuhachiNote.PHRASE_END }
    val noteFrequencies =
      noteEvents.map { note ->
        frequencies[note.note to note.register]
          ?: error("Missing pitch frequency for ${note.note}/${note.register} at length $length")
      }
    return noteFrequencies.map { frequency -> 1200.0 * log10(frequency) / log10(2.0) }
  }

  private fun alignRelativeCents(
    expected: List<Double>,
    actual: List<Double>,
  ): RelativePitchAlignment {
    require(expected.isNotEmpty()) { "The reference score has no pitch events" }
    require(actual.isNotEmpty()) { "The transcription has no pitch events" }
    val expectedRelative = normalizeToFirstPitch(expected)
    val minimumWindowSize = maxOf(1, expected.size / 2)
    val maximumWindowSize = minOf(actual.size, maxOf(minimumWindowSize, expected.size * 3 / 2))
    var bestMatchedCount = -1
    var bestAlignmentScore = -1.0
    var bestWindowStart = 0
    var bestWindowSize = 0
    var bestCountDifference = Int.MAX_VALUE
    for (windowSize in minimumWindowSize..maximumWindowSize) {
      for (start in 0..actual.size - windowSize) {
        val candidate = normalizeToFirstPitch(actual.subList(start, start + windowSize))
        val matchedCount = relativePitchLcsCount(expectedRelative, candidate)
        val countDifference = abs(windowSize - expected.size)
        val alignmentScore = matchedCount * 2.0 / (expected.size + windowSize)
        if (
          alignmentScore > bestAlignmentScore ||
          (alignmentScore == bestAlignmentScore && countDifference < bestCountDifference)
        ) {
          bestMatchedCount = matchedCount
          bestAlignmentScore = alignmentScore
          bestWindowStart = start
          bestWindowSize = windowSize
          bestCountDifference = countDifference
        }
      }
    }
    return RelativePitchAlignment(
      matchedCount = bestMatchedCount,
      alignmentF1Percent = bestAlignmentScore * 100.0,
      pitchRecallPercent = bestMatchedCount * 100.0 / expected.size,
      actualStartIndex = bestWindowStart,
      actualNoteCount = bestWindowSize,
    )
  }

  private fun normalizeToFirstPitch(pitches: List<Double>): List<Double> {
    val firstPitch = pitches.first()
    return pitches.map { pitch -> pitch - firstPitch }
  }

  private fun relativePitchLcsCount(
    expected: List<Double>,
    actual: List<Double>,
  ): Int {
    val lengths = Array(expected.size + 1) { IntArray(actual.size + 1) }
    for (expectedIndex in expected.indices.reversed()) {
      for (actualIndex in actual.indices.reversed()) {
        lengths[expectedIndex][actualIndex] =
          if (abs(expected[expectedIndex] - actual[actualIndex]) <= MAX_RELATIVE_CENTS_ERROR) {
            lengths[expectedIndex + 1][actualIndex + 1] + 1
          } else {
            maxOf(lengths[expectedIndex + 1][actualIndex], lengths[expectedIndex][actualIndex + 1])
          }
      }
    }
    return lengths[0][0]
  }

  private fun pitchSequence(notes: List<ShakuhachiNoteWithRegister>) =
    collapseAdjacentPitches(
      notes
        .filter { note -> note.note != ShakuhachiNote.REST && note.note != ShakuhachiNote.PHRASE_END }
        .map { note -> note.note to note.register },
    )

  private fun collapseAdjacentPitches(pitches: List<Pair<ShakuhachiNote, ShakuhachiRegister>>) =
    pitches.fold(mutableListOf<Pair<ShakuhachiNote, ShakuhachiRegister>>()) { result, pitch ->
      if (result.lastOrNull() != pitch) result.add(pitch)
      result
    }

  private fun <T> longestCommonSubsequenceEventIndices(
    expected: List<T>,
    actual: List<T>,
  ): List<Pair<Int, Int>> {
    val lengths = Array(expected.size + 1) { IntArray(actual.size + 1) }
    for (expectedIndex in expected.indices.reversed()) {
      for (actualIndex in actual.indices.reversed()) {
        lengths[expectedIndex][actualIndex] =
          if (expected[expectedIndex] == actual[actualIndex]) {
            lengths[expectedIndex + 1][actualIndex + 1] + 1
          } else {
            maxOf(lengths[expectedIndex + 1][actualIndex], lengths[expectedIndex][actualIndex + 1])
          }
      }
    }
    val matches = mutableListOf<Pair<Int, Int>>()
    var expectedIndex = 0
    var actualIndex = 0
    while (expectedIndex < expected.size && actualIndex < actual.size) {
      if (
        expected[expectedIndex] == actual[actualIndex] &&
        lengths[expectedIndex][actualIndex] == lengths[expectedIndex + 1][actualIndex + 1] + 1
      ) {
        matches.add(expectedIndex to actualIndex)
        expectedIndex++
        actualIndex++
      } else if (lengths[expectedIndex + 1][actualIndex] >= lengths[expectedIndex][actualIndex + 1]) {
        expectedIndex++
      } else {
        actualIndex++
      }
    }
    return matches
  }

  private fun firstVoicedSample(
    samples: FloatArray,
    sampleRate: Int,
  ): Int? =
    pitchWindows(samples, sampleRate, BASELINE_FRAME_SIZE, BASELINE_HOP_SIZE)
      .firstOrNull { window -> window.pitch != null }
      ?.startSample

  private fun trailingLowVolumeMs(
    windows: List<PitchWindow>,
    sampleCount: Int,
    frameSize: Int,
    sampleRate: Int,
  ): Int {
    val lastAudibleWindow =
      windows.lastOrNull { window -> window.rms >= MIN_POWER_THRESHOLD }
        ?: return sampleCount * 1000 / sampleRate
    val lastAudibleSample = lastAudibleWindow.startSample + frameSize
    return (sampleCount - lastAudibleSample) * 1000 / sampleRate
  }

  private fun transcriptionEventsOverlapping(
    notes: List<ShakuhachiNoteWithRegister>,
    startMs: Double,
    endMs: Double,
    bpm: Int,
  ): String {
    var elapsedMs = 0.0
    val overlappingEvents = mutableListOf<String>()
    for (index in notes.indices) {
      val note = notes[index]
      val durationMs = note.measuredDurationMs?.toDouble() ?: note.noteDuration * 15_000.0 / bpm
      val noteEndMs = elapsedMs + durationMs
      if (elapsedMs < endMs && noteEndMs > startMs) {
        overlappingEvents.add("$index:${note.note}/${note.register}(${durationMs.roundToInt()}ms)")
      }
      elapsedMs = noteEndMs
    }
    return overlappingEvents.joinToString()
  }

  private fun selectShortestReliableWindow(
    source: FloatArray,
    rendered: FloatArray,
    sampleRate: Int,
  ): WindowSelection {
    val sourceBaseline = pitchWindows(source, sampleRate, BASELINE_FRAME_SIZE, BASELINE_HOP_SIZE)
    val renderedBaseline = pitchWindows(rendered, sampleRate, BASELINE_FRAME_SIZE, BASELINE_HOP_SIZE)
    val candidates =
      listOf(128, 192, 256, 320, 384, 512, 768, 1024, 1536, BASELINE_FRAME_SIZE)

    val candidateReliabilities = mutableListOf<String>()
    for (windowSize in candidates) {
      val hopSize = minOf(windowSize / 2, BASELINE_HOP_SIZE)
      val sourceWindows = pitchWindows(source, sampleRate, windowSize, hopSize)
      val renderedWindows = pitchWindows(rendered, sampleRate, windowSize, hopSize)
      val sourceReliability = pitchReliability(sourceBaseline, sourceWindows, windowSize, hopSize)
      val renderedReliability = pitchReliability(renderedBaseline, renderedWindows, windowSize, hopSize)
      val reliabilityPercent = minOf(sourceReliability, renderedReliability)
      candidateReliabilities.add(
        "$windowSize samples: source=${"%.1f".format(sourceReliability)}%, " +
          "generated=${"%.1f".format(renderedReliability)}%",
      )
      if (reliabilityPercent >= MINIMUM_WINDOW_RELIABILITY_PERCENT) {
        return WindowSelection(
          windowSize,
          hopSize,
          sourceWindows,
          renderedWindows,
          reliabilityPercent,
          candidateReliabilities,
        )
      }
    }
    error("No candidate window matched the 2048-sample baseline reliably: ${candidateReliabilities.joinToString()}")
  }

  private fun pitchReliability(
    baseline: List<PitchWindow>,
    candidate: List<PitchWindow>,
    windowSize: Int,
    hopSize: Int,
  ): Float {
    var baselinePitchedWindows = 0
    var reliableWindows = 0
    for (baselineWindow in baseline) {
      val baselinePitch = baselineWindow.pitch ?: continue
      baselinePitchedWindows++
      val baselineCenterSample = baselineWindow.startSample + BASELINE_FRAME_SIZE / 2
      val candidateStartSample = baselineCenterSample - windowSize / 2
      val candidateIndex = (candidateStartSample.toFloat() / hopSize).roundToInt()
      val candidatePitch = candidate.getOrNull(candidateIndex)?.pitch
      if (candidatePitch != null && centsDifference(baselinePitch, candidatePitch) <= MAX_PITCH_ERROR_CENTS) {
        reliableWindows++
      }
    }
    return if (baselinePitchedWindows == 0) {
      0f
    } else {
      reliableWindows * 100f / baselinePitchedWindows
    }
  }

  private fun compareWindows(
    source: List<PitchWindow>,
    rendered: List<PitchWindow>,
    hopSize: Int,
    sampleRate: Int,
  ): WindowComparison {
    val pairedVolumeRatios =
      source.indices.mapNotNull { index ->
        val sourceWindow = source[index]
        val renderedWindow = rendered.getOrNull(index) ?: return@mapNotNull null
        if (sourceWindow.pitch == null || renderedWindow.pitch == null || renderedWindow.rms <= 0f) {
          null
        } else {
          sourceWindow.rms / renderedWindow.rms
        }
      }
    val pitchMatchedVolumeRatios =
      source.indices.mapNotNull { index ->
        val sourceWindow = source[index]
        val renderedWindow = rendered.getOrNull(index) ?: return@mapNotNull null
        val sourcePitch = sourceWindow.pitch ?: return@mapNotNull null
        val renderedPitch = renderedWindow.pitch ?: return@mapNotNull null
        if (renderedWindow.rms <= 0f || centsDifference(sourcePitch, renderedPitch) > MAX_PITCH_ERROR_CENTS) {
          null
        } else {
          sourceWindow.rms / renderedWindow.rms
        }
      }
    val volumeScale = median(pairedVolumeRatios)
    val pitchMatchedVolumeScale = median(pitchMatchedVolumeRatios)
    var sourcePitchWindows = 0
    var generatedPitchWindows = 0
    var pairedPitchWindows = 0
    var matchedPitchWindows = 0
    var bothVoicedVolumeWindows = 0
    var matchedBothVoicedVolumeWindows = 0
    var pitchMatchedVolumeWindows = 0
    var matchedPitchMatchedVolumeWindows = 0
    var comparedVolumeWindows = 0
    var matchedVolumeWindows = 0
    var longestPitchGapWindows = 0
    var currentPitchGapWindows = 0
    var currentPitchGapStartSample = 0
    var longestPitchGapStartSample = 0
    var longestPitchGapSourcePitch = 0f
    var worstPitchErrorCents = 0f
    var worstVolumeErrorDb = 0f
    val windowCount = maxOf(source.size, rendered.size)
    for (index in 0 until windowCount) {
      val sourceWindow = source.getOrNull(index)
      val renderedWindow = rendered.getOrNull(index)
      val sourcePitch = sourceWindow?.pitch
      val renderedPitch = renderedWindow?.pitch
      val sourceIsPitched = sourcePitch != null
      val renderedIsPitched = renderedPitch != null
      if (sourceIsPitched) sourcePitchWindows++
      if (renderedIsPitched) generatedPitchWindows++

      if (sourceIsPitched && renderedIsPitched) {
        pairedPitchWindows++
        val pitchError = centsDifference(sourcePitch, renderedPitch)
        worstPitchErrorCents = maxOf(worstPitchErrorCents, pitchError)
        val pitchMatches = pitchError <= MAX_PITCH_ERROR_CENTS
        if (pitchMatches) matchedPitchWindows++

        if (renderedWindow.rms > 0f && volumeScale > 0f) {
          bothVoicedVolumeWindows++
          val volumeErrorDb = abs(20f * log10(sourceWindow.rms / (renderedWindow.rms * volumeScale)))
          worstVolumeErrorDb = maxOf(worstVolumeErrorDb, volumeErrorDb)
          if (volumeErrorDb <= MAX_VOLUME_ERROR_DB) matchedBothVoicedVolumeWindows++
        }
        if (pitchMatches && renderedWindow.rms > 0f && pitchMatchedVolumeScale > 0f) {
          pitchMatchedVolumeWindows++
          val pitchMatchedVolumeErrorDb =
            abs(20f * log10(sourceWindow.rms / (renderedWindow.rms * pitchMatchedVolumeScale)))
          if (pitchMatchedVolumeErrorDb <= MAX_VOLUME_ERROR_DB) matchedPitchMatchedVolumeWindows++
        }
      }

      if (sourceIsPitched && !renderedIsPitched) {
        if (currentPitchGapWindows == 0) {
          currentPitchGapStartSample = sourceWindow.startSample
        }
        currentPitchGapWindows++
        if (currentPitchGapWindows > longestPitchGapWindows) {
          longestPitchGapWindows = currentPitchGapWindows
          longestPitchGapStartSample = currentPitchGapStartSample
          longestPitchGapSourcePitch = sourcePitch
        }
      } else {
        currentPitchGapWindows = 0
      }

      if (sourceIsPitched || renderedIsPitched) {
        comparedVolumeWindows++
        if (sourceIsPitched && renderedIsPitched && volumeScale > 0f) {
          val sourceVolume = sourceWindow.rms
          val renderedVolume = renderedWindow.rms * volumeScale
          val volumeErrorDb = abs(20f * log10(sourceVolume / renderedVolume))
          if (volumeErrorDb <= MAX_VOLUME_ERROR_DB) matchedVolumeWindows++
        }
      }
    }

    return WindowComparison(
      sourcePitchWindows = sourcePitchWindows,
      pairedPitchWindows = pairedPitchWindows,
      generatedPitchWindows = generatedPitchWindows,
      matchedPitchWindows = matchedPitchWindows,
      bothVoicedVolumeWindows = bothVoicedVolumeWindows,
      matchedBothVoicedVolumeWindows = matchedBothVoicedVolumeWindows,
      pitchMatchedVolumeWindows = pitchMatchedVolumeWindows,
      matchedPitchMatchedVolumeWindows = matchedPitchMatchedVolumeWindows,
      comparedVolumeWindows = comparedVolumeWindows,
      matchedVolumeWindows = matchedVolumeWindows,
      longestPitchGapMs = longestPitchGapWindows * hopSize * 1000 / sampleRate,
      longestPitchGapStartSample = longestPitchGapStartSample,
      longestPitchGapSourcePitch = longestPitchGapSourcePitch,
      worstPitchErrorCents = worstPitchErrorCents,
      worstVolumeErrorDb = worstVolumeErrorDb,
    )
  }

  private fun readMonoPcm16(file: File): Recording {
    val stream = AudioSystem.getAudioInputStream(file)
    val format = stream.format
    require(format.channels == 1 && format.sampleSizeInBits == 16) { "Expected decoded mono PCM16: $format" }
    val bytes = stream.use { it.readAllBytes() }
    val samples =
      FloatArray(bytes.size / 2) { index ->
        val low = bytes[index * 2].toInt() and 0xff
        val high = bytes[index * 2 + 1].toInt()
        ((high shl 8) or low).toShort() / 32768f
      }
    return Recording(samples, format.sampleRate.toInt())
  }

  private fun pitchWindows(
    samples: FloatArray,
    sampleRate: Int,
    frameSize: Int,
    hopSize: Int,
    measureQuietTones: Boolean = false,
    minimumConfidence: Float = 0.35f,
  ): List<PitchWindow> {
    if (samples.size < frameSize) return emptyList()
    val detector = YinPitchDetector()
    val windows = mutableListOf<PitchWindow>()
    val frame = FloatArray(frameSize)
    val lastStart = samples.size - frameSize
    for (startSample in 0..lastStart step hopSize) {
      samples.copyInto(frame, startIndex = startSample, endIndex = startSample + frameSize)
      val rms = rootMeanSquare(frame)
      // A quiet synthesized tone can still have a pitch; keep its actual RMS for the volume metrics.
      if (measureQuietTones && rms in (1f / 32_768f)..<MIN_POWER_THRESHOLD) {
        val gain = 2f * MIN_POWER_THRESHOLD / rms
        for (index in frame.indices) frame[index] *= gain
      }
      val result = detector.detectPitch(frame, sampleRate)
      val pitch = if (result.confidence >= minimumConfidence) result.pitch else null
      windows.add(PitchWindow(startSample, pitch, rms))
    }
    return windows
  }

  private fun rootMeanSquare(samples: FloatArray): Float {
    var sumSquares = 0.0
    for (sample in samples) {
      sumSquares += sample * sample
    }
    return sqrt(sumSquares / samples.size).toFloat()
  }

  private fun median(values: List<Float>): Float {
    if (values.isEmpty()) return 0f
    val sorted = values.sorted()
    return sorted[sorted.size / 2]
  }

  private fun centsDifference(
    first: Float,
    second: Float,
  ): Float = abs(1200f * kotlin.math.log2(first / second))

  private fun formatPitchFramesAroundGap(
    frames: List<PitchFrameEvidence>,
    sourceStartSample: Int,
    gapStartSample: Int,
    gapDurationMs: Int,
    sampleRate: Int,
    length: ShakuhachiLength,
  ): String {
    val contextSamples = sampleRate / 10
    val gapEndSample = gapStartSample + gapDurationMs * sampleRate / 1000
    val nearbyFrames =
      frames.filter { frame ->
        val frameCenter = frame.startSample + frame.frameSize / 2
        frameCenter >= gapStartSample - contextSamples && frameCenter <= gapEndSample + contextSamples
      }
    val gapFrames =
      nearbyFrames.filter { frame ->
        val frameCenter = frame.startSample + frame.frameSize / 2
        frameCenter >= gapStartSample && frameCenter <= gapEndSample
      }
    val shownFrames =
      if (nearbyFrames.size <= 40) {
        nearbyFrames
      } else {
        val step = maxOf(1, (nearbyFrames.size - 10) / 20)
        nearbyFrames.filterIndexed { index, _ -> index < 5 || index >= nearbyFrames.size - 5 || index % step == 0 }
      }
    val confidenceRange =
      gapFrames.minOfOrNull { frame -> frame.confidence }?.let { min ->
        val max = gapFrames.maxOf { frame -> frame.confidence }
        "${"%.3f".format(min)}..${"%.3f".format(max)}"
      } ?: "none"
    val shortRmsRange =
      gapFrames.minOfOrNull { frame -> frame.shortRms }?.let { min ->
        val max = gapFrames.maxOf { frame -> frame.shortRms }
        "${"%.4f".format(min)}..${"%.4f".format(max)}"
      } ?: "none"
    val frameSummary =
      shownFrames
        .joinToString(separator = "; ") { frame ->
          val frameCenter = frame.startSample + frame.frameSize / 2
          val timeAfterOnsetMs = (frameCenter - sourceStartSample) * 1000.0 / sampleRate
          val pitch = frame.pitch?.let { value -> "%.1fHz".format(value) } ?: "none"
          val target = frameClassification(frame.pitch, frame.confidence, length)
          "t=${"%.0f".format(timeAfterOnsetMs)}ms,pitch=$pitch,confidence=${"%.3f".format(frame.confidence)}," +
            "shortRms=${"%.4f".format(frame.shortRms)},frameRms=${"%.4f".format(frame.frameRms)},class=$target"
        }.ifEmpty { "none" }
    return "gapFrames=${gapFrames.size},confidenceRange=$confidenceRange,shortRmsRange=$shortRmsRange," +
      "shownFrames=${shownFrames.size}[$frameSummary]"
  }

  private fun frameClassification(
    pitch: Float?,
    confidence: Float,
    length: ShakuhachiLength,
  ): String {
    if (pitch == null) return "no candidate"
    if (confidence < 0.35f) return "confidence below 0.35"
    val closest = ShakuhachiPitchDatabase.findClosestPitchWithRegister(pitch, length) ?: return "outside pitch database"
    val cents = centsDifference(pitch, closest.pitch.frequency)
    return if (cents > 80f) {
      "outside 80c"
    } else {
      "${closest.pitch.note}/${closest.pitch.register}"
    }
  }

  private fun summarizePitchErrors(
    source: List<PitchWindow>,
    rendered: List<PitchWindow>,
    notes: List<ShakuhachiNoteWithRegister>,
    bpm: Int,
    sampleRate: Int,
    frameSize: Int,
    length: ShakuhachiLength,
  ): String {
    val events = timedNoteEvents(notes, bpm)
    val groups = linkedMapOf<String, PitchErrorBucket>()
    var mismatchedWindows = 0
    for (index in source.indices) {
      val sourceWindow = source[index]
      val sourcePitch = sourceWindow.pitch ?: continue
      val renderedPitch = rendered.getOrNull(index)?.pitch ?: continue
      val error = centsDifference(sourcePitch, renderedPitch)
      if (error <= MAX_PITCH_ERROR_CENTS) continue

      mismatchedWindows++
      val timeMs = (sourceWindow.startSample + frameSize / 2) * 1000.0 / sampleRate
      val event = timedNoteAt(events, timeMs)
      val nearBoundary =
        event != null &&
          minOf(timeMs - event.startMs, event.endMs - timeMs) <= frameSize * 500.0 / sampleRate
      val sourceTarget = targetName(sourcePitch, length)
      val renderedTarget = targetName(renderedPitch, length)
      val eventTarget = event?.note?.let { note -> "${note.note}/${note.register}" } ?: "outside-event"
      val key = "$eventTarget:$sourceTarget->$renderedTarget:${if (nearBoundary) "transition" else "sustained"}"
      val bucket = groups.getOrPut(key) { PitchErrorBucket() }
      bucket.windows++
      bucket.worstCents = maxOf(bucket.worstCents, error)
    }
    val summary =
      groups.entries
        .sortedByDescending { entry -> entry.value.windows }
        .take(10)
        .joinToString { entry ->
          "${entry.key}=${entry.value.windows} windows,worst=${"%.0f".format(entry.value.worstCents)}c"
        }.ifEmpty { "no pitch mismatches above ${MAX_PITCH_ERROR_CENTS.toInt()}c" }
    return "$mismatchedWindows mismatched windows; $summary"
  }

  private fun targetName(
    pitch: Float,
    length: ShakuhachiLength,
  ): String =
    ShakuhachiPitchDatabase
      .findClosestPitchWithRegister(pitch, length)
      ?.pitch
      ?.let { target -> "${target.note}/${target.register}" }
      ?: "no-target"

  private fun compareHarmonicEnvelopes(
    sourceSamples: FloatArray,
    sourceWindows: List<PitchWindow>,
    variants: List<HarmonicVariant>,
    transcription: List<ShakuhachiNoteWithRegister>,
    bpm: Int,
    sampleRate: Int,
    frameSize: Int,
  ): List<String> {
    val events = timedNoteEvents(transcription, bpm)
    val hannWindow =
      FloatArray(frameSize) { index ->
        (0.5 - 0.5 * cos(2.0 * PI * index / (frameSize - 1))).toFloat()
      }
    return variants.map { variant ->
      val points = mutableListOf<HarmonicPoint>()
      for (index in sourceWindows.indices) {
        val sourceWindow = sourceWindows[index]
        val sourcePitch = sourceWindow.pitch ?: continue
        val renderedWindow = variant.windows.getOrNull(index) ?: continue
        val renderedPitch = renderedWindow.pitch ?: continue
        if (centsDifference(sourcePitch, renderedPitch) > MAX_PITCH_ERROR_CENTS) continue
        val startSample = sourceWindow.startSample
        if (startSample + frameSize > sourceSamples.size || startSample + frameSize > variant.samples.size) continue
        val sourceLevel = harmonicEnvelope(sourceSamples, startSample, sourcePitch, sampleRate, hannWindow)
        val renderedLevel = harmonicEnvelope(variant.samples, startSample, sourcePitch, sampleRate, hannWindow)
        if (sourceLevel <= 0f || renderedLevel <= 0f) continue
        val timeMs = (startSample + frameSize / 2) * 1000.0 / sampleRate
        val event = timedNoteAt(events, timeMs)
        val progress =
          if (event == null || event.durationMs <= 0.0) {
            -1.0
          } else {
            (timeMs - event.startMs) / event.durationMs
          }
        points.add(HarmonicPoint(event?.index ?: -1, progress, sourceLevel, renderedLevel))
      }
      val scale = median(points.map { point -> point.sourceLevel / point.renderedLevel })
      val matchedWindows =
        points.count { point ->
          abs(20f * log10(point.sourceLevel / (point.renderedLevel * scale))) <= MAX_VOLUME_ERROR_DB
        }
      val rampFits = rampFits(points, events)
      val rampErrors = rampFits.map { fit -> abs(fit.sourceChangeDb - fit.renderedChangeDb) }
      val sourceRamps = rampFits.count { fit -> abs(fit.sourceChangeDb) >= 3f }
      val explicitRamps = rampFits.count { fit -> fit.explicitRamp }
      val matchedRamps = rampErrors.count { error -> error <= 3f }
      val pointCount = points.size
      val variantName = variant.name
      "$variantName=$matchedWindows/$pointCount harmonic windows " +
        "(${percent(matchedWindows, points.size)}%), rampNotes=${rampFits.size}, " +
        "notationRampNotes=$explicitRamps, sourceRamps>=3dB=$sourceRamps, " +
        "medianRampError=${"%.1f".format(median(rampErrors))}dB, matchedRampNotes(<=3dB)=$matchedRamps/${rampFits.size}"
    }
  }

  private fun harmonicEnvelope(
    samples: FloatArray,
    startSample: Int,
    fundamentalHz: Float,
    sampleRate: Int,
    window: FloatArray,
  ): Float {
    var totalPower = 0f
    for (harmonic in 1..5) {
      val frequency = fundamentalHz * harmonic
      if (frequency >= sampleRate / 2f) break
      val coefficient = 2f * cos((2.0 * PI * frequency / sampleRate).toFloat().toDouble()).toFloat()
      var previous = 0f
      var previousPrevious = 0f
      for (index in window.indices) {
        val current = samples[startSample + index] * window[index] + coefficient * previous - previousPrevious
        previousPrevious = previous
        previous = current
      }
      totalPower += maxOf(0f, previous * previous + previousPrevious * previousPrevious - coefficient * previous * previousPrevious)
    }
    return sqrt(totalPower)
  }

  private fun rampFits(
    points: List<HarmonicPoint>,
    events: List<TimedNoteEvent>,
  ): List<NoteRampFit> {
    val pointsByEvent = points.filter { point -> point.eventIndex >= 0 }.groupBy { point -> point.eventIndex }
    return events.mapNotNull { event ->
      if (event.durationMs < 300.0 || event.note.note == ShakuhachiNote.REST || event.note.note == ShakuhachiNote.PHRASE_END) {
        return@mapNotNull null
      }
      val eventPoints = pointsByEvent[event.index] ?: return@mapNotNull null
      val early = eventPoints.filter { point -> point.progress >= 0.2 && point.progress < 0.4 }
      val late = eventPoints.filter { point -> point.progress >= 0.6 && point.progress < 0.8 }
      if (early.size < 2 || late.size < 2) return@mapNotNull null
      val sourceChangeDb = levelChangeDb(early.map { point -> point.sourceLevel }, late.map { point -> point.sourceLevel })
      val renderedChangeDb =
        levelChangeDb(early.map { point -> point.renderedLevel }, late.map { point -> point.renderedLevel })
      NoteRampFit(
        sourceChangeDb = sourceChangeDb,
        renderedChangeDb = renderedChangeDb,
        explicitRamp = event.note.volumeFadeCount > 0 || event.note.volumeCrescendoCount > 0,
      )
    }
  }

  private fun levelChangeDb(
    early: List<Float>,
    late: List<Float>,
  ): Float = 20f * log10(median(late) / median(early))

  private fun timedNoteEvents(
    notes: List<ShakuhachiNoteWithRegister>,
    bpm: Int,
  ): List<TimedNoteEvent> {
    var cursorMs = 0.0
    return notes.mapIndexed { index, note ->
      val durationMs = note.measuredDurationMs?.toDouble() ?: note.noteDuration * 15_000.0 / bpm
      val event = TimedNoteEvent(index, note, cursorMs, cursorMs + durationMs)
      cursorMs += durationMs
      event
    }
  }

  private fun timedNoteAt(
    events: List<TimedNoteEvent>,
    timeMs: Double,
  ): TimedNoteEvent? {
    var low = 0
    var high = events.lastIndex
    while (low <= high) {
      val middle = (low + high) / 2
      val event = events[middle]
      when {
        timeMs < event.startMs -> high = middle - 1
        timeMs >= event.endMs -> low = middle + 1
        else -> return event
      }
    }
    return null
  }

  private fun percent(
    numerator: Int,
    denominator: Int,
  ): String = if (denominator == 0) "0.0" else "%.1f".format(numerator * 100f / denominator)

  private data class PitchFrameEvidence(
    val startSample: Int,
    val frameSize: Int,
    val pitch: Float?,
    val confidence: Float,
    val shortRms: Float,
    val frameRms: Float,
  )

  private data class HarmonicVariant(
    val name: String,
    val samples: FloatArray,
    val windows: List<PitchWindow>,
  )

  private data class HarmonicPoint(
    val eventIndex: Int,
    val progress: Double,
    val sourceLevel: Float,
    val renderedLevel: Float,
  )

  private data class TimedNoteEvent(
    val index: Int,
    val note: ShakuhachiNoteWithRegister,
    val startMs: Double,
    val endMs: Double,
  ) {
    val durationMs: Double
      get() = endMs - startMs
  }

  private data class NoteRampFit(
    val sourceChangeDb: Float,
    val renderedChangeDb: Float,
    val explicitRamp: Boolean,
  )

  private data class PitchErrorBucket(
    var windows: Int = 0,
    var worstCents: Float = 0f,
  )

  private data class Recording(
    val samples: FloatArray,
    val sampleRate: Int,
  )

  private data class PitchWindow(
    val startSample: Int,
    val pitch: Float?,
    val rms: Float,
  )

  private data class WindowSelection(
    val windowSize: Int,
    val hopSize: Int,
    val sourceWindows: List<PitchWindow>,
    val renderedWindows: List<PitchWindow>,
    val reliabilityPercent: Float,
    val testedCandidates: List<String>,
  )

  private data class DurationWindowComparison(
    val startIndex: Int,
    val endIndexExclusive: Int,
    val meanAbsoluteErrorPercent: Double,
    val worstAbsoluteErrorPercent: Double,
    val expectedRestCount: Int,
    val actualRestCount: Int,
    val expectedTotalDurationMs: Double,
    val actualTotalDurationMs: Double,
    val expectedEventDurationsMs: List<Double>,
    val actualEventDurationsMs: List<Double>,
  ) {
    val passageDurationErrorPercent: Double
      get() = abs(actualTotalDurationMs - expectedTotalDurationMs) / expectedTotalDurationMs * 100.0
  }

  private data class RelativePitchAlignment(
    val matchedCount: Int,
    val alignmentF1Percent: Double,
    val pitchRecallPercent: Double,
    val actualStartIndex: Int,
    val actualNoteCount: Int,
  )

  private data class ScorePassageAlignment(
    val actualStartEvent: Int,
    val actualEndEventExclusive: Int,
    val matchedNoteCount: Int,
    val scoreMatchPercent: Float,
    val matchedPairs: List<Pair<Int, Int>>,
  )

  private data class WindowComparison(
    val sourcePitchWindows: Int,
    val pairedPitchWindows: Int,
    val generatedPitchWindows: Int,
    val matchedPitchWindows: Int,
    val bothVoicedVolumeWindows: Int,
    val matchedBothVoicedVolumeWindows: Int,
    val pitchMatchedVolumeWindows: Int,
    val matchedPitchMatchedVolumeWindows: Int,
    val comparedVolumeWindows: Int,
    val matchedVolumeWindows: Int,
    val longestPitchGapMs: Int,
    val longestPitchGapStartSample: Int,
    val longestPitchGapSourcePitch: Float,
    val worstPitchErrorCents: Float,
    val worstVolumeErrorDb: Float,
  ) {
    val pitchCoveragePercent: Float
      get() = if (sourcePitchWindows == 0) 0f else pairedPitchWindows * 100f / sourcePitchWindows

    val pitchMatchPercent: Float
      get() = if (pairedPitchWindows == 0) 0f else matchedPitchWindows * 100f / pairedPitchWindows

    val volumeMatchPercent: Float
      get() = if (comparedVolumeWindows == 0) 0f else matchedVolumeWindows * 100f / comparedVolumeWindows

    val bothVoicedVolumeMatchPercent: Float
      get() = if (bothVoicedVolumeWindows == 0) 0f else matchedBothVoicedVolumeWindows * 100f / bothVoicedVolumeWindows

    val pitchMatchedVolumeMatchPercent: Float
      get() =
        if (pitchMatchedVolumeWindows == 0) {
          0f
        } else {
          matchedPitchMatchedVolumeWindows * 100f / pitchMatchedVolumeWindows
        }
  }

  private fun measuredDurationInGridUnits(
    durationMs: Double,
    gridBpm: Int,
  ): Double = durationMs / (15_000.0 / gridBpm)

  private data class GridTimedNote(
    val start: Double,
    val end: Double,
    val note: ShakuhachiNoteWithRegister,
    val cents: Double?,
  )

  private data class GridOffsetEvaluation(
    val offset: Double,
    val pitchShiftCents: Double,
    val score: Double,
  )

  private data class GridCellOutcome(
    val stateMismatch: Boolean,
    val pairedPitch: Boolean,
    val pitchMismatch: Boolean,
  )

  private data class GridPitchContour(
    val noteNumber: Int,
    val event: GridTimedNote,
    val contour: PitchContourVariation,
  )

  private data class PitchContourVariation(
    val voicedFrames: Int,
    val detrendedRangeCents: Double,
    val directionChanges: Int,
    val medianOffsetCents: Double?,
    val nearTargetFrames: Int,
    val octaveShiftFrames: Int,
  ) {
    val isVibratoLike: Boolean
      get() = voicedFrames >= 6 && detrendedRangeCents >= 35.0 && directionChanges >= 2
  }

  private fun harmonicSalience(
    samples: FloatArray,
    startSample: Int,
    sampleRate: Int,
    fundamentalHz: Float,
  ): Double {
    var salience = 0.0
    var weight = 1.0
    for (harmonic in 1..4) {
      val harmonicHz = fundamentalHz * harmonic
      if (harmonicHz >= sampleRate / 2.0) break
      var peakMagnitude = 0.0
      for (scaleIndex in 0..2) {
        val frequencyScale =
          when (scaleIndex) {
            0 -> 0.98
            1 -> 1.0
            else -> 1.02
          }
        peakMagnitude =
          maxOf(
            peakMagnitude,
            goertzelMagnitude(
              samples,
              startSample,
              sampleRate,
              (harmonicHz * frequencyScale).toFloat(),
            ),
          )
      }
      salience += peakMagnitude * weight
      weight *= 0.5
    }
    return salience
  }

  private fun goertzelMagnitude(
    samples: FloatArray,
    startSample: Int,
    sampleRate: Int,
    frequencyHz: Float,
  ): Double {
    val omega = 2.0 * PI * frequencyHz / sampleRate
    val coefficient = 2.0 * cos(omega)
    var previous = 0.0
    var previousPrevious = 0.0
    val endSample = (startSample + 4_096).coerceAtMost(samples.size)
    for (sampleIndex in startSample until endSample) {
      val current = samples[sampleIndex] + coefficient * previous - previousPrevious
      previousPrevious = previous
      previous = current
    }
    val magnitudeSquared = previous * previous + previousPrevious * previousPrevious - coefficient * previous * previousPrevious
    return sqrt(magnitudeSquared.coerceAtLeast(0.0)) / (endSample - startSample)
  }
}
