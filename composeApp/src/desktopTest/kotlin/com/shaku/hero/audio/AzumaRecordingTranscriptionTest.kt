package com.shaku.hero.audio

import com.shaku.hero.data.JvmAudioFileReader
import com.shaku.hero.data.JvmMidiResourceReader
import com.shaku.hero.data.MidiParser
import com.shaku.hero.data.MidiShakuConverter
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiPitchDatabase
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.ShakuhachiSongDatabase
import com.shaku.hero.data.SongNotationParser
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import com.shaku.hero.viewmodel.HeroUiState
import java.io.File
import javax.sound.sampled.AudioSystem
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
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
    const val MAX_DURATION_ERROR_PERCENT = 30.0
    const val MAX_RELATIVE_CENTS_ERROR = 100.0
    const val MIN_RELATIVE_PITCH_MATCH_PERCENT = 70.0
    const val MAX_VOLUME_ERROR_DB = 6f
    const val MIN_POWER_THRESHOLD = 0.005f
    private val bundledSongs by lazy {
      ShakuhachiSongDatabase(MidiShakuConverter(MidiParser(JvmMidiResourceReader()))).getAllSongs()
    }
  }

  @Test
  fun transcriptionToneRenderingMatchesPitchAndVolumeInShortWindows() =
    runRecordingDiagnostic(
      "AzumaKikyoGensokyoku.wav",
      "Azuma Kikyo Gensokyoku",
      enforceReferenceThresholds = true,
    )

  @Test
  fun azumaKomoriutaTranscriptionToneRenderingMatchesPitchAndVolume() = runRecordingDiagnostic("AzumaKomoriuta.wav", "Azuma-ryū Komoriuta")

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
  fun lamentOfTheStormRepeatedScoreTranscribesWithVolumeNotation() =
    runRecordingDiagnostic(
      "GOT-Lament-of-the-Storm.wav",
      "Lament Of The Storm - GOT",
      enforceReferenceThresholds = true,
      bundledSongId = "lament-of-the-storm",
    )

  @Test
  fun shadowsInTheFogRepeatedScoreTranscribesWithVolumeNotation() =
    runRecordingDiagnostic(
      "GOT-Shadows-In-The-Fog.wav",
      "Shadows In The Fog - GOT",
      enforceReferenceThresholds = true,
      bundledSongId = "shadows-in-the-fog",
    )

  @Test
  fun theSunsWarmEmbraceRepeatedScoreTranscribesWithVolumeNotation() =
    runRecordingDiagnostic(
      "GOT-The-Suns-Warm-Embrace.wav",
      "The Sun's Warm Embrace - GOT",
      enforceReferenceThresholds = true,
      bundledSongId = "sun-warm-embrace",
    )

  @Test
  fun pyinTranscriptionMatchesBundledGotNoteDurationsWithoutPitchChecks() {
    val gotRecordings =
      listOf(
        "GOT-Lament-of-the-Storm.wav" to "lament-of-the-storm",
        "GOT-Shadows-In-The-Fog.wav" to "shadows-in-the-fog",
        "GOT-The-Suns-Warm-Embrace.wav" to "sun-warm-embrace",
      )
    val songDatabase = ShakuhachiSongDatabase(MidiShakuConverter(MidiParser(JvmMidiResourceReader())))
    val failures = mutableListOf<String>()

    gotRecordings.forEach { recordingAndSong ->
      val recordingFile = File("../media/test_data/${recordingAndSong.first}")
      assertTrue(recordingFile.isFile, "Missing GOT recording: ${recordingFile.path}")
      val transcription = AudioFileTranscriber(JvmAudioFileReader()).transcribe(recordingFile.path, ShakuhachiLength.L_1_8)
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
      val comparison =
        bestDurationWindow(
          expectedDurationMs,
          expectedEventIndices.count { index -> reference.notes[index].note == ShakuhachiNote.REST },
          actualEvents,
          transcription.bpm,
          playerDefaultBpm,
        )
      if (comparison.actualRestCount != comparison.expectedRestCount) {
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
          "events=${expectedDurationMs.size}, passageNotes=${comparison.startIndex}..${comparison.endIndexExclusive}",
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
        "GOT-Lament-of-the-Storm.wav" to "lament-of-the-storm",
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
      val allowedCountDifference = maxOf(2, (expected.size * 0.1).roundToInt())
      val noteCountMatches = countDifference <= allowedCountDifference
      println(
        "${recordingAndSong.first} note-count match: expected=${expected.size}, " +
          "matched-passage=${alignment.actualNoteCount}, transcription-BPM=${transcription.bpm}, length=${transcription.length}, " +
          "allowed=±$allowedCountDifference, " +
          "range=${alignment.actualStartIndex}..${alignment.actualStartIndex + alignment.actualNoteCount}",
      )
      val actualPitchEvents =
        transcription.notes.filter { note ->
          note.note != ShakuhachiNote.REST && note.note != ShakuhachiNote.PHRASE_END
        }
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
    val length = ShakuhachiLength.L_1_8
    val sourceStart =
      firstVoicedSample(recording.samples, recording.sampleRate)
        ?: error("No voiced start was detected in $trackName.")
    val source = recording.samples.copyOfRange(sourceStart, recording.samples.size)
    val tempoEstimate = TempoDetector.detect(recording.samples, recording.sampleRate)
    val detectedBpm = TempoDetector.bpmOrDefault(tempoEstimate)
    val production = AudioFileTranscriber(JvmAudioFileReader()).transcribe(recordingFile.path, length)
    val referenceSong =
      bundledSongs.singleOrNull { song -> song.id == bundledSongId } ?: error("Missing bundled reference song $bundledSongId")
    val expectedPassage = pitchSequence(referenceSong.notes)
    val sourceWindow = selectSourceWindow(source, recording.sampleRate)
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

    candidates.forEach { candidate ->
      val maxBpm = candidate.first
      val bpm = candidate.second
      val transcriptions =
        if (bpm == production.bpm) {
          listOf(
            false to production.notes,
            true to
              FluteTranscriptionEngine().transcribe(
                recording.samples,
                recording.sampleRate,
                FluteTranscriptionEngine.TranscriptionConfig(length, bpm, multiPass = true),
              ),
          )
        } else {
          listOf(
            false to
              FluteTranscriptionEngine().transcribe(
                recording.samples,
                recording.sampleRate,
                FluteTranscriptionEngine.TranscriptionConfig(length, bpm),
              ),
          )
        }
      transcriptions.forEach { mode ->
        val multiPass = mode.first
        val transcription = mode.second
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
        val scoreMatchPercent = alignment.scoreMatchPercent
        val rendered = ToneGeneratorTestRenderer.renderNotes(notationNotes, length, bpm, recording.sampleRate)
        val renderedStart =
          firstVoicedSample(rendered, recording.sampleRate)
            ?: error("No voiced start was detected in the rendered transcription.")
        val renderedFromOnset = rendered.copyOfRange(renderedStart, rendered.size)
        val sourceWindows = pitchWindows(source, recording.sampleRate, sourceWindow.first, sourceWindow.second)
        val renderedWindows = pitchWindows(renderedFromOnset, recording.sampleRate, sourceWindow.first, sourceWindow.second)
        val alignedWindows =
          passageAlignedWindows(
            sourceWindows,
            renderedWindows,
            transcription,
            notationNotes,
            passageRange,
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
            "pitchCoverage=${"%.1f".format(comparison.pitchCoveragePercent)}%, " +
            "pitchMatch=${"%.1f".format(comparison.pitchMatchPercent)}%, " +
            "volumeMatch=${"%.1f".format(comparison.volumeMatchPercent)}%, " +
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

    val defaultComparison = productionComparison ?: error("Production BPM was not included in the clamp experiment.")
    assertTrue(defaultComparison.pitchCoveragePercent >= 70f, "Passage pitch coverage below 70%: $defaultComparison")
    assertTrue(defaultComparison.pitchMatchPercent >= 70f, "Passage pitch match below 70%: $defaultComparison")
    assertTrue(defaultComparison.volumeMatchPercent >= 85f, "Passage volume match below 85%: $defaultComparison")
    assertTrue(productionScoreMatchPercent >= 70f, "Bundled passage score match below 70%: $productionScoreMatchPercent%")
    assertTrue(productionVolumeNoteCount > 0, "Transcription emitted no volume notation for $trackName")
    assertTrue(productionPassageDurationMs > 0.0, "The transcribed score passage has no duration for $trackName")
    assertTrue(defaultComparison.longestPitchGapMs <= 275, "Passage has an excessively long pitch gap: $defaultComparison")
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
    val minimumWindowSize = maxOf(1, expected.size / 2)
    val maximumWindowSize = minOf(actual.size, maxOf(minimumWindowSize, expected.size * 3 / 2))
    var bestMatchedIndices = emptyList<Int>()
    for (windowSize in minimumWindowSize..maximumWindowSize) {
      for (start in 0..actual.size - windowSize) {
        val matches =
          longestCommonSubsequenceActualIndices(
            expected,
            actual.subList(start, start + windowSize),
          ).map { index -> index + start }
        val bestSpan = bestMatchedIndices.lastOrNull()?.minus(bestMatchedIndices.first()) ?: Int.MAX_VALUE
        val matchSpan = matches.lastOrNull()?.minus(matches.firstOrNull() ?: 0) ?: Int.MAX_VALUE
        if (matches.size > bestMatchedIndices.size || matches.size == bestMatchedIndices.size && matchSpan < bestSpan) {
          bestMatchedIndices = matches
        }
      }
    }
    return ScorePassageAlignment(
      actualStartEvent = bestMatchedIndices.firstOrNull() ?: 0,
      actualEndEventExclusive = (bestMatchedIndices.lastOrNull() ?: -1) + 1,
      matchedNoteCount = bestMatchedIndices.size,
      scoreMatchPercent = if (expected.isEmpty()) 0f else bestMatchedIndices.size * 100f / expected.size,
    )
  }

  private fun selectSourceWindow(
    source: FloatArray,
    sampleRate: Int,
  ): Pair<Int, Int> {
    val baseline = pitchWindows(source, sampleRate, BASELINE_FRAME_SIZE, BASELINE_HOP_SIZE)
    val candidates = listOf(128, 192, 256, 320, 384, 512, 768, 1024, 1536, BASELINE_FRAME_SIZE)
    val diagnostics = mutableListOf<String>()
    candidates.forEach { windowSize ->
      val hopSize = minOf(windowSize / 2, BASELINE_HOP_SIZE)
      val windows = pitchWindows(source, sampleRate, windowSize, hopSize)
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
    bpm: Int,
    sampleRate: Int,
    frameSize: Int,
    hopSize: Int,
  ): Pair<List<PitchWindow>, List<PitchWindow>> {
    val alignedSource = mutableListOf<PitchWindow>()
    val alignedRendered = mutableListOf<PitchWindow>()
    var sourceStartMs = 0.0
    var renderedStartMs = 0.0
    var renderedWindowIndex = 0
    sourceNotes.indices.forEach { noteIndex ->
      val sourceNote = sourceNotes[noteIndex]
      val renderedNote = renderedNotes[noteIndex]
      val sourceDurationMs = sourceNote.measuredDurationMs?.toDouble() ?: sourceNote.noteDuration * 15_000.0 / bpm
      val renderedDurationMs = renderedNote.noteDuration * 15_000.0 / bpm
      val renderedEndMs = renderedStartMs + renderedDurationMs
      if (noteIndex in passageRange && sourceDurationMs > 0.0 && renderedDurationMs > 0.0) {
        while (
          renderedWindowIndex < renderedWindows.size &&
          (renderedWindows[renderedWindowIndex].startSample + frameSize / 2) * 1000.0 / sampleRate < renderedStartMs
        ) {
          renderedWindowIndex++
        }
        while (renderedWindowIndex < renderedWindows.size) {
          val renderedWindow = renderedWindows[renderedWindowIndex]
          val renderedCenterMs = (renderedWindow.startSample + frameSize / 2) * 1000.0 / sampleRate
          if (renderedCenterMs >= renderedEndMs) break
          val progress = ((renderedCenterMs - renderedStartMs) / renderedDurationMs).coerceIn(0.0, 1.0)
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
      renderedStartMs = renderedEndMs
    }
    return alignedSource to alignedRendered
  }

  private fun runRecordingDiagnostic(
    recordingName: String,
    trackName: String,
    enforceReferenceThresholds: Boolean = false,
    bundledSongId: String? = null,
  ) {
    val recordingFile = File("../media/test_data/$recordingName")
    if (bundledSongId != null) {
      runPassageAlignedDiagnostic(recordingFile, trackName, bundledSongId)
    } else {
      runRecordingDiagnostic(recordingFile, trackName, enforceReferenceThresholds)
    }
  }

  private fun runRecordingDiagnostic(
    recordingFile: File,
    trackName: String,
    enforceReferenceThresholds: Boolean = false,
  ) {
    assertTrue(recordingFile.isFile, "Missing test recording: ${recordingFile.path}")
    val recording = readMonoPcm16(recordingFile)
    val length = ShakuhachiLength.L_1_8
    val diagnosticPitchDetector = FrameRecordingPitchDetector()
    val bpm = 80
    val transcription =
      FluteTranscriptionEngine(pitchDetector = diagnosticPitchDetector).transcribe(
        recording.samples,
        recording.sampleRate,
        FluteTranscriptionEngine.TranscriptionConfig(length, bpm),
      )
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
        diagnosticPitchDetector.frames,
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
    if (enforceReferenceThresholds) {
      assertTrue(comparison.pitchCoveragePercent >= 90f, "Too many source pitch windows have no generated tone: $comparison")
      assertTrue(comparison.pitchMatchPercent >= 75f, "Too many local pitch windows differ from the recording: $comparison")
      assertTrue(
        comparison.pitchMatchedVolumeMatchPercent >= 60f,
        "Too many pitch-matched amplitude windows differ from the recording: $comparison",
      )
      assertTrue(comparison.longestPitchGapMs <= 275, "The rendered tune has an excessively long pitch gap: $comparison")
    }
  }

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

  private fun <T> longestCommonSubsequenceActualIndices(
    expected: List<T>,
    actual: List<T>,
  ): List<Int> {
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
    val matches = mutableListOf<Int>()
    var expectedIndex = 0
    var actualIndex = 0
    while (expectedIndex < expected.size && actualIndex < actual.size) {
      if (
        expected[expectedIndex] == actual[actualIndex] &&
        lengths[expectedIndex][actualIndex] == lengths[expectedIndex + 1][actualIndex + 1] + 1
      ) {
        matches.add(actualIndex++)
        expectedIndex++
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
  ): List<PitchWindow> {
    if (samples.size < frameSize) return emptyList()
    val detector = YinPitchDetector()
    val windows = mutableListOf<PitchWindow>()
    val lastStart = samples.size - frameSize
    for (startSample in 0..lastStart step hopSize) {
      val frame = samples.copyOfRange(startSample, startSample + frameSize)
      val result = detector.detectPitch(frame, sampleRate)
      val pitch = if (result.confidence >= 0.35f) result.pitch else null
      windows.add(PitchWindow(startSample, pitch, rootMeanSquare(frame)))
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

  private inner class FrameRecordingPitchDetector : PitchDetector {
    private val delegate = YinPitchDetector()
    val frames = mutableListOf<PitchFrameEvidence>()
    private var frameIndex = 0

    override fun detectPitch(
      samples: FloatArray,
      sampleRate: Int,
    ): PitchDetector.PitchResult = detectPitch(samples, sampleRate, 80f, 2500f)

    override fun detectPitch(
      samples: FloatArray,
      sampleRate: Int,
      minFrequencyHz: Float,
      maxFrequencyHz: Float,
    ): PitchDetector.PitchResult {
      val result = delegate.detectPitch(samples, sampleRate, minFrequencyHz, maxFrequencyHz)
      val hopSize = 512
      val shortRms =
        sqrt((0 until hopSize).sumOf { index -> (samples[index] * samples[index]).toDouble() } / hopSize).toFloat()
      frames.add(
        PitchFrameEvidence(
          startSample = frameIndex * hopSize,
          frameSize = samples.size,
          pitch = result.pitch,
          confidence = result.confidence,
          shortRms = shortRms,
          frameRms = rootMeanSquare(samples),
        ),
      )
      frameIndex++
      return result
    }

    override fun reset() {
      delegate.reset()
      frames.clear()
      frameIndex = 0
    }
  }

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
}
