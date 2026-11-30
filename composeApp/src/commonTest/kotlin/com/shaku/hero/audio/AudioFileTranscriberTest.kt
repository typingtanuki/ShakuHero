package com.shaku.hero.audio

import com.shaku.hero.data.AudioChannelSelection
import com.shaku.hero.data.AudioFileReader
import com.shaku.hero.data.AudioStreamInfo
import com.shaku.hero.data.MeriLevel
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiPitchDatabase
import com.shaku.hero.data.ShakuhachiPitchWithRegister
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AudioFileTranscriberTest {
  @Test
  fun simplifiesGeneratedNotationButRetainsMeasuredAcousticPitch() {
    val sampleRate = 8_000
    val source = listOf(ShakuhachiNote.TSU_M, ShakuhachiNote.RE_M, ShakuhachiNote.CHI_M, ShakuhachiNote.RI_M)
    val pitches = ShakuhachiPitchDatabase.getPitchesWithRegister(ShakuhachiLength.L_1_8)
    val frequencies =
      source.map { note ->
        pitches.first { pitch -> pitch.note == note && pitch.register == ShakuhachiRegister.OTSU }.frequency
      }
    val samples =
      FloatArray(sampleRate * source.size) { index ->
        (0.5 * sin(2.0 * PI * frequencies[index / sampleRate] * (index % sampleRate) / sampleRate)).toFloat()
      }
    val transcription =
      emptyTranscriber().transcribeSamples(
        audioSamples = samples,
        sampleRate = sampleRate,
        preferredLength = ShakuhachiLength.L_1_8,
        bpmOverride = 80,
        lengthSelectionMode = TranscriptionLengthMode.KNOWN_LENGTH,
      )

    assertEquals(
      listOf(ShakuhachiNote.TSU, ShakuhachiNote.RE, ShakuhachiNote.CHI, ShakuhachiNote.RI),
      transcription.notes.filter { note -> note.note != ShakuhachiNote.REST }.map { note -> note.note },
      "Mapped=${transcription.notes}; untransposed=${transcription.untransposedNotes}; " +
        "estimates=${transcription.notePitchEstimates}; shift=${transcription.notationTranspositionSemitones}",
    )
    assertEquals(1, transcription.notationTranspositionSemitones)
    assertEquals(source, transcription.untransposedNotes.filter { note -> note.note != ShakuhachiNote.REST }.map { note -> note.note })
    val estimates = transcription.notePitchEstimates.filterNotNull()
    assertEquals(source.size, estimates.size)
    frequencies.indices.forEach { index ->
      assertTrue(abs(estimates[index].medianFrequencyHz - frequencies[index]) < 2f)
    }
    assertEquals(ShakuhachiLength.L_1_8, transcription.length)
    assertTrue(transcription.notes.sumOf { note -> note.measuredDurationMs ?: 0L } in 3_800L..4_000L)
  }

  @Test
  fun keepsRawSourceTempoEstimateSeparateFromAnnotationBpmOverride() {
    val sampleRate = 8000
    val expectedBpm = 180
    val beatSamples = sampleRate * 60 / expectedBpm
    val pulseSamples = sampleRate / 10
    val samples =
      FloatArray(sampleRate * 8) { index ->
        val beatIndex = index / beatSamples
        if (index % beatSamples < pulseSamples) {
          val amplitude = if (beatIndex % 4 == 0) 0.8 else 0.3
          amplitude * sin(2.0 * PI * 440.0 * index / sampleRate)
        } else {
          0.0
        }.toFloat()
      }
    val tempoEstimate = assertNotNull(TempoDetector.detect(samples, sampleRate))
    val transcriber =
      AudioFileTranscriber(
        object : AudioFileReader {
          override fun streamAudioFile(
            path: String,
            onInfo: (AudioStreamInfo) -> Unit,
            onSamples: (FloatArray) -> Unit,
            channelSelection: AudioChannelSelection,
          ) {
            onInfo(AudioStreamInfo(sampleRate, channels = 1, durationMs = samples.size * 1000L / sampleRate))
            onSamples(samples)
          }
        },
      )
    val transcription =
      transcriber.transcribeSamples(
        audioSamples = samples,
        sampleRate = sampleRate,
        preferredLength = ShakuhachiLength.L_1_8,
        bpmOverride = 80,
        includeSourceTempoEstimate = true,
      )
    val rawTempoError = abs(tempoEstimate.bpm - expectedBpm)
    val usedTempoError = abs(transcription.bpm - 80)
    val halfOrDoubleTime =
      abs(tempoEstimate.bpm - expectedBpm / 2) <= 3 || abs(tempoEstimate.bpm - expectedBpm * 2) <= 3

    println(
      "Beat-annotated transcription tempo: expected=$expectedBpm BPM, raw=${tempoEstimate.bpm} BPM " +
        "(error=$rawTempoError BPM, confidence=${"%.3f".format(tempoEstimate.confidence)}), " +
        "used=${transcription.bpm} BPM (override=80, error=$usedTempoError BPM), halfOrDouble=$halfOrDoubleTime",
    )
    assertTrue(rawTempoError <= 3, "Raw tempo error was $rawTempoError BPM.")
    assertTrue(tempoEstimate.confidence >= 0.2f)
    assertEquals(80, transcription.bpm)
    assertEquals(tempoEstimate, transcription.sourceTempoEstimate)
    assertTrue(!halfOrDoubleTime, "Raw tempo should not be classified at half or double the annotated beat.")
  }

  @Test
  fun fileTranscriptionRecordsItsExplicitPreparationProfileAndSourceClock() {
    val sampleRate = 8_000
    val sourceSamples = FloatArray(sampleRate)
    var selectedChannelSelection: AudioChannelSelection? = null
    val reader =
      object : AudioFileReader {
        override fun streamAudioFile(
          path: String,
          onInfo: (AudioStreamInfo) -> Unit,
          onSamples: (FloatArray) -> Unit,
          channelSelection: AudioChannelSelection,
        ) {
          selectedChannelSelection = channelSelection
          onInfo(AudioStreamInfo(sampleRate, channels = 1, durationMs = 1_000L, frameCount = sourceSamples.size.toLong()))
          onSamples(sourceSamples)
        }
      }
    val transcription =
      AudioFileTranscriber(reader, AudioPreparationProfile.ANNOTATION_V1, AudioChannelSelection.LEFT)
        .transcribe(
          filePath = "quiet-source.wav",
          preferredLength = ShakuhachiLength.L_1_8,
          bpmOverride = 80,
          lengthSelectionMode = TranscriptionLengthMode.KNOWN_LENGTH,
        )
    val report = assertNotNull(transcription.audioPreparationReport)

    assertEquals(AudioPreparationProfile.ANNOTATION_V1, report.profile)
    assertEquals(sourceSamples.size.toLong(), report.sourceSampleCount)
    assertEquals(sampleRate, report.sourceSampleRate)
    assertEquals(sourceSamples.size, report.analysisSampleCount)
    assertEquals(sampleRate, report.analysisSampleRate)
    assertEquals(AudioChannelSelection.LEFT, selectedChannelSelection)
    assertEquals(AudioChannelSelection.LEFT, transcription.audioChannelSelection)
  }

  @Test
  fun mergesInteriorDetectorGapsIntoPreviousPitchAndKeepsBoundaryRests() {
    val transcriber =
      AudioFileTranscriber(
        object : AudioFileReader {
          override fun streamAudioFile(
            path: String,
            onInfo: (AudioStreamInfo) -> Unit,
            onSamples: (FloatArray) -> Unit,
            channelSelection: AudioChannelSelection,
          ) = Unit
        },
      )
    val notes =
      listOf(
        note(ShakuhachiNote.REST, 1, 100L),
        note(ShakuhachiNote.RO, 2, 500L),
        note(ShakuhachiNote.REST, 1, 150L),
        note(ShakuhachiNote.RE, 3, 750L),
        note(ShakuhachiNote.REST, 1, 100L),
      )

    assertEquals(
      listOf(
        note(ShakuhachiNote.REST, 1, 100L),
        note(ShakuhachiNote.RO, 3, 650L),
        note(ShakuhachiNote.RE, 3, 750L),
        note(ShakuhachiNote.REST, 1, 100L),
      ),
      transcriber.mergeInternalRestGaps(notes),
    )
  }

  @Test
  fun preservesLeadingRecordingSilenceForAnnotationTimeline() {
    val sampleRate = 44_100
    val length = ShakuhachiLength.L_1_8
    val pitch =
      ShakuhachiPitchDatabase.getPitchesWithRegister(length).first { candidate ->
        candidate.note == ShakuhachiNote.RO && candidate.register == ShakuhachiRegister.OTSU
      }
    val samples = FloatArray(sampleRate / 5) + vibratoSignal(pitch.frequency, sampleRate, 1_200, 0.0, 5.0, 0, 0)

    val transcription = transcribeSamples(samples, sampleRate, length, durationMs = 1_400L)

    assertTrue(
      transcription.leadingSilenceMs in 150L..250L,
      "Expected roughly 200ms of leading silence, got ${transcription.leadingSilenceMs}ms.",
    )
    assertTrue(transcription.notes.first().note != ShakuhachiNote.REST)
  }

  @Test
  fun breathLikeAndBackgroundNoiseDoNotBecomePitchEvents() {
    val sampleRate = 8_000
    val random = Random(73)
    val noise =
      FloatArray(sampleRate) { index ->
        val breathEnvelope = 0.5 + 0.5 * abs(sin(2.0 * PI * 2.0 * index / sampleRate))
        (random.nextFloat() * 2.0f - 1.0f) * (0.08 * breathEnvelope).toFloat()
      }
    val transcription = transcribeSamples(noise, sampleRate, ShakuhachiLength.L_1_8, durationMs = 1_000L)

    assertTrue(
      transcription.notes.none { note -> note.note != ShakuhachiNote.REST },
      "Unvoiced breath-like noise became pitches: ${transcription.notes}",
    )
  }

  @Test
  fun suppressesVeryQuietShortPitchBetweenRestsButRetainsTheClearPitch() {
    val events =
      listOf(
        note(ShakuhachiNote.RO, duration = 4, measuredDurationMs = 1_000L),
        note(ShakuhachiNote.REST, duration = 1, measuredDurationMs = 200L),
        note(ShakuhachiNote.RI_DM, duration = 1, measuredDurationMs = 291L),
        note(ShakuhachiNote.REST, duration = 1, measuredDurationMs = 200L),
        note(ShakuhachiNote.RO, duration = 4, measuredDurationMs = 1_000L),
      )
    val quietPitchRms = floatArrayOf(0.2f, 0f, 0.001f, 0f, 0.2f)
    val clearPitchRms = floatArrayOf(0.2f, 0f, 0.05f, 0f, 0.2f)

    val quietResult = removeQuietPitchedIslandsBetweenRests(events, quietPitchRms, msPer16th = 250.0)
    val clearResult = removeQuietPitchedIslandsBetweenRests(events, clearPitchRms, msPer16th = 250.0)

    assertEquals(
      listOf(ShakuhachiNote.RO, ShakuhachiNote.REST, ShakuhachiNote.RO),
      quietResult.map { event -> event.note },
    )
    assertEquals(3, quietResult[1].noteDuration)
    assertEquals(691L, quietResult[1].measuredDurationMs)
    assertEquals(events, clearResult)
  }

  @Test
  fun retainsPitchedNoteWithAttackAndExponentialDecay() {
    val sampleRate = 8_000
    val length = ShakuhachiLength.L_1_8
    val pitch =
      ShakuhachiPitchDatabase
        .getPitchesWithRegister(length)
        .first { candidate -> candidate.note == ShakuhachiNote.RO && candidate.register == ShakuhachiRegister.OTSU }
    val samples =
      FloatArray(sampleRate) { index ->
        val timeSeconds = index.toDouble() / sampleRate
        val attack = (timeSeconds / 0.08).coerceAtMost(1.0)
        val decay = kotlin.math.exp(-timeSeconds / 4.0)
        (0.5 * attack * decay * sin(2.0 * PI * pitch.frequency * timeSeconds)).toFloat()
      }
    val transcription = transcribeSamples(samples, sampleRate, length, durationMs = 1_000L)

    assertTrue(
      transcription.notes.any { note -> note.note == pitch.note && note.register == pitch.register },
      "A pitched attack-and-decay signal was suppressed: ${transcription.notes}",
    )
    assertNotNull(transcription.notes.first { note -> note.note == pitch.note }.transcriptionConfidence)
  }

  @Test
  fun reportsSupportedPitchScoreAndCoverageAcrossAllActiveFrames() {
    val sampleRate = 8_000
    val length = ShakuhachiLength.L_1_8
    val target =
      ShakuhachiPitchDatabase.getPitchesWithRegister(length).first { pitch ->
        pitch.note == ShakuhachiNote.RO && pitch.register == ShakuhachiRegister.OTSU
      }
    val noiseRandom = Random(41)
    val activeNoise = FloatArray(sampleRate * 700 / 1_000) { (noiseRandom.nextFloat() * 2f - 1f) * 0.1f }
    val samples = vibratoSignal(target.frequency, sampleRate, 300, 0.0, 5.0, 0, 0) + activeNoise

    val transcription =
      transcribeSamples(
        samples,
        sampleRate,
        length,
        durationMs = 1_000L,
        lengthSelectionMode = TranscriptionLengthMode.KNOWN_LENGTH,
      )

    assertTrue(transcription.notes.any { note -> note.note == target.note })
    assertTrue(
      transcription.meanSupportedCandidateScore < 0.8f,
      "Unmatched active frames did not reduce the mean supported-candidate score: ${transcription.meanSupportedCandidateScore}",
    )
    assertTrue(
      transcription.supportedPitchFrameCoverage in 0f..<0.8f,
      "Expected coverage below one because the recording includes active unsupported frames: ${transcription.supportedPitchFrameCoverage}",
    )
  }

  @Test
  fun keepsSustainedVibratoOnOnePitchWithStrongHarmonics() {
    val sampleRate = 44_100
    val length = ShakuhachiLength.L_1_8
    val target =
      ShakuhachiPitchDatabase.getPitchesWithRegister(length).first { pitch ->
        pitch.note == ShakuhachiNote.RO && pitch.register == ShakuhachiRegister.OTSU
      }
    val samples =
      vibratoSignal(
        target.frequency,
        sampleRate,
        2_000,
        depthCents = 90.0,
        vibratoHz = 5.0,
        leadInMs = 500,
        leadOutMs = 500,
      )
    val transcription = transcribeSamples(samples, sampleRate, length, durationMs = 3_000L)
    val pitchedNotes = transcription.notes.filter { note -> note.note != ShakuhachiNote.REST }

    assertEquals(
      1,
      pitchedNotes.size,
      "A sustained vibrato tone should remain one event at length ${transcription.length}: ${transcription.notes}",
    )
    assertEquals(target.note, pitchedNotes.single().note)
    assertEquals(target.register, pitchedNotes.single().register)
    assertTrue(
      kotlin.math.abs((pitchedNotes.single().measuredDurationMs ?: 0L) - 3_000L) <= 150L,
      "Sustained note duration drifted: ${pitchedNotes.single()}",
    )

    val rawPitchContour =
      transcription.pitchContour.mapNotNull { point ->
        point.frequencyHz.takeIf { point.timeMs in 500.0..<2_500.0 }
      }
    assertTrue(rawPitchContour.size > 100, "Expected pYIN frame-center F0 samples across the sustained note.")
    assertTrue(
      rawPitchContour.maxOf { frequency -> frequency } > rawPitchContour.minOf { frequency -> frequency } * 1.01f,
      "The stored F0 contour lost the generated vibrato variation.",
    )
    for (index in 1 until transcription.pitchContour.size) {
      assertTrue(
        transcription.pitchContour[index].timeMs > transcription.pitchContour[index - 1].timeMs,
        "Pitch-contour timestamps must follow source-frame order.",
      )
    }
  }

  @Test
  fun retainsFundamentalAcrossMelodyWithDominantSecondHarmonic() {
    val sampleRate = 44_100
    val samplesPerNote = sampleRate * 600 / 1_000
    val targetNotes =
      listOf(
        ShakuhachiNote.RO,
        ShakuhachiNote.TSU,
        ShakuhachiNote.RE,
        ShakuhachiNote.CHI,
        ShakuhachiNote.RI,
        ShakuhachiNote.HI,
      )
    val pitches = ShakuhachiPitchDatabase.getPitchesWithRegister(ShakuhachiLength.L_1_8)
    val fundamentalAmplitudes = listOf(0.04, 0.025, 0.06, 0.035, 0.02, 0.05)
    val samples = FloatArray(samplesPerNote * targetNotes.size)
    var phase = 0.0

    for (segment in targetNotes.indices) {
      val frequency =
        pitches
          .first { pitch ->
            pitch.note == targetNotes[segment] && pitch.register == ShakuhachiRegister.OTSU
          }.frequency
      for (sample in 0 until samplesPerNote) {
        phase += 2.0 * PI * frequency / sampleRate
        samples[segment * samplesPerNote + sample] =
          (
            fundamentalAmplitudes[segment] * sin(phase) +
              sin(2.0 * phase) +
              0.3 * sin(3.0 * phase) +
              0.1 * sin(4.0 * phase)
          ).toFloat()
      }
    }

    val transcription =
      transcribeSamples(
        samples,
        sampleRate,
        ShakuhachiLength.L_1_8,
        durationMs = 3_600L,
        lengthSelectionMode = TranscriptionLengthMode.KNOWN_LENGTH,
      )

    val segmentMedianFrequencies =
      targetNotes.indices.map { segment ->
        val frequencies =
          transcription.pitchContour
            .filter { point -> point.timeMs in (segment * 600.0 + 200.0)..(segment * 600.0 + 400.0) }
            .mapNotNull { point -> point.frequencyHz }
            .sorted()
        frequencies.getOrNull(frequencies.size / 2)
      }

    assertEquals(
      targetNotes,
      transcription.untransposedNotes
        .filter { note -> note.note != ShakuhachiNote.REST }
        .map { note -> note.note },
      "Dominant second harmonics changed the measured pitch sequence: " +
        "${transcription.notes}; segment median F0=$segmentMedianFrequencies",
    )
    assertTrue(
      transcription.untransposedNotes
        .filter { note -> note.note != ShakuhachiNote.REST }
        .all { note -> note.register == ShakuhachiRegister.OTSU },
      "Dominant second harmonics caused an octave error: ${transcription.notes}",
    )
  }

  @Test
  fun preservesRealPitchChangesWithoutVibrato() {
    val sampleRate = 44_100
    val length = ShakuhachiLength.L_1_8
    val pitches = ShakuhachiPitchDatabase.getPitchesWithRegister(length)
    val firstPitch = pitches.first { pitch -> pitch.note == ShakuhachiNote.RO && pitch.register == ShakuhachiRegister.OTSU }
    val secondPitch = pitches.first { pitch -> pitch.note == ShakuhachiNote.CHI && pitch.register == ShakuhachiRegister.OTSU }
    val firstSamples = vibratoSignal(firstPitch.frequency, sampleRate, 600, 0.0, 5.0, 0, 0)
    val secondSamples = vibratoSignal(secondPitch.frequency, sampleRate, 600, 0.0, 5.0, 0, 0)
    val transcription =
      transcribeSamples(firstSamples + secondSamples, sampleRate, length, durationMs = 1_200L)

    assertEquals(
      listOf(firstPitch.note, secondPitch.note),
      transcription.notes.filter { note -> note.note != ShakuhachiNote.REST }.map { note -> note.note },
      "Real pitch transition changed under vibrato stabilization: ${transcription.notes}",
    )
  }

  @Test
  fun preservesPitchChangeTimingAcrossSampleRates() {
    val length = ShakuhachiLength.L_1_8
    val pitches = ShakuhachiPitchDatabase.getPitchesWithRegister(length)
    val firstPitch = pitches.first { pitch -> pitch.note == ShakuhachiNote.RO && pitch.register == ShakuhachiRegister.OTSU }
    val secondPitch = pitches.first { pitch -> pitch.note == ShakuhachiNote.TSU && pitch.register == ShakuhachiRegister.OTSU }
    for (sampleRate in listOf(8_000, 44_100, 48_000, 96_000)) {
      val samples =
        vibratoSignal(firstPitch.frequency, sampleRate, 600, 0.0, 5.0, 0, 0) +
          vibratoSignal(secondPitch.frequency, sampleRate, 600, 0.0, 5.0, 0, 0)
      val transcription =
        transcribeSamples(
          samples,
          sampleRate,
          length,
          durationMs = 1_200L,
          lengthSelectionMode = TranscriptionLengthMode.KNOWN_LENGTH,
        )
      val pitchedNotes = transcription.notes.filter { note -> note.note != ShakuhachiNote.REST }

      assertEquals(
        listOf(firstPitch.note, secondPitch.note),
        pitchedNotes.map { note -> note.note },
        "Pitch transitions changed at $sampleRate Hz: ${transcription.notes}",
      )
      assertTrue(
        abs((pitchedNotes.first().measuredDurationMs ?: 0L) - 600L) <= 100L,
        "Pitch transition timing changed at $sampleRate Hz: ${pitchedNotes.first()}",
      )
    }
  }

  @Test
  fun preservesInteriorSilenceByDefaultAndExposesAggressiveCleanup() {
    val sampleRate = 44_100
    val length = ShakuhachiLength.L_1_8
    val pitches = ShakuhachiPitchDatabase.getPitchesWithRegister(length)
    val firstPitch = pitches.first { pitch -> pitch.note == ShakuhachiNote.RO && pitch.register == ShakuhachiRegister.OTSU }
    val secondPitch = pitches.first { pitch -> pitch.note == ShakuhachiNote.CHI && pitch.register == ShakuhachiRegister.OTSU }
    val samples =
      vibratoSignal(firstPitch.frequency, sampleRate, 600, 0.0, 5.0, 0, 0) +
        FloatArray(sampleRate * 200 / 1_000) +
        vibratoSignal(secondPitch.frequency, sampleRate, 600, 0.0, 5.0, 0, 0)

    val preserved = transcribeSamples(samples, sampleRate, length, durationMs = 1_400L)
    val aggressivelyCleaned =
      transcribeSamples(
        samples,
        sampleRate,
        length,
        durationMs = 1_400L,
        cleanupMode = TranscriptionCleanupMode.AGGRESSIVE,
      )

    assertTrue(
      preserved.notes.any { note -> note.note == ShakuhachiNote.REST },
      "Default transcription removed the interior rest: ${preserved.notes}",
    )
    assertTrue(
      aggressivelyCleaned.notes.none { note -> note.note == ShakuhachiNote.REST },
      "Explicit aggressive cleanup should merge the short interior rest: ${aggressivelyCleaned.notes}",
    )
    assertTrue(preserved.notes.any { note -> note.transcriptionConfidence != null })
  }

  @Test
  fun retainsSupportedPassingPitchAfterRestNearDominantRo() {
    val sampleRate = 44_100
    val length = ShakuhachiLength.L_1_8
    val pitches = ShakuhachiPitchDatabase.getPitchesWithRegister(length)
    val ro =
      pitches.first { pitch ->
        pitch.note == ShakuhachiNote.RO && pitch.register == ShakuhachiRegister.OTSU
      }
    val passingPitch =
      pitches.first { pitch ->
        pitch.note == ShakuhachiNote.RO_M && pitch.register == ShakuhachiRegister.OTSU
      }
    val samples =
      vibratoSignal(ro.frequency, sampleRate, 1_200, 0.0, 5.0, 0, 0) +
        FloatArray(sampleRate * 800 / 1_000) +
        vibratoSignal(ro.frequency, sampleRate, 500, 0.0, 5.0, 0, 0) +
        vibratoSignal(passingPitch.frequency, sampleRate, 400, 0.0, 5.0, 0, 0) +
        vibratoSignal(ro.frequency, sampleRate, 3_000, 0.0, 5.0, 0, 0)
    val transcription =
      transcribeSamples(
        samples,
        sampleRate,
        length,
        durationMs = 5_900L,
        lengthSelectionMode = TranscriptionLengthMode.KNOWN_LENGTH,
      )
    assertTrue(
      transcription.untransposedNotes.any { note -> note.note == ShakuhachiNote.REST },
      "Expected a REST separating the contextual pitch phrase.",
    )

    val passingIndex =
      transcription.notePitchEstimates.indexOfFirst { estimate ->
        estimate?.pitchTableAlternatives?.any { alternative ->
          alternative.note == passingPitch.note && alternative.register == passingPitch.register
        } == true
      }
    assertTrue(passingIndex >= 0, "Expected a measured estimate for the RO_M passing pitch.")
    val passingEstimate = assertNotNull(transcription.notePitchEstimates[passingIndex])
    assertTrue(abs(passingEstimate.medianFrequencyHz - passingPitch.frequency) < 3f)
    assertFalse(
      passingEstimate.pitchTableAlternatives.any { alternative -> alternative.note == ro.note && alternative.register == ro.register },
      "The passing pitch must not support the dominant RO identity.",
    )
    val passingCentsFromRo =
      abs(
        1_200.0 *
          ln(passingEstimate.medianFrequencyHz.toDouble() / ro.frequency.toDouble()) /
          ln(2.0),
      )
    assertTrue(passingCentsFromRo <= 250.0)
    val events = transcription.untransposedNotes
    val restIndex = events.indexOfFirst { note -> note.note == ShakuhachiNote.REST }
    assertTrue(restIndex > 0 && restIndex < passingIndex, "The REST must precede the tested post-rest phrase.")
    assertEquals(ShakuhachiNote.RO, events[restIndex - 1].note)
    assertEquals(ShakuhachiNote.RO, events[restIndex + 1].note)
    assertTrue((events[restIndex - 1].measuredDurationMs ?: 0L) >= 1_000L)
    assertTrue(
      events
        .drop(restIndex + 1)
        .filter { note -> note.note == ShakuhachiNote.RO }
        .sumOf { note -> note.measuredDurationMs ?: 0L } >= 2_000L,
      "The post-rest phrase must be dominated by a sustained RO.",
    )
    assertEquals(ShakuhachiNote.RO, events[passingIndex - 1].note)
    assertEquals(passingPitch.note, events[passingIndex].note)
    assertEquals(passingPitch.register, events[passingIndex].register)
    assertTrue((events[passingIndex].measuredDurationMs ?: 0L) < 700L)
    assertEquals(ShakuhachiNote.RO, events[passingIndex + 1].note)
  }

  @Test
  fun keepsSupportedPostRestBendWithinOneSustainedRoEvent() {
    val sampleRate = 44_100
    val length = ShakuhachiLength.L_1_8
    val ro =
      ShakuhachiPitchDatabase
        .getPitchesWithRegister(length)
        .first { pitch ->
          pitch.note == ShakuhachiNote.RO && pitch.register == ShakuhachiRegister.OTSU
        }
    var phase = 0.0
    val bendSamples =
      FloatArray(sampleRate * 3) { sampleIndex ->
        val elapsedMs = sampleIndex * 1_000.0 / sampleRate
        val bendCents = 22.5 * (1.0 - sin(PI / 2.0 + PI * elapsedMs / 3_000.0))
        val frequency = ro.frequency * 2.0.pow(bendCents / 1_200.0)
        phase += 2.0 * PI * frequency / sampleRate
        (
          0.2 * sin(phase) +
            0.75 * sin(2.0 * phase) +
            0.4 * sin(3.0 * phase) +
            0.15 * sin(4.0 * phase)
        ).toFloat()
      }
    val samples =
      vibratoSignal(ro.frequency, sampleRate, 1_200, 0.0, 5.0, 0, 0) +
        FloatArray(sampleRate * 800 / 1_000) +
        bendSamples
    val transcription =
      transcribeSamples(
        samples,
        sampleRate,
        length,
        durationMs = 5_000L,
        lengthSelectionMode = TranscriptionLengthMode.KNOWN_LENGTH,
      )
    val restIndex = transcription.untransposedNotes.indexOfFirst { note -> note.note == ShakuhachiNote.REST }
    assertTrue(restIndex > 0, "Expected an explicit REST before the bent note.")
    assertEquals(ShakuhachiNote.RO, transcription.untransposedNotes[restIndex - 1].note)
    assertEquals(ShakuhachiNote.RO, transcription.untransposedNotes[restIndex + 1].note)
    val pitchedNotes =
      transcription.untransposedNotes.filter { note ->
        note.note != ShakuhachiNote.REST && note.note != ShakuhachiNote.PHRASE_END
      }

    assertTrue(
      pitchedNotes.all { note -> note.note == ShakuhachiNote.RO },
      "The supported post-rest bend changed pitch identity: ${transcription.untransposedNotes}",
    )
    val postRestPitchedNotes =
      transcription.untransposedNotes.drop(restIndex + 1).filter { note ->
        note.note != ShakuhachiNote.REST && note.note != ShakuhachiNote.PHRASE_END
      }
    val sustainedBendEvents =
      postRestPitchedNotes.filter { note -> (note.measuredDurationMs ?: 0L) >= 2_800L }
    assertEquals(1, sustainedBendEvents.size, "The supported bend should contain one sustained note.")
    assertEquals(ShakuhachiNote.RO, sustainedBendEvents.single().note)
    assertTrue(sustainedBendEvents.single().measuredDurationMs in 2_800L..3_100L)
    val bendIndex = transcription.untransposedNotes.indexOfLast { note -> note.note == ShakuhachiNote.RO }
    assertTrue(restIndex < bendIndex, "The REST must precede the bent event.")
    val bendEstimate = assertNotNull(transcription.notePitchEstimates[bendIndex])
    assertTrue(
      bendEstimate.pitchTableAlternatives.any { alternative -> alternative.note == ShakuhachiNote.RO },
      "The held pitch should remain a supported contextual alternative.",
    )
    val bendContour =
      transcription.pitchContour
        .filter { point ->
          point.timeMs in 2_000.0..5_000.0 &&
            point.frequencyHz != null &&
            point.periodicityEvidence > 0.1f
        }.mapNotNull { point -> point.frequencyHz }
    assertTrue(bendContour.isNotEmpty(), "Expected supported F0 evidence through the bend.")
    assertTrue(bendContour.min() <= ro.frequency * 1.005f)
    assertTrue(bendContour.max() > ro.frequency * 1.01f)
  }

  @Test
  fun listsOnlyLowConfidencePitchEventsForReview() {
    val notes =
      listOf(
        note(ShakuhachiNote.RO, 4, 500L).copy(transcriptionConfidence = 0.8f),
        note(ShakuhachiNote.REST, 1, 100L).copy(transcriptionConfidence = 0.1f),
        note(ShakuhachiNote.RE, 2, 250L).copy(transcriptionConfidence = 0.2f),
        note(ShakuhachiNote.CHI, 4, 500L).copy(transcriptionConfidence = 0.5f),
        note(ShakuhachiNote.RI, 4, 500L),
      )

    assertEquals(listOf(3), uncertainTranscriptionNoteNumbers(notes))
  }

  @Test
  fun disablingVolumeDynamicsKeepsAudioNotesFreeOfVolumeMarkers() {
    val sampleRate = 44_100
    val pitch =
      ShakuhachiPitchDatabase
        .getPitchesWithRegister(ShakuhachiLength.L_1_8)
        .first { candidate -> candidate.note == ShakuhachiNote.RO && candidate.register == ShakuhachiRegister.OTSU }
    val samples = vibratoSignal(pitch.frequency, sampleRate, 1_200, 0.0, 5.0, 0, 0)
    samples.indices.forEach { index -> samples[index] *= 1f - 0.75f * index / samples.size }
    val transcription =
      transcribeSamples(
        samples,
        sampleRate,
        ShakuhachiLength.L_1_8,
        durationMs = 1_200L,
        disableVolumeDynamics = true,
      )

    assertTrue(transcription.notes.any { note -> note.note != ShakuhachiNote.REST })
    assertTrue(transcription.notes.all { note -> note.volume == 1f && note.volumeFadeCount == 0 && note.volumeCrescendoCount == 0 })
  }

  @Test
  fun preservesAcousticPitchAndReportsPitchTableIdentityAmbiguity() {
    val sampleRate = 44_100
    val pitches = ShakuhachiPitchDatabase.getPitchesWithRegister(ShakuhachiLength.L_1_8)
    var firstPitch: ShakuhachiPitchWithRegister? = null
    var secondPitch: ShakuhachiPitchWithRegister? = null
    for (index in pitches.indices) {
      for (candidateIndex in index + 1 until pitches.size) {
        val first = pitches[index]
        val second = pitches[candidateIndex]
        val cents = abs(1_200.0 * ln(first.frequency.toDouble() / second.frequency.toDouble()) / 0.6931471805599453)
        if (cents <= 0.01 && (first.note != second.note || first.register != second.register)) {
          firstPitch = first
          secondPitch = second
          break
        }
      }
      if (firstPitch != null) break
    }
    val first = assertNotNull(firstPitch, "Expected a pitch-table collision to exercise ambiguous identity.")
    val second = assertNotNull(secondPitch)
    val frequencyHz = (first.frequency + second.frequency) / 2f
    val transcription =
      transcribeSamples(
        samples = vibratoSignal(frequencyHz, sampleRate, 1_200, 0.0, 5.0, 0, 0),
        sampleRate = sampleRate,
        preferredLength = ShakuhachiLength.L_1_8,
        durationMs = 1_200L,
        lengthSelectionMode = TranscriptionLengthMode.KNOWN_LENGTH,
      )

    val estimate = assertNotNull(transcription.notePitchEstimates.firstOrNull { candidate -> candidate != null })
    assertTrue(abs(estimate.medianFrequencyHz - frequencyHz) < 1f)
    assertTrue(
      estimate.pitchTableAlternatives.any { candidate -> candidate.note == first.note && candidate.register == first.register },
    )
    assertTrue(
      estimate.pitchTableAlternatives.any { candidate -> candidate.note == second.note && candidate.register == second.register },
    )
    assertTrue(estimate.pitchTableAlternatives.size > 1)
  }

  @Test
  fun knownLengthSelectionTakesPrecedenceOverAutomaticPitchFit() {
    val sampleRate = 44_100
    val sourceLength = ShakuhachiLength.L_1_8
    val sourcePitch =
      ShakuhachiPitchDatabase
        .getPitchesWithRegister(sourceLength)
        .first { pitch -> pitch.note == ShakuhachiNote.RO && pitch.register == ShakuhachiRegister.OTSU }
    val knownLength = ShakuhachiLength.L_2_4
    val samples = vibratoSignal(sourcePitch.frequency, sampleRate, 1_200, 0.0, 5.0, 0, 0)

    val transcription =
      emptyTranscriber().transcribeSamples(
        audioSamples = samples,
        sampleRate = sampleRate,
        preferredLength = knownLength,
        bpmOverride = 80,
        lengthSelectionMode = TranscriptionLengthMode.KNOWN_LENGTH,
      )

    assertEquals(knownLength, transcription.length)
    assertFalse(transcription.lengthIsAmbiguous)
    assertEquals(knownLength, transcription.lengthCandidates.single().length)
  }

  @Test
  fun lengthSelectionUsesMeriPitchesAndSupportedCandidatesAboveRecoveryFloor() {
    val pitchSets =
      ShakuhachiLength.allLengths.map { length ->
        length to ShakuhachiPitchDatabase.getPitchesWithRegister(length)
      }
    val target =
      pitchSets
        .asSequence()
        .flatMap { entry ->
          entry.second
            .asSequence()
            .filter { pitch -> pitch.note.meriLevel != MeriLevel.NONE }
            .map { pitch -> entry.first to pitch }
        }.firstOrNull { candidate ->
          pitchSets.count { entry ->
            entry.second.any { pitch ->
              kotlin.math.abs(
                1_200.0 * kotlin.math.ln(candidate.second.frequency / pitch.frequency) / kotlin.math.ln(2.0),
              ) <= 80.0
            }
          } == 1
        } ?: error("Expected a meri pitch to uniquely identify a shakuhachi length")
    val frames =
      List(8) { index ->
        PyinPitchDetector.FrameResult(
          startSample = index * 512,
          candidates =
            listOf(
              PyinPitchDetector.Candidate(target.second.frequency, 0.2f),
              PyinPitchDetector.Candidate(null, 0.8f),
            ),
          selected = PyinPitchDetector.Candidate(null, 0.8f),
          signalRms = 0.1f,
        )
      }

    assertEquals(
      target.first,
      AudioFileTranscriber(
        object : AudioFileReader {
          override fun streamAudioFile(
            path: String,
            onInfo: (AudioStreamInfo) -> Unit,
            onSamples: (FloatArray) -> Unit,
            channelSelection: AudioChannelSelection,
          ) = Unit
        },
      ).chooseLength(
        frames,
        preferredLength = ShakuhachiLength.allLengths.first { it != target.first },
      ),
    )

    val preferredLength = ShakuhachiLength.allLengths.first { it != target.first }
    val quietFrames =
      frames.map { frame ->
        val candidate = PyinPitchDetector.Candidate(target.second.frequency, 0.2f)
        frame.copy(candidates = listOf(candidate), selected = candidate, signalRms = 0.0005f)
      }
    assertEquals(
      preferredLength,
      AudioFileTranscriber(
        object : AudioFileReader {
          override fun streamAudioFile(
            path: String,
            onInfo: (AudioStreamInfo) -> Unit,
            onSamples: (FloatArray) -> Unit,
            channelSelection: AudioChannelSelection,
          ) = Unit
        },
      ).chooseLength(
        quietFrames,
        preferredLength = preferredLength,
        minimumRecoveryRms = 0.001f,
      ),
    )
  }

  @Test
  fun automaticLengthSelectionRetainsUnidentifiableLengthsAsAmbiguous() {
    val transcription =
      emptyTranscriber().transcribeSamples(
        audioSamples = FloatArray(8_000),
        sampleRate = 8_000,
        preferredLength = ShakuhachiLength.L_1_8,
        bpmOverride = 80,
        lengthSelectionMode = TranscriptionLengthMode.AUTOMATIC,
      )

    assertTrue(transcription.lengthIsAmbiguous)
    assertEquals(ShakuhachiLength.allLengths.toSet(), transcription.lengthCandidates.map { candidate -> candidate.length }.toSet())
    assertNull(transcription.recordingTuning)
    assertTrue(transcription.lengthCandidates.all { candidate -> candidate.recordingTuning == null })
  }

  @Test
  fun estimatesStableNonMeriTuningAcrossLengthsAndOffsets() {
    val transcriber = emptyTranscriber()
    val notes =
      listOf(
        ShakuhachiNote.RO,
        ShakuhachiNote.TSU,
        ShakuhachiNote.RE,
        ShakuhachiNote.CHI,
        ShakuhachiNote.RI,
        ShakuhachiNote.HI,
      )

    ShakuhachiLength.allLengths.forEach { length ->
      listOf(-35.0, 35.0).forEach { offsetCents ->
        val frames = tuningFrames(length, notes, offsetCents)
        val estimate = assertNotNull(transcriber.estimateRecordingTuning(frames, length))
        assertEquals(offsetCents, estimate.offsetCents.toDouble(), 2.0)
        assertEquals(notes.size, estimate.stableNonMeriPitchCount)
      }
    }
  }

  @Test
  fun estimatesTuningFromEndToEndPureToneSamplesAcrossModerateOffsets() {
    val length = ShakuhachiLength.L_1_8
    val notes =
      listOf(
        ShakuhachiNote.RO,
        ShakuhachiNote.TSU,
        ShakuhachiNote.RE,
        ShakuhachiNote.CHI,
        ShakuhachiNote.RI,
        ShakuhachiNote.HI,
      )
    val sampleRate = 48_000
    val samplesPerNote = sampleRate / 2

    listOf(-35.0, 35.0).forEach { offsetCents ->
      val samples = FloatArray(samplesPerNote * notes.size)
      var sampleIndex = 0
      notes.forEach { note ->
        val pitch =
          ShakuhachiPitchDatabase.getPitchesWithRegister(length).first { candidate ->
            candidate.note == note && candidate.register == ShakuhachiRegister.OTSU
          }
        val frequency = pitch.frequency * 2.0.pow(offsetCents / 1_200.0)
        var phase = 0.0
        repeat(samplesPerNote) {
          phase += 2.0 * PI * frequency / sampleRate
          samples[sampleIndex++] = (0.8 * sin(phase)).toFloat()
        }
      }

      val transcription =
        transcribeSamples(
          samples,
          sampleRate,
          length,
          durationMs = samples.size * 1_000L / sampleRate,
          lengthSelectionMode = TranscriptionLengthMode.KNOWN_LENGTH,
        )
      val estimate = assertNotNull(transcription.recordingTuning)
      assertEquals(offsetCents, estimate.offsetCents.toDouble(), 8.0)
      assertEquals(notes.size, estimate.stableNonMeriPitchCount)
    }
  }

  @Test
  fun refusesTuningEstimateWithoutEnoughStableNotesOrOutsideSafeRange() {
    val transcriber = emptyTranscriber()
    val length = ShakuhachiLength.L_1_8
    val notes = listOf(ShakuhachiNote.RO, ShakuhachiNote.TSU, ShakuhachiNote.RE)

    assertNull(
      transcriber.estimateRecordingTuning(
        tuningFrames(length, notes.take(2), 20.0),
        length,
      ),
    )
    assertNull(
      transcriber.estimateRecordingTuning(
        tuningFrames(length, notes, 55.0),
        length,
      ),
    )
    val conflictingNotes =
      listOf(
        ShakuhachiNote.RO,
        ShakuhachiNote.TSU,
        ShakuhachiNote.RE,
        ShakuhachiNote.CHI,
        ShakuhachiNote.RI,
        ShakuhachiNote.HI,
      )
    val conflictingOffsets =
      conflictingNotes.take(3).flatMap { note -> tuningFrames(length, listOf(note), -35.0) } +
        conflictingNotes.drop(3).flatMap { note -> tuningFrames(length, listOf(note), 35.0) }
    assertNull(transcriber.estimateRecordingTuning(conflictingOffsets, length))

    val supportedOffsets =
      conflictingNotes.take(4).flatMap { note -> tuningFrames(length, listOf(note), 30.0) } +
        conflictingNotes.drop(4).flatMap { note -> tuningFrames(length, listOf(note), -35.0) }
    val consensusEstimate = assertNotNull(transcriber.estimateRecordingTuning(supportedOffsets, length))
    assertEquals(30.0, consensusEstimate.offsetCents.toDouble(), 2.0)
    assertEquals(4, consensusEstimate.stableNonMeriPitchCount)
  }

  @Test
  fun keepsMeriIdentitySeparateFromStableRecordingTuning() {
    val sampleRate = 8_000
    val length = ShakuhachiLength.allLengths.first { it.name == "L_1_8" }
    val offsetCents = 30.0
    val notes =
      listOf(
        ShakuhachiNote.RO,
        ShakuhachiNote.RO_M,
        ShakuhachiNote.TSU,
        ShakuhachiNote.RE,
        ShakuhachiNote.CHI,
        ShakuhachiNote.RI,
      )
    val samples =
      notes
        .flatMap { note ->
          val pitch =
            ShakuhachiPitchDatabase.getPitchesWithRegister(length).first { pitch ->
              pitch.note == note && pitch.register == ShakuhachiRegister.OTSU
            }
          vibratoSignal(
            baseFrequency = (pitch.frequency * 2.0.pow(offsetCents / 1_200.0)).toFloat(),
            sampleRate = sampleRate,
            durationMs = 600,
            depthCents = 0.0,
            vibratoHz = 5.0,
            leadInMs = 0,
            leadOutMs = 0,
          ).asList()
        }.toFloatArray()

    val result =
      transcribeSamples(
        samples = samples,
        sampleRate = sampleRate,
        preferredLength = length,
        durationMs = notes.size * 600L,
        lengthSelectionMode = TranscriptionLengthMode.KNOWN_LENGTH,
      )

    assertEquals(length, result.length)
    assertEquals(notes, result.notes.map { it.note })
    assertEquals(30.0, assertNotNull(result.recordingTuning).offsetCents.toDouble(), 8.0)
  }

  @Test
  fun clearsSupportedPitchBelowRecoveryRmsFloor() {
    val supportedPitches =
      ShakuhachiPitchDatabase.getPitchesWithRegister(ShakuhachiLength.allLengths.first())
    val selected = PyinPitchDetector.Candidate(supportedPitches.first().frequency, 0.9f)
    val frames =
      listOf(
        PyinPitchDetector.FrameResult(
          startSample = 0,
          candidates = listOf(selected),
          selected = selected,
          signalRms = 0.00025f,
        ),
      )
    val transcriber =
      AudioFileTranscriber(
        object : AudioFileReader {
          override fun streamAudioFile(
            path: String,
            onInfo: (AudioStreamInfo) -> Unit,
            onSamples: (FloatArray) -> Unit,
            channelSelection: AudioChannelSelection,
          ) = Unit
        },
      )

    transcriber.restoreSupportedCandidates(
      frames,
      supportedPitches,
      minimumRecoveryRms = 0.001f,
      sampleRate = 44_100,
    )

    assertEquals(null, frames.single().selected.pitchHz)
  }

  @Test
  fun doesNotRestorePitchWhenOnlyTheAbsolutePriorSupportsIt() {
    val supportedPitches = ShakuhachiPitchDatabase.getPitchesWithRegister(ShakuhachiLength.L_1_8)
    val pitch = supportedPitches.first().frequency
    val weakCandidate = PyinPitchDetector.Candidate(pitch, 0.9f, periodicityEvidence = 0.01f)
    val unvoiced = PyinPitchDetector.Candidate(null, 0.1f)
    val frame = PyinPitchDetector.FrameResult(0, listOf(weakCandidate, unvoiced), unvoiced, 0.02f)
    val transcriber =
      AudioFileTranscriber(
        object : AudioFileReader {
          override fun streamAudioFile(
            path: String,
            onInfo: (AudioStreamInfo) -> Unit,
            onSamples: (FloatArray) -> Unit,
            channelSelection: AudioChannelSelection,
          ) = Unit
        },
      )

    transcriber.restoreSupportedCandidates(listOf(frame), supportedPitches, minimumRecoveryRms = 0.001f, sampleRate = 44_100)

    assertEquals(null, frame.selected.pitchHz)
  }

  @Test
  fun stableAbsolutePriorDoesNotTurnBackgroundIntoNotes() {
    val pitches = ShakuhachiPitchDatabase.getPitchesWithRegister(ShakuhachiLength.L_1_8)
    val prior = PyinPitchDetector.Candidate(pitches.first().frequency, 0.01f, periodicityEvidence = 0f)
    val unvoiced = PyinPitchDetector.Candidate(null, 0.99f)
    val frames =
      List(100) { index ->
        PyinPitchDetector.FrameResult(index * 512, listOf(prior, unvoiced), unvoiced, 0.02f)
      }

    emptyTranscriber().restoreSupportedCandidates(frames, pitches, minimumRecoveryRms = 0.001f, sampleRate = 44_100)

    assertTrue(frames.all { frame -> frame.selected.pitchHz == null })
  }

  @Test
  fun audibleUnvoicedGapsAreNotFilledFromDistantPitchAnchors() {
    val pitches = ShakuhachiPitchDatabase.getPitchesWithRegister(ShakuhachiLength.L_1_8)
    val voiced = PyinPitchDetector.Candidate(pitches.first().frequency, 0.9f)
    val unvoiced = PyinPitchDetector.Candidate(null, 0.99f)
    listOf(8_000, 48_000).forEach { sampleRate ->
      val hop = sampleRate / 100
      val frames =
        List(52) { index ->
          val anchor = index == 0 || index == 51
          PyinPitchDetector.FrameResult(
            index * hop,
            if (anchor) listOf(voiced) else listOf(unvoiced),
            if (anchor) voiced else unvoiced,
            0.02f,
          )
        }
      emptyTranscriber().restoreSupportedCandidates(frames, pitches, minimumRecoveryRms = 0.001f, sampleRate = sampleRate)
      assertTrue(frames.subList(1, 51).all { frame -> frame.selected.pitchHz == null })
      assertEquals(voiced, frames.first().selected)
      assertEquals(voiced, frames.last().selected)
    }
  }

  @Test
  fun preservesBriefWeakPitchBendsWithoutManufacturingConfidence() {
    val pitches = ShakuhachiPitchDatabase.getPitchesWithRegister(ShakuhachiLength.L_1_8)
    val frequency = pitches.first().frequency
    val left = PyinPitchDetector.Candidate(frequency, 0.2f, periodicityEvidence = 0.2f)
    val right = PyinPitchDetector.Candidate((frequency * 2.0.pow(1.5 / 12.0)).toFloat(), 0.2f, periodicityEvidence = 0.2f)
    val unvoiced = PyinPitchDetector.Candidate(null, 0.99f)
    val frames =
      List(17) { index ->
        val selected =
          when (index) {
            0 -> left
            16 -> right
            else -> unvoiced
          }
        PyinPitchDetector.FrameResult(index * 480, listOf(selected), selected, 0.02f)
      }
    emptyTranscriber().restoreSupportedCandidates(frames, pitches, minimumRecoveryRms = 0.001f, sampleRate = 48_000)
    assertTrue(frames.subList(1, 16).all { frame -> frame.selected.pitchHz != null })
    assertTrue(frames.subList(1, 16).all { frame -> frame.selected.probability == 0f && frame.selected.periodicityEvidence == 0f })
    assertEquals(left, frames.first().selected)
    assertEquals(right, frames.last().selected)
  }

  @Test
  fun shortInferredTransitionsKeepUncertaintyAndRejectUnrelatedPriors() {
    val pitches = ShakuhachiPitchDatabase.getPitchesWithRegister(ShakuhachiLength.L_1_8)
    val voiced = PyinPitchDetector.Candidate(pitches.first().frequency, 0.9f)
    val prior = PyinPitchDetector.Candidate(voiced.pitchHz, 0.01f, periodicityEvidence = 0f)
    val unvoiced = PyinPitchDetector.Candidate(null, 0.99f)

    fun gap(candidate: PyinPitchDetector.Candidate?): List<PyinPitchDetector.FrameResult> {
      val frames =
        List(5) { index ->
          val anchor = index == 0 || index == 4
          PyinPitchDetector.FrameResult(
            index * 480,
            if (anchor) listOf(voiced) else listOfNotNull(candidate, unvoiced),
            if (anchor) voiced else unvoiced,
            0.02f,
          )
        }
      emptyTranscriber().restoreSupportedCandidates(frames, pitches, minimumRecoveryRms = 0.001f, sampleRate = 48_000)
      return frames
    }

    val inferred = gap(null).subList(1, 4)
    assertTrue(inferred.all { frame -> frame.selected.pitchHz == voiced.pitchHz })
    assertTrue(inferred.all { frame -> frame.selected.probability == 0f && frame.selected.periodicityEvidence == 0f })
    assertTrue(gap(prior).all { frame -> frame.selected.pitchHz == voiced.pitchHz })
    val frequency = assertNotNull(voiced.pitchHz)
    val other = pitches.first { pitch -> abs(pitch.frequency - frequency) > frequency * 0.2f }
    val unrelated = PyinPitchDetector.Candidate(other.frequency, 0.01f, periodicityEvidence = 0f)
    assertTrue(gap(unrelated).subList(1, 4).all { frame -> frame.selected.pitchHz == voiced.pitchHz })
  }

  @Test
  fun restoresWeakCandidatesOnlyWhenTheirPitchIsTemporallyStable() {
    val supportedPitches = ShakuhachiPitchDatabase.getPitchesWithRegister(ShakuhachiLength.L_1_8)
    val pitch = supportedPitches.first().frequency
    val weakCandidate = PyinPitchDetector.Candidate(pitch, 0.2f, periodicityEvidence = 0.2f)
    val unvoiced = PyinPitchDetector.Candidate(null, 0.1f)
    val otherPitch = supportedPitches.first { candidate -> abs(candidate.frequency - pitch) > pitch * 0.2f }.frequency
    val strongerPrior = PyinPitchDetector.Candidate(otherPitch, 0.7f, periodicityEvidence = 0f)
    val frames =
      List(4) { index ->
        PyinPitchDetector.FrameResult(
          startSample = index * 512,
          candidates = listOf(strongerPrior, weakCandidate, unvoiced),
          selected = unvoiced,
          signalRms = 0.02f,
        )
      }
    val transcriber =
      AudioFileTranscriber(
        object : AudioFileReader {
          override fun streamAudioFile(
            path: String,
            onInfo: (AudioStreamInfo) -> Unit,
            onSamples: (FloatArray) -> Unit,
            channelSelection: AudioChannelSelection,
          ) = Unit
        },
      )

    transcriber.restoreSupportedCandidates(frames, supportedPitches, minimumRecoveryRms = 0.001f, sampleRate = 44_100)

    assertEquals(List(4) { pitch }, frames.map { frame -> frame.selected.pitchHz })
  }

  @Test
  fun restoresQuietPitchAcrossBriefStableGapsButPreservesLongRests() {
    val length = ShakuhachiLength.allLengths.first()
    val supportedPitches = ShakuhachiPitchDatabase.getPitchesWithRegister(length)
    val pitch = supportedPitches.first().frequency
    val voiced = PyinPitchDetector.Candidate(pitch, 0.8f)
    val unvoiced = PyinPitchDetector.Candidate(null, 0.2f)
    val transcriber =
      AudioFileTranscriber(
        object : AudioFileReader {
          override fun streamAudioFile(
            path: String,
            onInfo: (AudioStreamInfo) -> Unit,
            onSamples: (FloatArray) -> Unit,
            channelSelection: AudioChannelSelection,
          ) = Unit
        },
      )

    fun recoverGap(
      gapFrames: Int,
      gapPitchHz: Float = pitch,
    ): List<PyinPitchDetector.FrameResult> {
      val frames =
        List(gapFrames + 2) { index ->
          val inQuietGap = index in 1..gapFrames
          val gapCandidate = PyinPitchDetector.Candidate(gapPitchHz, 0.8f)
          val selected = if (inQuietGap) unvoiced else voiced
          PyinPitchDetector.FrameResult(
            startSample = index * 512,
            candidates = if (inQuietGap) listOf(gapCandidate, unvoiced) else listOf(voiced, unvoiced),
            selected = selected,
            signalRms = if (inQuietGap) 0.0005f else 0.02f,
          )
        }
      transcriber.restoreSupportedCandidates(
        frames,
        supportedPitches,
        minimumRecoveryRms = 0.001f,
        sampleRate = 44_100,
      )
      return frames
    }

    val shortGap = recoverGap(gapFrames = 3)
    assertEquals(List(5) { pitch }, shortGap.map { frame -> frame.selected.pitchHz })

    val differentPitch =
      supportedPitches.first { candidate -> abs(candidate.frequency - pitch) > pitch * 0.1f }.frequency
    val shortWrongPitchGap = recoverGap(gapFrames = 3, gapPitchHz = differentPitch)
    assertTrue(shortWrongPitchGap.subList(1, shortWrongPitchGap.lastIndex).all { frame -> frame.selected.pitchHz == null })

    val longGap = recoverGap(gapFrames = 10)
    assertTrue(longGap.subList(1, longGap.lastIndex).all { frame -> frame.selected.pitchHz == null })
  }

  @Test
  fun adaptiveRecoveryThresholdIgnoresSilenceAndTracksNoiseFloor() {
    val quietFrames =
      List(100) { index ->
        val candidate = PyinPitchDetector.Candidate(null, 1f)
        val signalRms = if (index < 10) 0.0005f else 0.02f
        PyinPitchDetector.FrameResult(index * 512, listOf(candidate), candidate, signalRms)
      }
    val rainyFrames =
      List(100) { index ->
        val candidate = PyinPitchDetector.Candidate(null, 1f)
        val signalRms = if (index < 10) 0.009f else 0.05f
        PyinPitchDetector.FrameResult(index * 512, listOf(candidate), candidate, signalRms)
      }
    val silentFrames =
      List(100) { index ->
        val candidate = PyinPitchDetector.Candidate(null, 1f)
        val signalRms = if (index < 20) 0f else 0.009f
        PyinPitchDetector.FrameResult(index * 512, listOf(candidate), candidate, signalRms)
      }

    assertEquals(0.001f, estimateRecoveryRmsThreshold(quietFrames), 0.00001f)
    assertEquals(0.0054f, estimateRecoveryRmsThreshold(rainyFrames), 0.00001f)
    assertEquals(0.0054f, estimateRecoveryRmsThreshold(silentFrames), 0.00001f)
  }

  private fun tuningFrames(
    length: ShakuhachiLength,
    notes: List<ShakuhachiNote>,
    offsetCents: Double,
  ): List<PyinPitchDetector.FrameResult> {
    val pitches = ShakuhachiPitchDatabase.getPitchesWithRegister(length)
    val nonMeriPitches =
      notes.map { note ->
        pitches.first { pitch -> pitch.note == note && pitch.register == ShakuhachiRegister.OTSU }
      }
    val meriPitch =
      pitches.first { pitch ->
        pitch.note == ShakuhachiNote.RO_M && pitch.register == ShakuhachiRegister.OTSU
      }
    var frameIndex = 0

    return (nonMeriPitches + meriPitch).flatMap { pitch ->
      val shiftedFrequency = (pitch.frequency * 2.0.pow(offsetCents / 1_200.0)).toFloat()
      List(8) {
        val candidate = PyinPitchDetector.Candidate(shiftedFrequency, 0.9f)
        PyinPitchDetector.FrameResult(
          startSample = frameIndex++ * 512,
          candidates = listOf(candidate),
          selected = candidate,
          signalRms = 0.1f,
        )
      }
    }
  }

  private fun emptyTranscriber() =
    AudioFileTranscriber(
      object : AudioFileReader {
        override fun streamAudioFile(
          path: String,
          onInfo: (AudioStreamInfo) -> Unit,
          onSamples: (FloatArray) -> Unit,
          channelSelection: AudioChannelSelection,
        ) = Unit
      },
    )

  private fun vibratoSignal(
    baseFrequency: Float,
    sampleRate: Int,
    durationMs: Int,
    depthCents: Double,
    vibratoHz: Double,
    leadInMs: Int,
    leadOutMs: Int,
  ): FloatArray {
    val vibratoDurationSeconds = durationMs / 1_000.0
    val leadInSeconds = leadInMs / 1_000.0
    val sampleCount = sampleRate * (durationMs + leadInMs + leadOutMs) / 1_000
    val samples = FloatArray(sampleCount)
    var phase = 0.0
    for (index in samples.indices) {
      val time = index.toDouble() / sampleRate
      val vibratoTime = time - leadInSeconds
      val modulation =
        if (vibratoTime in 0.0..<vibratoDurationSeconds) {
          depthCents * sin(2.0 * PI * vibratoHz * vibratoTime)
        } else {
          0.0
        }
      val frequency = baseFrequency * 2.0.pow(modulation / 1_200.0)
      phase += 2.0 * PI * frequency / sampleRate
      samples[index] =
        (
          0.2 * sin(phase) +
            0.75 * sin(2.0 * phase) +
            0.4 * sin(3.0 * phase) +
            0.15 * sin(4.0 * phase)
        ).toFloat()
    }
    return samples
  }

  private fun transcribeSamples(
    samples: FloatArray,
    sampleRate: Int,
    preferredLength: ShakuhachiLength,
    durationMs: Long,
    disableVolumeDynamics: Boolean = false,
    cleanupMode: TranscriptionCleanupMode = TranscriptionCleanupMode.PRESERVE_EVENTS,
    lengthSelectionMode: TranscriptionLengthMode = TranscriptionLengthMode.AUTOMATIC,
  ): AudioTranscription =
    AudioFileTranscriber(
      object : AudioFileReader {
        override fun streamAudioFile(
          path: String,
          onInfo: (AudioStreamInfo) -> Unit,
          onSamples: (FloatArray) -> Unit,
          channelSelection: AudioChannelSelection,
        ) {
          onInfo(AudioStreamInfo(sampleRate, channels = 1, durationMs = durationMs))
          onSamples(samples)
        }
      },
    ).transcribe(
      "memory.wav",
      preferredLength,
      bpmOverride = 80,
      disableVolumeDynamics = disableVolumeDynamics,
      cleanupMode = cleanupMode,
      lengthSelectionMode = lengthSelectionMode,
    )

  private fun note(
    note: ShakuhachiNote,
    duration: Int,
    measuredDurationMs: Long,
  ) = ShakuhachiNoteWithRegister(
    note = note,
    register = ShakuhachiRegister.OTSU,
    noteDuration = duration,
    measuredDurationMs = measuredDurationMs,
  )
}
