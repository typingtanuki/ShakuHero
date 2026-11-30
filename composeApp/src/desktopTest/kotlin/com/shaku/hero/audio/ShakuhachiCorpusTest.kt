package com.shaku.hero.audio

import com.shaku.hero.data.AudioStreamInfo
import com.shaku.hero.data.JvmAudioFileReader
import com.shaku.hero.data.JvmMidiResourceReader
import com.shaku.hero.data.MidiParser
import com.shaku.hero.data.MidiShakuConverter
import com.shaku.hero.data.NoteFrequencyConverter
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiPitchDatabase
import com.shaku.hero.data.ShakuhachiPitchWithRegister
import com.shaku.hero.data.SongNotationParser
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import java.io.File
import javax.sound.sampled.AudioSystem
import kotlin.math.abs
import kotlin.math.ln
import kotlin.test.Test
import kotlin.test.assertTrue

class ShakuhachiCorpusTest {
  private val clips =
    listOf(
      "Ro.wav",
      "RoKari.wav",
      "Tsu.wav",
      "TsuChuMeri.wav",
      "TsuNoMeri.wav",
      "HaChuMeri.wav",
      "HaNoMeri.wav",
    )

  @Test
  fun compareSoundModelHarmonicsWithSustainedRecordings() {
    val frameSize = 4096
    for (fileName in listOf("Ro.wav", "Tsu.wav")) {
      val recording = readRecording(fileName)
      val frequency = referenceFrequencies.getValue(fileName)
      val start = recording.sampleRate / 5
      val reference = recording.samples.copyOfRange(start, start + frameSize)
      val model = ShakuhachiSoundModel(recording.sampleRate.toFloat())
      val rendered = FloatArray(frameSize) { model.nextSample(frequency, 0.8f, 0.5f) }
      val referenceRatios = harmonicRatios(reference, recording.sampleRate, frequency)
      val renderedRatios = harmonicRatios(rendered, recording.sampleRate, frequency)

      assertTrue(referenceRatios.all { it.isFinite() } && renderedRatios.all { it.isFinite() })
      assertTrue(kotlin.math.abs(referenceRatios[2] - renderedRatios[2]) > 0.3f)
      println("$fileName normalized harmonics H1..H5: recording=$referenceRatios prototype=$renderedRatios")
    }
  }

  @Test
  fun allRecordingsRunThroughBothDetectorsAtFullAndShortLengths() {
    for (fileName in clips) {
      val recording = readRecording(fileName)
      val fullYin = analyzeYin(recording.samples, recording.sampleRate)
      assertTrue(fullYin.isNotEmpty(), "$fileName: YIN found no pitch in the full recording")
      val measuredMedian = median(fullYin)
      val target = referenceFrequencies[fileName] ?: measuredMedian
      if (fileName in referenceFrequencies) {
        assertTrue(
          centsDifference(measuredMedian, target) < 100f,
          "$fileName: YIN median $measuredMedian Hz differs from reference $target Hz",
        )
      }
      val fullExpectedMatch = detectExpectedThroughout(recording, target)
      assertTrue(fullExpectedMatch, "$fileName: expected-note detector did not match $target Hz in the recording")

      val shortResults = mutableListOf<String>()
      for (limit in shortSampleLimits) {
        val shortSamples = loudestWindow(recording.samples, minOf(limit, recording.samples.size))
        val yinResult = YinPitchDetector().detectPitch(shortSamples, recording.sampleRate)
        val shortGoertzel =
          GoertzelNoteDetector(
            windowMs = (shortSamples.size * 1000 / recording.sampleRate).coerceAtLeast(1),
          )
        val expected = shortGoertzel.detectExpectedNote(shortSamples, recording.sampleRate, target, 0.5f)
        assertTrue(expected.isExpected, "$fileName: expected-note detector failed with $limit samples")
        shortResults.add(
          "$limit samples: YIN=${yinResult.pitch?.let { "%.1f Hz".format(it) } ?: "none"}, " +
            "Goertzel=${expected.isExpected}",
        )
      }

      println(
        "$fileName: YIN median=${median(fullYin)} Hz; Goertzel target=$target Hz matched=$fullExpectedMatch; " +
          shortResults.joinToString(),
      )
    }
  }

