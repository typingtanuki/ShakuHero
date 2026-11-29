package com.shaku.hero.audio

import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiPitchDatabase
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import java.io.File
import javax.sound.sampled.AudioSystem
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.log2
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertTrue

class ShakuhachiSoundModelTranscriptionTest {
  @Test
  fun renderedSoundModelPitchAndVolumeTracksAzumaRecording() {
    val recording = readRecording(File("../media/test_data/AzumaKomoriuta.wav"))
    val length = ShakuhachiLength.L_1_8
    val bpm = 80
    val referenceNotes =
      FluteTranscriptionEngine().transcribe(
        recording.samples,
        recording.sampleRate,
        FluteTranscriptionEngine.TranscriptionConfig(length, bpm),
      )
    val rendered = renderWithSoundModel(referenceNotes, length, bpm, recording.sampleRate)
    val sourceWindows = pitchWindows(recording.samples, recording.sampleRate)
    val renderedWindows = pitchWindows(rendered, recording.sampleRate)
    val sourceOnset = sourceWindows.indexOfFirst { it.pitch != null }
    val renderedOnset = renderedWindows.indexOfFirst { it.pitch != null }
    assertTrue(sourceOnset >= 0, "No pitched windows in the reference recording")
    assertTrue(renderedOnset >= 0, "No pitched windows in sound-model output")
    val sourceFromOnset = sourceWindows.drop(sourceOnset)
    val renderedFromOnset = renderedWindows.drop(renderedOnset)
    val pairedWindows = minOf(sourceFromOnset.size, renderedFromOnset.size)
    val pitchErrorsCents = mutableListOf<Float>()
    val volumeRatios = mutableListOf<Float>()
    for (index in 0 until pairedWindows) {
      val sourceWindow = sourceFromOnset[index]
      val renderedWindow = renderedFromOnset[index]
      val sourcePitch = sourceWindow.pitch ?: continue
      val renderedPitch = renderedWindow.pitch ?: continue
      pitchErrorsCents.add(centsDifference(sourcePitch, renderedPitch))
      if (renderedWindow.rms > 0f) volumeRatios.add(sourceWindow.rms / renderedWindow.rms)
    }
    val matchedPitches = pitchErrorsCents.count { it <= MAX_PITCH_ERROR_CENTS }
    val pitchMatchPercent = matchedPitches * 100f / pitchErrorsCents.size
    val volumeScale = median(volumeRatios)
    val volumeErrorsDb =
      volumeRatios.map { ratio -> abs(20f * log10(ratio / volumeScale)) }
    val matchedVolumes = volumeErrorsDb.count { it <= MAX_VOLUME_ERROR_DB }
    val volumeMatchPercent = matchedVolumes * 100f / volumeErrorsDb.size

    println(
      "Azuma Komoriuta / ShakuhachiSoundModel acoustic comparison: " +
        "pitchMatching=$matchedPitches/${pitchErrorsCents.size} (${"%.1f".format(pitchMatchPercent)}%, " +
        "medianError=${"%.1f".format(median(pitchErrorsCents))}c); " +
        "volumeMatching=$matchedVolumes/${volumeErrorsDb.size} (${"%.1f".format(volumeMatchPercent)}%, " +
        "medianError=${"%.1f".format(median(volumeErrorsDb))}dB, " +
        "gainCorrection=${"%.1f".format(20f * log10(volumeScale))}dB)",
    )

    assertTrue(referenceNotes.isNotEmpty(), "The reference recording produced no transcription")
    assertTrue(rendered.isNotEmpty(), "The sound model produced no audio")
    assertTrue(pitchErrorsCents.isNotEmpty(), "No paired pitched windows to compare")
    assertTrue(pitchMatchPercent >= 85f, "Pitch matching fell below 85%: $matchedPitches/${pitchErrorsCents.size}")
    assertTrue(volumeMatchPercent >= 80f, "Volume matching fell below 80%: $matchedVolumes/${volumeErrorsDb.size}")
  }

