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
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import com.shaku.hero.viewmodel.HeroUiState
import org.junit.Assume.assumeTrue
import java.io.File
import java.security.MessageDigest
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals

class PyinEventUncertaintyDiagnosticTest {
  @Test
  fun associatesDelayedEventsWithSourceFramesAtSupportedSampleRates() {
    val note = ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, 1, measuredDurationMs = 500L)
    listOf(44_100, 48_000).forEach { sampleRate ->
      val frameSize = scaleAnalysisSamples(AudioTranscriptionAnalysisGeometry.FRAME_SIZE_SAMPLES, sampleRate)
      val hopSize = scaleAnalysisSamples(AudioTranscriptionAnalysisGeometry.HOP_SIZE_SAMPLES, sampleRate)
      val leadingSilenceMs = 750L
      val event = timedEvents(listOf(note), ShakuhachiLength.L_1_8, 80, leadingSilenceMs).single()
      val frames =
        List(120) { index ->
          val startSample = index * hopSize
          val frameCenterSample = startSample + minOf(frameSize, sampleRate * 2 - startSample) / 2
          PyinPitchDetector.FrameResult(
            startSample = startSample,
            candidates = emptyList(),
            selected = PyinPitchDetector.Candidate(440f, 1f),
            signalRms = if (frameCenterSample >= leadingSilenceMs * sampleRate / 1000L) 0.1f else 0f,
          )
        }
      val eventFrames = framesForEvent(frames, event, sampleRate, frameSize, 2 * sampleRate)
      assertEquals(750.0, event.startMs)
      assertEquals(
        750.0,
        eventFrames.first().let { frame ->
          (frame.startSample + minOf(frameSize, sampleRate * 2 - frame.startSample) / 2) * 1000.0 / sampleRate
        },
        absoluteTolerance = 12.0,
      )
      assertEquals(0.1f, eventFrames.first().signalRms)
      assertEquals(0.1f, eventFrames.last().signalRms)
    }
  }

  @Test
  fun reportsPerEventCandidateEvidenceForTheLabeledScale() {
    val path = "../media/test_data/shakuhachi-basic-notes-1.8/basic-scale-passage.wav"
    val fixture = File(path)
    assumeTrue("Missing ignored REIROH scale fixture: $path", fixture.isFile)
    val fixtureDigest = MessageDigest.getInstance("SHA-256").digest(fixture.readBytes())
    val fixtureSha256 =
      fixtureDigest.joinToString("") { digestByte ->
        (digestByte.toInt() and 0xff).toString(16).padStart(2, '0')
      }
    assertEquals("5ad18e57ad19723176d4758e0ba86f5827de4b5ca439df97f0d67fdd23bf1364", fixtureSha256)
    val expected =
      listOf(
        ShakuhachiNoteWithRegister(ShakuhachiNote.RE_M, ShakuhachiRegister.KAN, 1),
        ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, 1),
        ShakuhachiNoteWithRegister(ShakuhachiNote.TSU, ShakuhachiRegister.OTSU, 1),
        ShakuhachiNoteWithRegister(ShakuhachiNote.RE, ShakuhachiRegister.OTSU, 1),
        ShakuhachiNoteWithRegister(ShakuhachiNote.CHI, ShakuhachiRegister.OTSU, 1),
        ShakuhachiNoteWithRegister(ShakuhachiNote.RI, ShakuhachiRegister.OTSU, 1),
      )
    val automatic = analyze(path, ShakuhachiLength.L_1_8, null, TranscriptionLengthMode.AUTOMATIC)
    val knownLength = analyze(path, ShakuhachiLength.L_1_8, null, TranscriptionLengthMode.KNOWN_LENGTH)
    report(automatic, "REIROH-scale-automatic")
    report(knownLength, "REIROH-scale-known-1.8")
    assertEquals(
      expected.map { note -> note.note to note.register },
      knownLength.events
        .filter { event -> event.note.note != ShakuhachiNote.REST }
        .map { event -> event.note.note to event.note.register },
    )
  }

  @Test
  fun reportsPerEventCandidateEvidenceForGotPassages() {
    val recordings =
      listOf(
        "GOT-Lament-of-the-Storm.wav" to "lament-of-the-storm",
        "GOT-Shadows-In-The-Fog.wav" to "shadows-in-the-fog",
        "GOT-The-Suns-Warm-Embrace.wav" to "sun-warm-embrace",
      )
    val songDatabase = ShakuhachiSongDatabase(MidiShakuConverter(MidiParser(JvmMidiResourceReader())))
    recordings.forEach { recordingAndSong ->
      val path = "../media/test_data/${recordingAndSong.first}"
      assumeTrue("Missing ignored GOT fixture: $path", File(path).isFile)
      val score = songDatabase.getSongById(recordingAndSong.second)
      val result = analyze(path, ShakuhachiLength.L_1_8, score)
      report(result, recordingAndSong.first)
    }
  }

  private fun analyze(
    path: String,
    preferredLength: ShakuhachiLength,
    score: ShakuhachiSong?,
    lengthSelectionMode: TranscriptionLengthMode = TranscriptionLengthMode.AUTOMATIC,
  ): DiagnosticResult {
    var sampleRate = 0
    var samples = FloatArray(0)
    var sampleCount = 0
    val reader = JvmAudioFileReader()
    reader.streamAudioFile(
      path = path,
      onInfo = { info ->
        sampleRate = info.sampleRate
        samples = FloatArray(info.durationMs?.let { duration -> (duration * info.sampleRate / 1000L).toInt() } ?: 0)
      },
      onSamples = { chunk ->
        val required = sampleCount + chunk.size
        if (required > samples.size) {
          var capacity = samples.size.coerceAtLeast(4096)
          while (capacity < required) capacity *= 2
          samples = samples.copyOf(capacity)
        }
        chunk.copyInto(samples, sampleCount)
        sampleCount = required
      },
    )
    val audio = if (sampleCount == samples.size) samples else samples.copyOf(sampleCount)
    val transcription =
      AudioFileTranscriber(reader).transcribe(
        filePath = path,
        preferredLength = preferredLength,
        lengthSelectionMode = lengthSelectionMode,
      )
    val frameSize = scaleAnalysisSamples(AudioTranscriptionAnalysisGeometry.FRAME_SIZE_SAMPLES, sampleRate)
    val hopSize = scaleAnalysisSamples(AudioTranscriptionAnalysisGeometry.HOP_SIZE_SAMPLES, sampleRate)
    val frames = PyinPitchDetector(frameSizeSamples = frameSize).analyze(audio, sampleRate, hopSize)
    val events = timedEvents(transcription.untransposedNotes, transcription.length, transcription.bpm, transcription.leadingSilenceMs)
    val scoreEvents = score?.let { scoreEvents(it, ShakuhachiLength.L_1_8) }
    val aligned =
      scoreEvents?.takeIf { expected -> expected.isNotEmpty() }?.let { expected ->
        TranscriptionEventEvaluator.evaluate(expected, events.map { event -> EvaluationEvent(event.pitchCents, event.durationMs) })
      }
    val anchorPair =
      aligned?.alignment?.firstOrNull { pair ->
        val scoreIndex = pair.scoreIndex
        val transcriptionIndex = pair.transcriptionIndex
        scoreIndex != null &&
          transcriptionIndex != null &&
          events[transcriptionIndex].pitchCents != null &&
          scoreEvents.get(scoreIndex).pitchCents != null
      }
    val expectedFirstPitch = anchorPair?.scoreIndex?.let { index -> scoreEvents.get(index).pitchCents }
    val actualFirstPitch = anchorPair?.transcriptionIndex?.let { index -> events[index].pitchCents }
    val output =
      events.mapIndexed { eventIndex, event ->
        val scoreIndex = aligned?.alignment?.firstOrNull { pair -> pair.transcriptionIndex == eventIndex }?.scoreIndex
        val referencePitch = scoreIndex?.let { index -> scoreEvents.get(index).pitchCents }
        val targetPitch =
          if (referencePitch != null && expectedFirstPitch != null && actualFirstPitch != null) {
            actualFirstPitch + referencePitch - expectedFirstPitch
          } else {
            null
          }
        val eventFrames = framesForEvent(frames, event, sampleRate, frameSize, audio.size)
        require(eventFrames.isNotEmpty()) { "No raw pYIN frames overlap emitted event $eventIndex in $path" }
        val evidence = summarize(eventFrames, targetPitch)
        DiagnosticEvent(eventIndex, event.note, event.startMs, event.durationMs, scoreIndex, targetPitch, evidence)
      }
    return DiagnosticResult(
      length = transcription.length,
      bpm = transcription.bpm,
      meanSupportedCandidateScore = transcription.meanSupportedCandidateScore,
      supportedPitchFrameCoverage = transcription.supportedPitchFrameCoverage,
      lengthIsAmbiguous = transcription.lengthIsAmbiguous,
      events = output,
      alignment = aligned,
    )
  }

  private fun framesForEvent(
    frames: List<PyinPitchDetector.FrameResult>,
    event: TimedEvent,
    sampleRate: Int,
    frameSize: Int,
    sampleCount: Int,
  ): List<PyinPitchDetector.FrameResult> {
    val startSample = event.startMs * sampleRate / 1000.0
    val endSample = (event.startMs + event.durationMs) * sampleRate / 1000.0
    return frames.filter { frame ->
      val frameCenterSample = frame.startSample + minOf(frameSize, sampleCount - frame.startSample) / 2
      frameCenterSample >= startSample && frameCenterSample < endSample
    }
  }

  private fun scaleAnalysisSamples(
    samples: Int,
    sampleRate: Int,
  ): Int = (samples * sampleRate.toDouble() / AudioTranscriptionAnalysisGeometry.REFERENCE_SAMPLE_RATE).roundToInt()

  private fun scoreEvents(
    score: ShakuhachiSong,
    length: ShakuhachiLength,
  ): List<EvaluationEvent> =
    score.notes.indices
      .filter { index ->
        val note = score.notes[index]
        note.note != ShakuhachiNote.PHRASE_END && note.noteDuration > 0
      }.map { index ->
        val note = score.notes[index]
        val pitchCents = frequencyCents(note, length)
        EvaluationEvent(
          pitchCents = pitchCents,
          durationMs =
            score
              .durationMsAt(
                score.noteStartInSixteenths(index),
                score.noteDurationInSixteenths(index),
                HeroUiState().bpm.toFloat(),
                note.measuredDurationMs,
              ).toDouble(),
        )
      }

  private fun timedEvents(
    notes: List<ShakuhachiNoteWithRegister>,
    length: ShakuhachiLength,
    bpm: Int,
    leadingSilenceMs: Long,
  ): List<TimedEvent> {
    val events = ArrayList<TimedEvent>(notes.size)
    var startMs = leadingSilenceMs.toDouble()
    notes.forEach { note ->
      val durationMs = note.measuredDurationMs?.toDouble() ?: note.noteDuration * 15_000.0 / bpm
      if (note.note != ShakuhachiNote.PHRASE_END && note.noteDuration > 0) {
        events.add(TimedEvent(note, startMs, durationMs, frequencyCents(note, length)))
      }
      startMs += durationMs
    }
    return events
  }

  private fun frequencyCents(
    note: ShakuhachiNoteWithRegister,
    length: ShakuhachiLength,
  ): Double? {
    if (note.note == ShakuhachiNote.REST || note.note == ShakuhachiNote.PHRASE_END) return null
    val pitch =
      ShakuhachiPitchDatabase
        .getPitchesWithRegister(length)
        .firstOrNull { candidate -> candidate.note == note.note && candidate.register == note.register }
        ?: return null
    return cents(pitch.frequency.toDouble())
  }

  private fun summarize(
    frames: List<PyinPitchDetector.FrameResult>,
    targetPitchCents: Double?,
  ): CandidateEvidence {
    val selectedProbabilities = ArrayList<Double>(frames.size)
    val runnerProbabilities = ArrayList<Double>(frames.size)
    val targetProbabilities = ArrayList<Double>(frames.size)
    val targetSelected = ArrayList<Boolean>(frames.size)
    val rms = ArrayList<Double>(frames.size)
    val voicedSelections = ArrayList<Boolean>(frames.size)
    val runnerPitchBins = mutableMapOf<Int, Int>()
    val selectedPitchBins = mutableMapOf<Int, Int>()
    frames.forEach { frame ->
      val selected = frame.selected
      selected.pitchHz?.let { pitch ->
        val bin = (cents(pitch.toDouble()) / 50.0).roundToInt() * 50
        selectedPitchBins[bin] = (selectedPitchBins[bin] ?: 0) + 1
      }
      selectedProbabilities.add(selected.probability.toDouble())
      val runnerUp =
        frame.candidates
          .filter { candidate -> candidate.pitchHz != selected.pitchHz }
          .maxByOrNull { candidate -> candidate.probability }
      runnerProbabilities.add(runnerUp?.probability?.toDouble() ?: 0.0)
      if (runnerUp != null) {
        val bin = runnerUp.pitchHz?.let { pitch -> cents(pitch.toDouble()).roundToInt() } ?: Int.MIN_VALUE
        runnerPitchBins[bin] = (runnerPitchBins[bin] ?: 0) + 1
      }
      if (targetPitchCents != null) {
        val targetCandidates =
          frame.candidates.filter { candidate ->
            candidate.pitchHz?.let { pitch -> abs(cents(pitch.toDouble()) - targetPitchCents) <= 100.0 } == true
          }
        targetProbabilities.add(targetCandidates.sumOf { candidate -> candidate.probability.toDouble() })
        targetSelected.add(
          selected.pitchHz?.let { pitch -> abs(cents(pitch.toDouble()) - targetPitchCents) <= 100.0 } == true,
        )
      }
      rms.add(frame.signalRms.toDouble())
      voicedSelections.add(selected.pitchHz != null)
    }
    val selectedPitchBin = selectedPitchBins.maxByOrNull { entry -> entry.value }?.key
    val selectedPitch = selectedPitchBin?.let { bin -> 2.0.pow(bin / 1200.0) }
    val runnerPitchBin = runnerPitchBins.maxByOrNull { entry -> entry.value }?.key
    val runnerPitch = runnerPitchBin?.takeUnless { bin -> bin == Int.MIN_VALUE }?.let { bin -> 2.0.pow(bin / 1200.0) }
    val targetMean = targetProbabilities.averageOrNull()
    val runnerMean = runnerProbabilities.average()
    return CandidateEvidence(
      frameCount = frames.size,
      decodedPitchHz = selectedPitch,
      decodedProbability = selectedProbabilities.average(),
      runnerUpPitchHz = runnerPitch,
      runnerUpProbability = runnerMean,
      meanProbabilityMargin = selectedProbabilities.zip(runnerProbabilities).map { pair -> pair.first - pair.second }.average(),
      targetCandidateProbability = targetMean,
      targetSelectedPercent =
        targetSelected.takeIf { values -> values.isNotEmpty() }?.let { values ->
          values.count { selected -> selected }.toDouble() / values.size * 100.0
        },
      selectedVoicedPercent = voicedSelections.count { value -> value }.toDouble() / frames.size * 100.0,
      meanSignalRms = rms.average(),
    )
  }

  private fun report(
    result: DiagnosticResult,
    label: String,
  ) {
    val targetEvents = result.events.count { event -> event.evidence.targetCandidateProbability != null }
    val lowTargetEvents =
      result.events.count { event ->
        event.evidence.targetCandidateProbability?.let { probability -> probability < 0.5 } == true
      }
    val lowMarginEvents =
      result.events.count { event ->
        event.evidence.meanProbabilityMargin < 0.05
      }
    val weakEvents =
      result.events.filter { event ->
        event.evidence.targetCandidateProbability?.let { probability -> probability < 0.5 } == true ||
          event.evidence.meanProbabilityMargin < 0.05
      }
    val harmonicCounts =
      result.events
        .filter { event -> event.targetPitchCents != null }
        .map { event -> harmonicRelation(event.evidence.decodedPitchHz, event.targetPitchCents) }
        .groupingBy { relation -> relation }
        .eachCount()
    val overtoneCount = (2..6).sumOf { order -> harmonicCounts["${order}x"] ?: 0 }
    val subharmonicCount = (2..6).sumOf { order -> harmonicCounts["1/${order}x"] ?: 0 }
    val targetSupportedHarmonics =
      result.events.count { event ->
        val evidence = event.evidence
        val relation = harmonicRelation(evidence.decodedPitchHz, event.targetPitchCents)
        relation.contains("x") &&
          (evidence.targetCandidateProbability ?: 0.0) >= 0.1 &&
          (evidence.targetSelectedPercent ?: 0.0) < 50.0
      }
    val passageRange =
      result.alignment?.let { metrics ->
        "${metrics.passageStartIndex}..${metrics.passageStartIndex + metrics.passageEventCount}"
      } ?: "n/a"
    val harmonicEvents =
      result.events.filter { event ->
        harmonicRelation(event.evidence.decodedPitchHz, event.targetPitchCents).contains("x")
      }
    val sampleEvents =
      (weakEvents.ifEmpty { result.events })
        .sortedBy { event -> event.evidence.meanProbabilityMargin }
        .take(8)
        .plus(harmonicEvents)
        .distinctBy { event -> event.eventIndex }
    println(
      "$label evidence=raw-pYIN-before-restoration scoreAlignment=provisional " +
        "length=${result.length} BPM=${result.bpm} meanSupportedCandidateScore=${"%.3f".format(result.meanSupportedCandidateScore)} " +
        "supportedPitchFrameCoverage=${"%.2f".format(result.supportedPitchFrameCoverage * 100f)}% " +
        "lengthIsAmbiguous=${result.lengthIsAmbiguous} events=${result.events.size} targetEvents=$targetEvents " +
        "targetWeak=$lowTargetEvents lowMargin=$lowMarginEvents overtoneLike=$overtoneCount " +
        "subharmonicLike=$subharmonicCount targetSupportedHarmonic=$targetSupportedHarmonics passage=$passageRange",
    )
    sampleEvents.forEach { event ->
      val evidence = event.evidence
      println(
        "$label event=${event.eventIndex} ${event.note.note}/${event.note.register} " +
          "sourceStart=${"%.0f".format(event.startMs)}ms duration=${"%.0f".format(event.durationMs)}ms " +
          "provisionalScoreIndex=${event.scoreIndex} frames=${evidence.frameCount} " +
          "selected=${evidence.decodedPitchHz?.let { pitch -> "%.1f".format(pitch) } ?: "unvoiced"}Hz " +
          "relation=${harmonicRelation(evidence.decodedPitchHz, event.targetPitchCents)} " +
          "selectedP=${"%.3f".format(evidence.decodedProbability)} " +
          "runnerUp=${evidence.runnerUpPitchHz?.let { pitch -> "%.1f".format(pitch) } ?: "unvoiced"}Hz " +
          "runnerRelation=${harmonicRelation(evidence.runnerUpPitchHz, event.targetPitchCents)} " +
          "runnerP=${"%.3f".format(evidence.runnerUpProbability)} " +
          "margin=${"%.3f".format(evidence.meanProbabilityMargin)} " +
          "targetP=${evidence.targetCandidateProbability?.let { probability -> "%.3f".format(probability) } ?: "n/a"} " +
          "targetSelected=${evidence.targetSelectedPercent?.let { percent -> "%.0f".format(percent) } ?: "n/a"}% " +
          "selectedVoiced=${"%.0f".format(evidence.selectedVoicedPercent)}% " +
          "RMS=${"%.4f".format(evidence.meanSignalRms)}",
      )
    }
  }

  private fun harmonicRelation(
    pitchHz: Double?,
    targetPitchCents: Double?,
  ): String {
    if (targetPitchCents == null) return "unscored"
    if (pitchHz == null) return "unvoiced"
    val pitchDeltaCents = cents(pitchHz) - targetPitchCents
    (2..6).forEach { order ->
      val intervalCents = cents(order.toDouble())
      if (abs(pitchDeltaCents - intervalCents) <= 100.0) return "${order}x"
      if (abs(pitchDeltaCents + intervalCents) <= 100.0) return "1/${order}x"
    }
    return "non-harmonic"
  }

  private fun cents(frequencyHz: Double): Double = 1200.0 * ln(frequencyHz) / ln(2.0)

  private fun List<Double>.averageOrNull(): Double? = if (isEmpty()) null else average()

  private data class CandidateEvidence(
    val frameCount: Int,
    val decodedPitchHz: Double?,
    val decodedProbability: Double,
    val runnerUpPitchHz: Double?,
    val selectedVoicedPercent: Double,
    val runnerUpProbability: Double,
    val meanProbabilityMargin: Double,
    val targetCandidateProbability: Double?,
    val targetSelectedPercent: Double?,
    val meanSignalRms: Double,
  )

  private data class TimedEvent(
    val note: ShakuhachiNoteWithRegister,
    val startMs: Double,
    val durationMs: Double,
    val pitchCents: Double?,
  )

  private data class DiagnosticEvent(
    val eventIndex: Int,
    val note: ShakuhachiNoteWithRegister,
    val startMs: Double,
    val durationMs: Double,
    val scoreIndex: Int?,
    val targetPitchCents: Double?,
    val evidence: CandidateEvidence,
  )

  private data class DiagnosticResult(
    val length: ShakuhachiLength,
    val bpm: Int,
    val meanSupportedCandidateScore: Float,
    val supportedPitchFrameCoverage: Float,
    val lengthIsAmbiguous: Boolean,
    val events: List<DiagnosticEvent>,
    val alignment: TranscriptionEventMetrics?,
  )
}