  @Test
  fun compareKojoRecordingTranscriptionWithMidiReference() {
    val midiParser = MidiParser(JvmMidiResourceReader())
    val midiData = midiParser.parseMidiFile("Kojo No Tsuki.mid")
    val referenceTrack = midiData.tracks.firstOrNull { it.instrumentName == "Shakuhachi" }
    assertTrue(referenceTrack != null, "Kojo no Tsuki MIDI has no Shakuhachi track")
    println(
      "Kojo MIDI tracks: " +
        midiData.tracks.joinToString { track ->
          "${track.name}/${track.instrumentName} (${track.notes.size} notes, " +
            "MIDI ${track.notes.minOfOrNull { it.midiNumber }}..${track.notes.maxOfOrNull { it.midiNumber }})"
        },
    )

    val samples = mutableListOf<Float>()
    var sampleRate = 0
    JvmAudioFileReader().streamAudioFile(
      "../media/kojo_no_tsuki.mp3",
      onInfo = { info: AudioStreamInfo -> sampleRate = info.sampleRate },
      onSamples = { samples.addAll(it.toList()) },
    )
    val recording = samples.toFloatArray()
    val referenceNotes = referenceTrack.notes.sortedBy { it.startTimeMs }
    val midiSpanMs =
      referenceNotes.maxOf { note ->
        note.startTimeMs + note.durationMs
      }
    println(
      "Kojo tempo proxy: MIDI=${referenceTrack.tempoBPM} BPM, audio=${TempoDetector.detect(recording, sampleRate)}; " +
        "audio duration=${recording.size * 1000.0 / sampleRate} ms, MIDI span=$midiSpanMs ms",
    )
    for (length in listOf(ShakuhachiLength.L_1_7, ShakuhachiLength.L_1_8, ShakuhachiLength.L_1_9)) {
      // Compare with the MIDI-derived score using cleanup; normal transcription preserves detected events.
      val transcription =
        FluteTranscriptionEngine(
          preserveBriefPitchExcursions = false,
          filterPlayerArticulations = true,
        ).transcribe(
          recording,
          sampleRate,
          FluteTranscriptionEngine.TranscriptionConfig(length, bpm = 80),
        )
      assertTrue(transcription.isNotEmpty(), "No notes detected from Kojo no Tsuki recording at $length")
      val standardPitches = ShakuhachiPitchDatabase.getPitchesWithRegister(length)
      val midiMappings =
        referenceNotes.mapNotNull { note ->
          val midiFrequency = NoteFrequencyConverter.midiPositionToFrequency(note.midiNumber + note.pitchBend.toDouble())
          ShakuhachiPitchDatabase.findClosestPitchWithRegister(midiFrequency, length)?.let { midiFrequency to it }
        }
      val mappedMidiNotes =
        midiMappings.map { mapping ->
          ShakuhachiNoteWithRegister(
            note = mapping.second.pitch.note,
            register = mapping.second.pitch.register,
            noteDuration = 4,
          )
        }
      val referencePitches = midiMappings.map { it.second.pitch.frequency }.collapseAdjacentPitches()
      val convertedNotes =
        MidiShakuConverter(midiParser, length)
          .processFile("Kojo No Tsuki.mid")
          .candidates
          .firstOrNull()
          ?.song
          ?.notes
          .orEmpty()
      val convertedPitches =
        convertedNotes
          .mapNotNull { note ->
            standardPitches
              .firstOrNull { it.note == note.note && it.register == note.register }
              ?.frequency
          }.collapseAdjacentPitches()
      val midiConversionScore = pitchSequenceSimilarity(referencePitches, convertedPitches)
      val meanMappingError =
        midiMappings.sumOf { centsDifference(it.first, it.second.pitch.frequency).toDouble() } / midiMappings.size
      val midiNoteMapping =
        referenceNotes
          .map { it.midiNumber }
          .distinct()
          .sorted()
          .joinToString { midiNumber ->
            val midiFrequency = NoteFrequencyConverter.midiNoteToFrequency(midiNumber)
            val pitch = ShakuhachiPitchDatabase.findClosestPitchWithRegister(midiFrequency, length)?.pitch
            "${NoteFrequencyConverter.midiNoteToNote(midiNumber)}→${pitch?.note}/${pitch?.register}"
          }
      val detectedPitches =
        transcription
          .mapNotNull { note ->
            standardPitches.firstOrNull { it.note == note.note && it.register == note.register }?.frequency
          }.collapseAdjacentPitches()
      val audioNoteEvents = transcription.filter { it.note != ShakuhachiNote.REST }
      val midiText = SongNotationParser.toNotationString(mappedMidiNotes, null)
      val audioText = SongNotationParser.toNotationString(audioNoteEvents.map { it.copy(noteDuration = 4) }, null)
      val sequenceMetrics =
        noteSequenceEdits(
          midiMappings.map { it.second.pitch.frequency },
          audioNoteEvents.mapNotNull { note ->
            standardPitches.firstOrNull { it.note == note.note && it.register == note.register }?.frequency
          },
          mappedMidiNotes.map { "${it.note}/${it.register}" },
          audioNoteEvents.map { "${it.note}/${it.register}" },
        )
      val noteEdits = sequenceMetrics.edits
      val missingCount = sequenceMetrics.missing
      val extraCount = sequenceMetrics.extra
      val substitutionCount = sequenceMetrics.substitutions
      val octaveErrorCount = sequenceMetrics.octaveErrors
      val worstMappingIndex =
        midiMappings.indices.maxBy { index ->
          centsDifference(midiMappings[index].first, midiMappings[index].second.pitch.frequency)
        }
      val worstMappingError = centsDifference(midiMappings[worstMappingIndex].first, midiMappings[worstMappingIndex].second.pitch.frequency)
      val worstMidiNote = referenceNotes[worstMappingIndex]
      val audioDurationMs = recording.size * 1000.0 / sampleRate
      val transcriptionDurationMs = transcription.sumOf { it.noteDuration } * (60000.0 / 80.0 / 4.0)
      val medianMidiNoteMs = median(referenceNotes.map { it.durationMs.toFloat() })
      if (length == ShakuhachiLength.L_1_8) {
        val expectedEvents =
          referenceNotes.mapNotNull { note ->
            val frequency = NoteFrequencyConverter.midiPositionToFrequency(note.midiNumber + note.pitchBend.toDouble())
            val mappedPitch =
              ShakuhachiPitchDatabase.findClosestPitchWithRegister(frequency, length)?.pitch
                ?: return@mapNotNull null
            TimedPitchEvent(
              pitch = mappedPitch.frequency,
              startMs = note.startTimeMs.toDouble(),
              endMs = (note.startTimeMs + note.durationMs).toDouble(),
            )
          }
        var audioCursorMs = 0.0
        val actualEvents =
          transcription.mapNotNull { note ->
            val startMs = audioCursorMs
            val durationMs = note.measuredDurationMs?.toDouble() ?: note.noteDuration * (60000.0 / 80.0 / 4.0)
            audioCursorMs += durationMs
            if (note.note == ShakuhachiNote.REST || note.note == ShakuhachiNote.PHRASE_END) {
              null
            } else {
              val pitch = standardPitches.first { it.note == note.note && it.register == note.register }
              TimedPitchEvent(
                pitch = pitch.frequency,
                startMs = startMs,
                endMs = audioCursorMs,
              )
            }
          }
        val expectedTimeScale = audioDurationMs / midiSpanMs
        val actualTimeScale = audioDurationMs / audioCursorMs
        val eventTiming =
          timingTolerantMetrics(
            expectedEvents.map { it.scaleTime(expectedTimeScale) },
            actualEvents.map { it.scaleTime(actualTimeScale) },
            toleranceMs = 500.0,
          )
        println(
          "Kojo full-song timing diagnostic (global span normalization, 500ms tolerance): " +
            "matched=${eventTiming.matched}, within tolerance=${eventTiming.withinTolerance}, " +
            "missed=${eventTiming.missing}, extra=${eventTiming.extra}, substitutions=${eventTiming.substitutions}, " +
            "max onset/offset error=${"%.0f".format(eventTiming.maxOnsetErrorMs)}/" +
            "${"%.0f".format(eventTiming.maxOffsetErrorMs)} ms, " +
            "worst-onset-window=${(eventTiming.worstOnsetActualStartMs - 4_000).coerceAtLeast(0.0).toLong()}.." +
            "${(eventTiming.worstOnsetActualStartMs + 10_000).toLong()}ms",
        )
        // MIDI and recording clocks are not synchronized; Review 15's human event labels gate local timing.
        assertTrue(eventTiming.matched >= 30, "Kojo pitch event matches fell below the provisional baseline")
      }
      val framePitchSummary =
        if (length == ShakuhachiLength.L_1_8) summarizeYinFrames(recording, sampleRate, standardPitches) else null
      println("Kojo $length notation from MIDI: $midiText")
      println("Kojo $length notation from audio: $audioText")
      println("Kojo $length note edits: ${noteEdits.joinToString()}")
      println(
        "Kojo $length diagnostics: MIDI tempo=${referenceTrack.tempoBPM} BPM, " +
          "MIDI events=${referenceNotes.size}, audio events=${audioNoteEvents.size}, " +
          "MIDI/audio span=${"%.1f".format(midiSpanMs / 1000.0)}/${"%.1f".format(audioDurationMs / 1000.0)} s, " +
          "median MIDI note=${"%.0f".format(medianMidiNoteMs)} ms, " +
          "80 BPM quantized transcription span=${"%.1f".format(transcriptionDurationMs / 1000.0)} s, " +
          "collapsed pitch counts=${referencePitches.size}/${detectedPitches.size}, " +
          "event edits missing/extra/substitution=$missingCount/$extraCount/$substitutionCount, " +
          "missed/extra/octave rates=${"%.1f".format(missingCount * 100.0 / referencePitches.size)}/" +
          "${"%.1f".format(extraCount * 100.0 / detectedPitches.size)}/" +
          "${"%.1f".format(octaveErrorCount * 100.0 / detectedPitches.size)}%, " +
          "MIDI pitch-map mean/max=${"%.1f".format(meanMappingError)}/${"%.1f".format(worstMappingError)} cents " +
          "(worst ${NoteFrequencyConverter.midiNoteToNote(worstMidiNote.midiNumber)}), " +
          (framePitchSummary ?: ""),
      )
      val exactPitchScore = pitchSequenceSimilarity(referencePitches, detectedPitches)
      if (length == ShakuhachiLength.L_1_8) {
        assertTrue(
          exactPitchScore >= 0.8f,
          "Kojo L_1_8 pitch sequence fell below its real-recording regression floor: $exactPitchScore",
        )
      }
      val octaveEquivalentScore =
        pitchSequenceSimilarity(referencePitches, detectedPitches, octaveEquivalent = true)
      println(
        "Kojo length=$length: mapped notes=$midiNoteMapping, mean MIDI-to-instrument mapping error=" +
          "${"%.0f".format(meanMappingError)} cents; reference=${referencePitches.size}, " +
          "detected=${detectedPitches.size}, real=${"%.2f".format(exactPitchScore)}, " +
          "MIDI converter=${"%.2f".format(midiConversionScore)}, " +
          "octave-equivalent=${"%.2f".format(octaveEquivalentScore)}",
      )
      if (length == ShakuhachiLength.L_1_8) {
        val tempoSweep =
          listOf(60, 70, 80, 90, 100, 110).map { bpm ->
            val sweepNotes =
              FluteTranscriptionEngine().transcribe(
                recording,
                sampleRate,
                FluteTranscriptionEngine.TranscriptionConfig(length, bpm),
              )
            val sweepPitches =
              sweepNotes
                .mapNotNull { note ->
                  standardPitches.firstOrNull { it.note == note.note && it.register == note.register }?.frequency
                }.collapseAdjacentPitches()
            "$bpm BPM: ${"%.2f".format(pitchSequenceSimilarity(referencePitches, sweepPitches))} " +
              "(${sweepNotes.count { it.note != ShakuhachiNote.REST }} events)"
          }
        println("Kojo L_1_8 BPM sweep: ${tempoSweep.joinToString()}")
      }
    }
  }