  @Test
  fun basicNotationRoundTripsCompareBothGeneratorsByCase() {
    val baseOtsuScale =
      listOf(
        ShakuhachiNote.RO,
        ShakuhachiNote.TSU,
        ShakuhachiNote.RE,
        ShakuhachiNote.CHI,
        ShakuhachiNote.RI,
        ShakuhachiNote.HI,
      ).map { note -> notationNote(note, duration = 2) }
    val cases = mutableListOf<RoundTripCase>()
    ShakuhachiLength.allLengths.forEach { length ->
      cases.add(RoundTripCase("Otsu scale", length, baseOtsuScale))
    }
    cases.add(
      RoundTripCase(
        "Otsu/Kan changes",
        ShakuhachiLength.L_1_8,
        listOf(
          notationNote(ShakuhachiNote.RO, ShakuhachiRegister.OTSU),
          notationNote(ShakuhachiNote.RO, ShakuhachiRegister.KAN),
          notationNote(ShakuhachiNote.TSU, ShakuhachiRegister.OTSU),
          notationNote(ShakuhachiNote.TSU, ShakuhachiRegister.KAN),
          notationNote(ShakuhachiNote.RE, ShakuhachiRegister.OTSU),
          notationNote(ShakuhachiNote.RE, ShakuhachiRegister.KAN),
        ),
      ),
    )
    cases.add(
      RoundTripCase(
        "Otsu meri pitches",
        ShakuhachiLength.L_1_8,
        listOf(
          ShakuhachiNote.RO_M,
          ShakuhachiNote.TSU_M,
          ShakuhachiNote.TSU_DM,
          ShakuhachiNote.RE_M,
          ShakuhachiNote.CHI_M,
          ShakuhachiNote.RI_M,
          ShakuhachiNote.RI_DM,
          ShakuhachiNote.HI_M,
        ).map { note -> notationNote(note, duration = 2) },
      ),
    )
    cases.add(
      RoundTripCase(
        "Adjacent repeated RE",
        ShakuhachiLength.L_1_8,
        listOf(
          notationNote(ShakuhachiNote.RE, duration = 1),
          notationNote(ShakuhachiNote.RE, duration = 2),
          notationNote(ShakuhachiNote.RE, duration = 4),
        ),
        sequenceIsDiagnostic = true,
      ),
    )
    cases.add(
      RoundTripCase(
        "Repeated RE separated by rests",
        ShakuhachiLength.L_1_8,
        listOf(
          notationNote(ShakuhachiNote.RE, duration = 1),
          notationNote(ShakuhachiNote.REST, duration = 1),
          notationNote(ShakuhachiNote.RE, duration = 2),
          notationNote(ShakuhachiNote.REST, duration = 1),
          notationNote(ShakuhachiNote.RE, duration = 4),
        ),
        sequenceIsDiagnostic = true,
      ),
    )
    cases.add(
      RoundTripCase(
        "Otsu scale, varied lengths",
        ShakuhachiLength.L_1_8,
        listOf(
          notationNote(ShakuhachiNote.RO, duration = 1),
          notationNote(ShakuhachiNote.TSU, duration = 2),
          notationNote(ShakuhachiNote.RE, duration = 4),
          notationNote(ShakuhachiNote.CHI, duration = 8),
          notationNote(ShakuhachiNote.RI, duration = 1),
          notationNote(ShakuhachiNote.HI, duration = 2),
        ),
      ),
    )

    val failures = mutableListOf<String>()
    for (testCase in cases) {
      val expectedNotes =
        testCase.notes.filter { note -> note.note != ShakuhachiNote.REST && note.note != ShakuhachiNote.PHRASE_END }
      val expectedTimeline = describeTimeline(testCase.notes, ROUND_TRIP_BPM)
      for (generator in RoundTripGenerator.entries) {
        val samples =
          renderForRoundTrip(
            generator,
            testCase.notes,
            testCase.length,
            ROUND_TRIP_BPM,
            ROUND_TRIP_SAMPLE_RATE,
          )
        val rawYinChecks =
          measureRawYinPitches(
            testCase.notes,
            samples,
            testCase.length,
            ROUND_TRIP_BPM,
            ROUND_TRIP_SAMPLE_RATE,
          )
        val transcription =
          FluteTranscriptionEngine().transcribe(
            samples,
            ROUND_TRIP_SAMPLE_RATE,
            FluteTranscriptionEngine.TranscriptionConfig(testCase.length, ROUND_TRIP_BPM),
          )
        val actualNotes =
          transcription.filter { note -> note.note != ShakuhachiNote.REST && note.note != ShakuhachiNote.PHRASE_END }
        val matchedCount = matchedAcousticPitchSequenceLength(expectedNotes, actualNotes, testCase.length)
        val matchPercent = matchedCount * 100f / expectedNotes.size
        val rawYinMatches =
          rawYinChecks.count { check ->
            check.centsError != null && check.centsError <= MAX_PITCH_ERROR_CENTS
          }
        val rawYinMismatches =
          rawYinChecks.filter { check ->
            check.centsError == null || check.centsError > MAX_PITCH_ERROR_CENTS
          }
        val silentNotes = rawYinChecks.filter { check -> check.frameRms < MIN_GENERATED_RMS }
        val extraPitchEvents = (actualNotes.size - matchedCount).coerceAtLeast(0)
        val missingPitchEvents = expectedNotes.size - matchedCount
        val durationErrorsMs =
          if (actualNotes.size == expectedNotes.size && matchedCount == expectedNotes.size) {
            expectedNotes.indices.map { index ->
              abs(
                eventDurationMs(actualNotes[index], ROUND_TRIP_BPM).toDouble() -
                  eventDurationMs(expectedNotes[index], ROUND_TRIP_BPM).toDouble(),
              )
            }
          } else {
            emptyList()
          }

        println(
          "Notation roundtrip case=${testCase.name}, length=${testCase.length}, " +
            "generator=${generator.name.lowercase()}: rawYin=$rawYinMatches/${rawYinChecks.size}, " +
            "acousticSequence=$matchedCount/${expectedNotes.size}, extra=$extraPitchEvents, " +
            "missing=$missingPitchEvents, durationDeltaMs=$durationErrorsMs, " +
            "rawYinMismatches=${rawYinMismatches.joinToString { check -> describeRawYinCheck(check) }}, " +
            "expected=[$expectedTimeline], detected=[${describeTimeline(transcription, ROUND_TRIP_BPM)}]",
        )
        if (silentNotes.isNotEmpty()) {
          failures.add(
            "${testCase.name}/${testCase.length}/${generator.name} generated silent note windows: " +
              silentNotes.joinToString { check -> "${check.note.note}/${check.note.register}" },
          )
        }
        if (!testCase.sequenceIsDiagnostic && extraPitchEvents > 0) {
          failures.add(
            "${testCase.name}/${testCase.length}/${generator.name} emitted " +
              "$extraPitchEvents unexpected pitched events: ${describeTimeline(transcription, ROUND_TRIP_BPM)}",
          )
        }
        if (!testCase.sequenceIsDiagnostic && matchPercent < MIN_NOTE_SEQUENCE_MATCH_PERCENT) {
          failures.add(
            "${testCase.name}/${testCase.length}/${generator.name} detected only " +
              "$matchedCount/${expectedNotes.size} acoustic pitches; expected=[$expectedTimeline], " +
              "detected=[${describeTimeline(transcription, ROUND_TRIP_BPM)}]",
          )
        }
        if (
          !testCase.sequenceIsDiagnostic &&
          durationErrorsMs.any { error -> error > MAX_NOTE_DURATION_ERROR_MS }
        ) {
          failures.add(
            "${testCase.name}/${testCase.length}/${generator.name} duration errors were " +
              "$durationErrorsMs ms; expected <= $MAX_NOTE_DURATION_ERROR_MS ms",
          )
        }
      }
    }
    assertTrue(failures.isEmpty(), "Basic notation generator roundtrips failed:\n${failures.joinToString("\n")}")
  }