  @Test
  fun expectedNoteDetectorRecoversWhenInputChangesFromWrongNoteToTarget() {
    val wrongNote = readRecording("Tsu.wav")
    val targetNote = readRecording("Ro.wav")
    val expectedFrequency = 293.66f
    val yinDetector = YinPitchDetector()
    val yinFrameSize = 2048
    val yinHopSize = 441
    var yinStart = 0
    while (yinStart + yinFrameSize <= wrongNote.samples.size) {
      yinDetector.detectPitch(
        wrongNote.samples.copyOfRange(yinStart, yinStart + yinFrameSize),
        wrongNote.sampleRate,
      )
      yinStart += yinHopSize
    }

    var yinRecovered = false
    yinStart = 0
    while (yinStart + yinFrameSize <= minOf(targetNote.sampleRate / 2, targetNote.samples.size)) {
      val result =
        yinDetector.detectPitch(
          targetNote.samples.copyOfRange(yinStart, yinStart + yinFrameSize),
          targetNote.sampleRate,
        )
      if (result.pitch != null && centsDifference(result.pitch, expectedFrequency) < 100f) {
        yinRecovered = true
        break
      }
      yinStart += yinHopSize
    }
    assertTrue(yinRecovered, "YIN did not recover the target note within 500ms of switching")

    val detector = GoertzelNoteDetector(windowMs = 110, hopMs = 20, useYinGuard = true)
    val inputChunkSize = targetNote.sampleRate / 50

    var start = 0
    while (start + inputChunkSize <= wrongNote.samples.size) {
      detector.detectExpectedNote(
        wrongNote.samples.copyOfRange(start, start + inputChunkSize),
        wrongNote.sampleRate,
        expectedFrequency,
        0.8f,
      )
      start += inputChunkSize
    }

    var acceptedAfterSwitch = false
    start = 0
    val maxSwitchSamples = targetNote.sampleRate / 2
    while (start + inputChunkSize <= minOf(maxSwitchSamples, targetNote.samples.size)) {
      val result =
        detector.detectExpectedNote(
          targetNote.samples.copyOfRange(start, start + inputChunkSize),
          targetNote.sampleRate,
          expectedFrequency,
          0.8f,
        )
      if (result.isExpected) {
        acceptedAfterSwitch = true
        break
      }
      start += inputChunkSize
    }

    assertTrue(acceptedAfterSwitch, "Goertzel did not accept the target note within 500ms of switching")
  }

  private fun readRecording(fileName: String): Recording {
    val file = File("../media/shakuhachi-riley-lee/$fileName")
    assertTrue(file.isFile, "Missing corpus clip: ${file.path}")
    val stream = AudioSystem.getAudioInputStream(file)
    val format = stream.format
    assertTrue(
      format.channels == 1 && format.sampleSizeInBits == 16,
      "Unexpected WAV format: $format",
    )
    val bytes = stream.use { it.readAllBytes() }
    val samples =
      FloatArray(bytes.size / 2) { index ->
        val low = bytes[index * 2].toInt() and 0xff
        val high = bytes[index * 2 + 1].toInt()
        ((high shl 8) or low).toShort() / 32768f
      }
    return Recording(samples, format.sampleRate.toInt())
  }

  private fun harmonicRatios(
    samples: FloatArray,
    sampleRate: Int,
    fundamental: Float,
  ): List<Float> {
    val amplitudes =
      (1..5).map { harmonic ->
        var real = 0.0
        var imaginary = 0.0
        for (index in samples.indices) {
          val window = 0.5 - 0.5 * kotlin.math.cos(2.0 * Math.PI * index / (samples.size - 1))
          val phase = 2.0 * Math.PI * fundamental * harmonic * index / sampleRate
          val sample = samples[index] * window
          real += sample * kotlin.math.cos(phase)
          imaginary -= sample * kotlin.math.sin(phase)
        }
        kotlin.math.sqrt(real * real + imaginary * imaginary)
      }
    return amplitudes.map { (it / amplitudes.first()).toFloat() }
  }