  private fun renderWithSoundModel(
    notes: List<ShakuhachiNoteWithRegister>,
    length: ShakuhachiLength,
    bpm: Int,
    sampleRate: Int,
  ): FloatArray {
    val pitches =
      ShakuhachiPitchDatabase
        .getPitchesWithRegister(length)
        .associate { pitch -> (pitch.note to pitch.register) to pitch.frequency }
    val durationsMs = notes.map { note -> note.measuredDurationMs ?: (note.noteDuration * 15_000.0 / bpm).toLong() }
    val samples =
      FloatArray(durationsMs.sumOf { duration -> (duration * sampleRate / 1000.0).roundToInt().coerceAtLeast(0) })
    val model = ShakuhachiSoundModel(sampleRate.toFloat())
    var frequency = 440f
    var sampleOffset = 0
    for (index in notes.indices) {
      val note = notes[index]
      if (note.hasRepeatArticulationAfter(notes.getOrNull(index - 1))) {
        model.triggerRepeatArticulation()
      }
      val durationSamples = (durationsMs[index] * sampleRate / 1000.0).roundToInt().coerceAtLeast(0)
      val isPitched = note.note != ShakuhachiNote.REST && note.note != ShakuhachiNote.PHRASE_END
      if (isPitched) {
        frequency = pitches[note.note to note.register] ?: error("No pitch for ${note.note}/${note.register} at $length")
      }
      val startPressure = if (isPitched) (note.volume * note.expression).coerceIn(0f, 1f) else 0f
      val endVolume =
        if (note.volumeFadeCount > 0) {
          note.volume * (1f - note.volumeFadeCount * 0.25f)
        } else {
          note.volume + note.volumeCrescendoCount * 0.25f
        }
      val endPressure = if (isPitched) (endVolume * note.expression).coerceIn(0f, 1f) else 0f
      for (sampleIndex in 0 until durationSamples) {
        val progress =
          if (durationSamples <= 1) 1f else sampleIndex.toFloat() / (durationSamples - 1)
        val pressure = startPressure + (endPressure - startPressure) * progress
        samples[sampleOffset++] = model.nextSample(frequency, pressure, note.brightness)
      }
    }
    return samples
  }