  private fun detectExpectedThroughout(
    recording: Recording,
    expectedFrequency: Float,
  ): Boolean {
    val detector = GoertzelNoteDetector()
    val chunkSize = recording.sampleRate / 50
    var matched = false
    var start = 0
    while (start + chunkSize <= recording.samples.size) {
      val result =
        detector.detectExpectedNote(
          recording.samples.copyOfRange(start, start + chunkSize),
          recording.sampleRate,
          expectedFrequency,
          0.5f,
        )
      matched = matched || result.isExpected
      start += chunkSize
    }
    return matched
  }

  private fun loudestWindow(
    samples: FloatArray,
    windowSize: Int,
  ): FloatArray {
    if (windowSize >= samples.size) return samples.copyOf()
    var bestStart = 0
    var bestEnergy = -1.0
    val hopSize = 64
    var start = 0
    while (start + windowSize <= samples.size) {
      var energy = 0.0
      for (i in start until start + windowSize) energy += samples[i] * samples[i]
      if (energy > bestEnergy) {
        bestEnergy = energy
        bestStart = start
      }
      start += hopSize
    }
    return samples.copyOfRange(bestStart, bestStart + windowSize)
  }

  private fun analyzeYin(
    samples: FloatArray,
    sampleRate: Int,
  ): List<Float> {
    val detector = YinPitchDetector()
    val pitches = mutableListOf<Float>()
    val frameSize = 2048
    val hopSize = 441
    var start = 0
    while (start + frameSize <= samples.size) {
      val result = detector.detectPitch(samples.copyOfRange(start, start + frameSize), sampleRate)
      val pitch = result.pitch
      if (pitch != null && result.confidence >= 0.35f) pitches.add(pitch)
      start += hopSize
    }
    return pitches
  }

  private fun summarizeYinFrames(
    recording: FloatArray,
    sampleRate: Int,
    standardPitches: List<ShakuhachiPitchWithRegister>,
  ): String {
    val detector = YinPitchDetector()
    val frameSize = 2048
    var totalFrames = 0
    var voicedFrames = 0
    var confidentFrames = 0
    val nearestPitchErrors = mutableListOf<Float>()
    var start = 0
    while (start + frameSize <= recording.size) {
      val result = detector.detectPitch(recording.copyOfRange(start, start + frameSize), sampleRate)
      totalFrames++
      val pitch = result.pitch
      if (pitch != null) {
        voicedFrames++
        if (result.confidence >= 0.35f) confidentFrames++
        var nearestError = Float.MAX_VALUE
        for (candidate in standardPitches) {
          nearestError = minOf(nearestError, centsDifference(pitch, candidate.frequency))
        }
        nearestPitchErrors.add(nearestError)
      }
      start += frameSize
    }
    val sortedErrors = nearestPitchErrors.sorted()
    val medianNearestError = if (sortedErrors.isEmpty()) Float.NaN else median(sortedErrors)
    val p90NearestError =
      if (sortedErrors.isEmpty()) {
        Float.NaN
      } else {
        sortedErrors[(sortedErrors.size * 0.9).toInt().coerceAtMost(sortedErrors.lastIndex)]
      }
    val within80Cents = nearestPitchErrors.count { it <= 80f }
    val within80Percent = if (nearestPitchErrors.isEmpty()) 0 else within80Cents * 100 / nearestPitchErrors.size
    return "YIN frames=$totalFrames voiced=$voicedFrames confident=$confidentFrames " +
      "within80c=$within80Percent%, nearest 1.8 pitch median/p90=" +
      "${"%.1f".format(medianNearestError)}/${"%.1f".format(p90NearestError)} cents"
  }