  private fun notationNote(
    note: ShakuhachiNote,
    register: ShakuhachiRegister = ShakuhachiRegister.OTSU,
    duration: Int = 2,
  ): ShakuhachiNoteWithRegister =
    ShakuhachiNoteWithRegister(
      note = note,
      register = register,
      noteDuration = duration,
    )

  private fun renderForRoundTrip(
    generator: RoundTripGenerator,
    notes: List<ShakuhachiNoteWithRegister>,
    length: ShakuhachiLength,
    bpm: Int,
    sampleRate: Int,
  ): FloatArray =
    when (generator) {
      RoundTripGenerator.TONE_GENERATOR -> ToneGeneratorTestRenderer.renderNotes(notes, length, bpm, sampleRate)
      RoundTripGenerator.SOUND_MODEL -> renderWithSoundModel(notes, length, bpm, sampleRate)
    }

  // YIN readings are diagnostic; acoustic pitch equivalence and pYIN sequence are the roundtrip gates.
  private fun measureRawYinPitches(
    notes: List<ShakuhachiNoteWithRegister>,
    samples: FloatArray,
    length: ShakuhachiLength,
    bpm: Int,
    sampleRate: Int,
  ): List<RawYinPitchCheck> {
    val pitchTable =
      ShakuhachiPitchDatabase
        .getPitchesWithRegister(length)
        .associateBy { pitch -> pitch.note to pitch.register }
    val detector = YinPitchDetector()
    val checks = mutableListOf<RawYinPitchCheck>()
    var sampleOffset = 0
    for (note in notes) {
      val durationMs = eventDurationMs(note, bpm)
      val durationSamples = (durationMs * sampleRate / 1000.0).roundToInt().coerceAtLeast(0)
      if (note.note != ShakuhachiNote.REST && note.note != ShakuhachiNote.PHRASE_END) {
        val expectedHz =
          pitchTable[note.note to note.register]?.frequency
            ?: error("Missing generated pitch target for ${note.note}/${note.register} at $length")
        val frame =
          if (durationSamples >= FRAME_SIZE && sampleOffset + durationSamples <= samples.size) {
            val frameStart = sampleOffset + (durationSamples - FRAME_SIZE) / 2
            samples.copyOfRange(frameStart, frameStart + FRAME_SIZE)
          } else {
            null
          }
        val result = frame?.let { audio -> detector.detectPitch(audio, sampleRate) }
        val detectedHz = result?.pitch?.takeIf { result.confidence >= MIN_CONFIDENCE }
        checks.add(
          RawYinPitchCheck(
            note = note,
            expectedHz = expectedHz,
            detectedHz = detectedHz,
            confidence = result?.confidence ?: 0f,
            frameRms = frame?.let(::rootMeanSquare) ?: 0f,
            centsError = detectedHz?.let { pitch -> centsDifference(pitch, expectedHz) },
          ),
        )
      }
      sampleOffset += durationSamples
    }
    return checks
  }

  private fun describeRawYinCheck(check: RawYinPitchCheck): String {
    val detected = check.detectedHz?.let { pitch -> "${"%.1f".format(pitch)}Hz" } ?: "unvoiced"
    val cents = check.centsError?.let { error -> "${"%.1f".format(error)}c" } ?: "n/a"
    return "${check.note.note}/${check.note.register} expected=${"%.1f".format(check.expectedHz)}Hz " +
      "rawYin=$detected error=$cents confidence=${"%.2f".format(check.confidence)}"
  }

  private fun describeTimeline(
    notes: List<ShakuhachiNoteWithRegister>,
    bpm: Int,
  ): String =
    notes
      .filter { note -> note.note != ShakuhachiNote.PHRASE_END }
      .joinToString { note ->
        "${note.note}/${note.register}:${eventDurationMs(note, bpm)}ms"
      }

  private fun eventDurationMs(
    note: ShakuhachiNoteWithRegister,
    bpm: Int,
  ): Long = note.measuredDurationMs ?: (note.noteDuration * 15_000.0 / bpm).toLong()