  private fun timingTolerantMetrics(
    expected: List<TimedPitchEvent>,
    actual: List<TimedPitchEvent>,
    toleranceMs: Double,
  ): TimedEventMetrics {
    val costs = Array(expected.size + 1) { DoubleArray(actual.size + 1) }
    val operations = Array(expected.size + 1) { ByteArray(actual.size + 1) }
    for (i in 1..expected.size) {
      costs[i][0] = i.toDouble()
      operations[i][0] = DELETE
    }
    for (j in 1..actual.size) {
      costs[0][j] = j.toDouble()
      operations[0][j] = INSERT
    }

    for (i in 1..expected.size) {
      for (j in 1..actual.size) {
        val expectedEvent = expected[i - 1]
        val actualEvent = actual[j - 1]
        val samePitch = centsDifference(expectedEvent.pitch, actualEvent.pitch) <= 80f
        val onsetErrorMs = abs(expectedEvent.startMs - actualEvent.startMs)
        val offsetErrorMs = abs(expectedEvent.endMs - actualEvent.endMs)
        val timingPenalty =
          if (samePitch) {
            (maxOf(onsetErrorMs, offsetErrorMs) / toleranceMs).coerceAtMost(1.0) * 0.25
          } else {
            0.0
          }
        val matchCost = costs[i - 1][j - 1] + (if (samePitch) 0.0 else 1.0) + timingPenalty
        val deleteCost = costs[i - 1][j] + 1.0
        val insertCost = costs[i][j - 1] + 1.0
        when {
          matchCost <= deleteCost && matchCost <= insertCost -> {
            costs[i][j] = matchCost
            operations[i][j] = MATCH
          }

          deleteCost <= insertCost -> {
            costs[i][j] = deleteCost
            operations[i][j] = DELETE
          }

          else -> {
            costs[i][j] = insertCost
            operations[i][j] = INSERT
          }
        }
      }
    }

    var matched = 0
    var withinTolerance = 0
    var missing = 0
    var extra = 0
    var substitutions = 0
    var maxOnsetErrorMs = 0.0
    var maxOffsetErrorMs = 0.0
    var worstOnsetActualStartMs = 0.0
    var i = expected.size
    var j = actual.size
    while (i > 0 || j > 0) {
      when (operations[i][j]) {
        MATCH -> {
          val expectedEvent = expected[i - 1]
          val actualEvent = actual[j - 1]
          if (centsDifference(expectedEvent.pitch, actualEvent.pitch) <= 80f) {
            matched++
            val onsetErrorMs = abs(expectedEvent.startMs - actualEvent.startMs)
            val offsetErrorMs = abs(expectedEvent.endMs - actualEvent.endMs)
            if (onsetErrorMs <= toleranceMs && offsetErrorMs <= toleranceMs) withinTolerance++
            if (onsetErrorMs > maxOnsetErrorMs) {
              maxOnsetErrorMs = onsetErrorMs
              worstOnsetActualStartMs = actualEvent.startMs
            }
            maxOffsetErrorMs = maxOf(maxOffsetErrorMs, offsetErrorMs)
          } else {
            substitutions++
          }
          i--
          j--
        }

        DELETE -> {
          missing++
          i--
        }

        INSERT -> {
          extra++
          j--
        }

        else -> error("Invalid timed-event alignment at $i,$j")
      }
    }
    return TimedEventMetrics(
      matched = matched,
      withinTolerance = withinTolerance,
      missing = missing,
      extra = extra,
      substitutions = substitutions,
      maxOnsetErrorMs = maxOnsetErrorMs,
      maxOffsetErrorMs = maxOffsetErrorMs,
      worstOnsetActualStartMs = worstOnsetActualStartMs,
    )
  }

  private fun noteSequenceEdits(
    expected: List<Float>,
    actual: List<Float>,
    expectedLabels: List<String>,
    actualLabels: List<String>,
  ): NoteSequenceMetrics {
    val distance = Array(expected.size + 1) { IntArray(actual.size + 1) }
    for (i in 0..expected.size) distance[i][0] = i
    for (j in 0..actual.size) distance[0][j] = j
    for (i in 1..expected.size) {
      for (j in 1..actual.size) {
        val substitution = if (centsDifference(expected[i - 1], actual[j - 1]) <= 80f) 0 else 1
        distance[i][j] =
          minOf(
            distance[i - 1][j] + 1,
            distance[i][j - 1] + 1,
            distance[i - 1][j - 1] + substitution,
          )
      }
    }

    val edits = mutableListOf<String>()
    var missing = 0
    var extra = 0
    var substitutions = 0
    var octaveErrors = 0
    var i = expected.size
    var j = actual.size
    while (i > 0 || j > 0) {
      if (i > 0 && j > 0) {
        val substitution = if (centsDifference(expected[i - 1], actual[j - 1]) <= 80f) 0 else 1
        if (distance[i][j] == distance[i - 1][j - 1] + substitution) {
          if (substitution != 0) {
            edits.add("${expectedLabels[i - 1]} -> ${actualLabels[j - 1]}")
            substitutions++
            val difference = centsDifference(expected[i - 1], actual[j - 1])
            if (difference in 1120f..1280f) octaveErrors++
          }
          i--
          j--
          continue
        }
      }
      if (i > 0 && distance[i][j] == distance[i - 1][j] + 1) {
        edits.add("missing ${expectedLabels[i - 1]}")
        missing++
        i--
      } else {
        edits.add("extra ${actualLabels[j - 1]}")
        extra++
        j--
      }
    }
    return NoteSequenceMetrics(edits.reversed(), missing, extra, substitutions, octaveErrors)
  }

  private fun List<Float>.collapseAdjacentPitches(): List<Float> =
    fold(mutableListOf()) { result, pitch ->
      if (result.lastOrNull() != pitch) result.add(pitch)
      result
    }

  private fun pitchSequenceSimilarity(
    expected: List<Float>,
    actual: List<Float>,
    octaveEquivalent: Boolean = false,
  ): Float {
    var previous = IntArray(actual.size + 1) { it }
    for (expectedIndex in expected.indices) {
      val current = IntArray(actual.size + 1)
      current[0] = expectedIndex + 1
      for (actualIndex in actual.indices) {
        val centsDifference =
          if (octaveEquivalent) {
            centsDifferenceModuloOctave(expected[expectedIndex], actual[actualIndex])
          } else {
            centsDifference(expected[expectedIndex], actual[actualIndex])
          }
        val substitutionCost = if (centsDifference <= 80f) 0 else 1
        current[actualIndex + 1] =
          minOf(
            previous[actualIndex + 1] + 1,
            current[actualIndex] + 1,
            previous[actualIndex] + substitutionCost,
          )
      }
      previous = current
    }
    val maxLength = maxOf(expected.size, actual.size).coerceAtLeast(1)
    return 1f - previous[actual.size].toFloat() / maxLength
  }

  private fun centsDifferenceModuloOctave(
    pitch: Float,
    reference: Float,
  ): Float {
    val cents = centsDifference(pitch, reference) % 1200f
    return minOf(cents, 1200f - cents)
  }

  private fun centsDifference(
    pitch: Float,
    reference: Float,
  ): Float = abs(1200.0 * ln(pitch / reference) / ln(2.0)).toFloat()

  private fun median(values: List<Float>): Float {
    val sorted = values.sorted()
    return sorted[sorted.size / 2]
  }

  private data class TimedPitchEvent(
    val pitch: Float,
    val startMs: Double,
    val endMs: Double,
  ) {
    fun scaleTime(scale: Double) = copy(startMs = startMs * scale, endMs = endMs * scale)
  }

  private data class TimedEventMetrics(
    val matched: Int,
    val withinTolerance: Int,
    val missing: Int,
    val extra: Int,
    val substitutions: Int,
    val maxOnsetErrorMs: Double,
    val maxOffsetErrorMs: Double,
    val worstOnsetActualStartMs: Double,
  )

  private data class NoteSequenceMetrics(
    val edits: List<String>,
    val missing: Int,
    val extra: Int,
    val substitutions: Int,
    val octaveErrors: Int,
  )

  private data class Recording(
    val samples: FloatArray,
    val sampleRate: Int,
  )

  private companion object {
    const val MATCH: Byte = 1
    const val DELETE: Byte = 2
    const val INSERT: Byte = 3
    val shortSampleLimits = listOf(256, 512, 1024, 2048)
    val referenceFrequencies = mapOf("Ro.wav" to 293.66f, "Tsu.wav" to 349.23f)
  }
}