  private fun readRecording(file: File): Recording {
    assertTrue(file.isFile, "Missing test recording: ${file.path}")
    return AudioSystem.getAudioInputStream(file).use { stream ->
      val format = stream.format
      require(format.channels == 1 && format.sampleSizeInBits == 16) { "Expected mono PCM16 WAV: $format" }
      val bytes = stream.readAllBytes()
      val samples =
        FloatArray(bytes.size / 2) { index ->
          val low = bytes[index * 2].toInt() and 0xff
          val high = bytes[index * 2 + 1].toInt()
          ((high shl 8) or low).toShort() / 32768f
        }
      Recording(samples, format.sampleRate.toInt())
    }
  }

  private fun pitchWindows(
    samples: FloatArray,
    sampleRate: Int,
  ): List<PitchWindow> {
    if (samples.size < FRAME_SIZE) return emptyList()
    val detector = YinPitchDetector()
    val windows = mutableListOf<PitchWindow>()
    for (start in 0..samples.size - FRAME_SIZE step HOP_SIZE) {
      val frame = samples.copyOfRange(start, start + FRAME_SIZE)
      val result = detector.detectPitch(frame, sampleRate)
      windows.add(
        PitchWindow(
          pitch = result.pitch.takeIf { result.confidence >= MIN_CONFIDENCE },
          rms = rootMeanSquare(frame),
        ),
      )
    }
    return windows
  }

  private fun matchedAcousticPitchSequenceLength(
    expected: List<ShakuhachiNoteWithRegister>,
    detected: List<ShakuhachiNoteWithRegister>,
    length: ShakuhachiLength,
  ): Int {
    val pitchTable =
      ShakuhachiPitchDatabase
        .getPitchesWithRegister(length)
        .associateBy { pitch -> pitch.note to pitch.register }
    val expectedFrequencies =
      expected.map { note ->
        pitchTable[note.note to note.register]?.frequency
          ?: error("Missing expected pitch for ${note.note}/${note.register} at $length")
      }
    val detectedFrequencies =
      detected.map { note ->
        pitchTable[note.note to note.register]?.frequency
          ?: error("Missing detected pitch for ${note.note}/${note.register} at $length")
      }
    var previous = IntArray(detectedFrequencies.size + 1)
    for (expectedHz in expectedFrequencies) {
      val current = IntArray(detectedFrequencies.size + 1)
      for (index in detectedFrequencies.indices) {
        current[index + 1] =
          if (centsDifference(expectedHz, detectedFrequencies[index]) <= ACOUSTIC_PITCH_MATCH_CENTS) {
            previous[index] + 1
          } else {
            maxOf(previous[index + 1], current[index])
          }
      }
      previous = current
    }
    return previous.last()
  }

  private fun rootMeanSquare(samples: FloatArray): Float =
    sqrt(samples.sumOf { sample -> sample.toDouble() * sample } / samples.size).toFloat()

  private fun median(values: List<Float>): Float {
    require(values.isNotEmpty())
    val sorted = values.sorted()
    return sorted[sorted.size / 2]
  }

  private fun centsDifference(
    first: Float,
    second: Float,
  ): Float = abs(1200f * log2(first / second))

  private data class RoundTripCase(
    val name: String,
    val length: ShakuhachiLength,
    val notes: List<ShakuhachiNoteWithRegister>,
    val sequenceIsDiagnostic: Boolean = false,
  )

  private enum class RoundTripGenerator {
    TONE_GENERATOR,
    SOUND_MODEL,
  }

  private data class RawYinPitchCheck(
    val note: ShakuhachiNoteWithRegister,
    val expectedHz: Float,
    val detectedHz: Float?,
    val confidence: Float,
    val frameRms: Float,
    val centsError: Float?,
  )

  private data class Recording(
    val samples: FloatArray,
    val sampleRate: Int,
  )

  private data class PitchWindow(
    val pitch: Float?,
    val rms: Float,
  )

  private companion object {
    const val FRAME_SIZE = 2048
    const val HOP_SIZE = 512
    const val MIN_CONFIDENCE = 0.35f
    const val MAX_PITCH_ERROR_CENTS = 100f
    const val MAX_VOLUME_ERROR_DB = 6f
    const val ROUND_TRIP_SAMPLE_RATE = 22_050
    const val ROUND_TRIP_BPM = 80
    const val MIN_NOTE_SEQUENCE_MATCH_PERCENT = 90f
    const val ACOUSTIC_PITCH_MATCH_CENTS = 5f
    const val MIN_GENERATED_RMS = 0.001f
    const val MAX_NOTE_DURATION_ERROR_MS = 100.0
  }
}
