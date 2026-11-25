package com.shaku.hero.audio

import com.shaku.hero.data.AudioFileReader
import com.shaku.hero.data.MeriLevel
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiPitchDatabase
import com.shaku.hero.data.ShakuhachiPitchSequenceCandidate
import com.shaku.hero.data.ShakuhachiPitchWithRegister
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.ShakuhachiSequencePitchMapper
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt

// Preserve the original offline 4096/512 window and hop durations at 44.1 kHz while scaling to other rates.
internal object AudioTranscriptionAnalysisGeometry {
  const val REFERENCE_SAMPLE_RATE = 48_000
  const val FRAME_SIZE_SAMPLES = 4_458
  const val HOP_SIZE_SAMPLES = 557
}

data class AudioTranscription(
  val notes: List<ShakuhachiNoteWithRegister>,
  val bpm: Int,
  val length: ShakuhachiLength,
  /** Mean pYIN emission score per above-threshold frame; frames without supported pitches contribute zero. */
  val meanSupportedCandidateScore: Float,
  /** Fraction of above-threshold frames with a supported pitch candidate, from zero to one. */
  val supportedPitchFrameCoverage: Float,
  val recordingTuning: RecordingTuningEstimate? = null,
  val leadingSilenceMs: Long = 0L,
  val lengthCandidates: List<TranscriptionLengthCandidate> = emptyList(),
  val lengthIsAmbiguous: Boolean = false,
  val pitchContour: List<PitchContourPoint> = emptyList(),
  /** Per-event acoustic F0 medians and equally close pitch-table identities; no fingering is inferred. */
  val notePitchEstimates: List<AcousticPitchEstimate?> = emptyList(),
  /** Raw detector output from source audio, independent of a transcription BPM override. */
  val sourceTempoEstimate: TempoEstimate? = null,
  /** Whole-song semitone shift applied only to playable notation, not to acoustic evidence. */
  val notationTranspositionSemitones: Int = 0,
  /** Grouped notes before playability transposition, with the same event timing as [notes]. */
  val untransposedNotes: List<ShakuhachiNoteWithRegister> = emptyList(),
)

@Serializable
data class AcousticPitchEstimate(
  val medianFrequencyHz: Float,
  val pitchTableAlternatives: List<PitchIdentityAlternative>,
)

@Serializable
data class PitchIdentityAlternative(
  val note: ShakuhachiNote,
  val register: ShakuhachiRegister,
  val referenceFrequencyHz: Float,
  val centsFromMedian: Float,
)

@Serializable
data class PitchContourPoint(
  /** pYIN frame-center time relative to the beginning of the audio. */
  val timeMs: Double,
  /** Selected acoustic F0 before supported-note promotion and vibrato smoothing; null is unvoiced. */
  val frequencyHz: Float?,
  /** Fraction of pYIN's weighted thresholds accepting this period; this is support evidence, not accuracy. */
  val periodicityEvidence: Float,
)

data class TranscriptionLengthCandidate(
  val length: ShakuhachiLength,
  val matchedFrameCount: Int,
  val totalVoicedFrameCount: Int,
  val meanAbsolutePitchErrorCents: Float?,
  val recordingTuning: RecordingTuningEstimate?,
)

enum class TranscriptionLengthMode {
  AUTOMATIC,
  KNOWN_LENGTH,
}

enum class TranscriptionCleanupMode {
  PRESERVE_EVENTS,
  AGGRESSIVE,
}

internal const val TRANSCRIPTION_REVIEW_CONFIDENCE_THRESHOLD = 0.5f

internal fun uncertainTranscriptionNoteNumbers(notes: List<ShakuhachiNoteWithRegister>): List<Int> =
  notes.mapIndexedNotNull { index, note ->
    val confidence = note.transcriptionConfidence
    if (
      note.note != ShakuhachiNote.REST &&
      note.note != ShakuhachiNote.PHRASE_END &&
      confidence != null &&
      confidence < TRANSCRIPTION_REVIEW_CONFIDENCE_THRESHOLD
    ) {
      index + 1
    } else {
      null
    }
  }

data class RecordingTuningEstimate(
  val offsetCents: Float,
  val stableNonMeriPitchCount: Int,
)

private const val MIN_RECOVERY_RMS_FLOOR = 0.001f
private const val MIN_STABLE_CANDIDATE_RECOVERY_FRAMES = 4
private const val MAX_STABLE_CANDIDATE_RECOVERY_CENTS = 35.0
private const val MIN_RESTORATION_PERIODICITY_EVIDENCE = 0.5f
private const val MIN_STABLE_RECOVERY_PERIODICITY_EVIDENCE = 0.1f
private const val MAX_AUDIBLE_PITCH_RECOVERY_GAP_MS = 200
private const val MAX_WEAK_ANCHOR_TRANSITION_CENTS = 180.0
private const val RECOVERY_RMS_NOISE_FLOOR_RATIO = 0.6f
private const val RECOVERY_RMS_PERCENTILE = 0.1
private const val LENGTH_SELECTION_MATCH_SHARE_MARGIN = 0.01
private const val LENGTH_SELECTION_ERROR_MARGIN_CENTS = 15.0
private val LOW_RMS_UNVOICED_CANDIDATE = PyinPitchDetector.Candidate(null, 0f)

internal fun estimateRecoveryRmsThreshold(frames: List<PyinPitchDetector.FrameResult>): Float {
  var nonSilentFrameCount = 0
  for (frame in frames) if (frame.signalRms > 0f) nonSilentFrameCount++
  if (nonSilentFrameCount == 0) return MIN_RECOVERY_RMS_FLOOR

  val sortedRms = FloatArray(nonSilentFrameCount)
  var rmsIndex = 0
  for (frame in frames) {
    if (frame.signalRms > 0f) sortedRms[rmsIndex++] = frame.signalRms
  }
  sortedRms.sort()
  val percentileIndex = ((sortedRms.lastIndex) * RECOVERY_RMS_PERCENTILE).toInt()
  return maxOf(MIN_RECOVERY_RMS_FLOOR, sortedRms[percentileIndex] * RECOVERY_RMS_NOISE_FLOOR_RATIO)
}

class AudioFileTranscriber(
  private val audioFileReader: AudioFileReader,
) {
  fun transcribe(
    filePath: String,
    preferredLength: ShakuhachiLength,
    bpmOverride: Int? = null,
    multiPass: Boolean = false,
    disableVolumeDynamics: Boolean = false,
    cleanupMode: TranscriptionCleanupMode = TranscriptionCleanupMode.PRESERVE_EVENTS,
    lengthSelectionMode: TranscriptionLengthMode = TranscriptionLengthMode.AUTOMATIC,
  ): AudioTranscription {
    var tempoSession: TempoDetector.Session? = null
    var sampleRate = 0
    var sampleCount = 0
    var samples = FloatArray(0)
    audioFileReader.streamAudioFile(
      path = filePath,
      onInfo = { info ->
        sampleRate = info.sampleRate
        tempoSession = TempoDetector.newSession(info.sampleRate)
        val expectedSampleCount = info.durationMs?.let { duration -> (duration * info.sampleRate / 1000L).toInt() } ?: 0
        if (expectedSampleCount > 0) samples = FloatArray(expectedSampleCount)
      },
      onSamples = { chunk ->
        tempoSession?.addSamples(chunk)
        val requiredSampleCount = sampleCount + chunk.size
        if (requiredSampleCount > samples.size) {
          var capacity = samples.size.coerceAtLeast(4096)
          while (capacity < requiredSampleCount) capacity *= 2
          samples = samples.copyOf(capacity)
        }
        chunk.copyInto(samples, sampleCount)
        sampleCount = requiredSampleCount
      },
    )
    require(sampleRate > 0) { "Failed to initialize audio decoder." }
    val sourceTempoEstimate = tempoSession?.finish()
    val bpm =
      bpmOverride?.also {
        require(it in FluteTranscriptionEngine.TranscriptionConfig.MIN_BPM..FluteTranscriptionEngine.TranscriptionConfig.MAX_BPM)
      } ?: TempoDetector
        .bpmOrDefault(sourceTempoEstimate)
        .coerceIn(
          FluteTranscriptionEngine.TranscriptionConfig.MIN_BPM,
          FluteTranscriptionEngine.TranscriptionConfig.MAX_BPM,
        )
    val audioSamples = if (sampleCount == samples.size) samples else samples.copyOf(sampleCount)
    return transcribeSamplesAtBpm(
      audioSamples = audioSamples,
      sampleRate = sampleRate,
      preferredLength = preferredLength,
      bpm = bpm,
      multiPass = multiPass,
      disableVolumeDynamics = disableVolumeDynamics,
      cleanupMode = cleanupMode,
      lengthSelectionMode = lengthSelectionMode,
      sourceTempoEstimate = sourceTempoEstimate,
    )
  }

  internal fun transcribeSamples(
    audioSamples: FloatArray,
    sampleRate: Int,
    preferredLength: ShakuhachiLength,
    bpmOverride: Int? = null,
    multiPass: Boolean = false,
    disableVolumeDynamics: Boolean = false,
    lengthSelectionMode: TranscriptionLengthMode = TranscriptionLengthMode.AUTOMATIC,
    cleanupMode: TranscriptionCleanupMode = TranscriptionCleanupMode.PRESERVE_EVENTS,
    includeSourceTempoEstimate: Boolean = false,
  ): AudioTranscription {
    require(sampleRate > 0) { "sampleRate must be positive" }
    val sourceTempoEstimate =
      if (includeSourceTempoEstimate || bpmOverride == null) TempoDetector.detect(audioSamples, sampleRate) else null
    val bpm =
      bpmOverride?.also {
        require(it in FluteTranscriptionEngine.TranscriptionConfig.MIN_BPM..FluteTranscriptionEngine.TranscriptionConfig.MAX_BPM)
      } ?: TempoDetector
        .bpmOrDefault(sourceTempoEstimate)
        .coerceIn(
          FluteTranscriptionEngine.TranscriptionConfig.MIN_BPM,
          FluteTranscriptionEngine.TranscriptionConfig.MAX_BPM,
        )
    return transcribeSamplesAtBpm(
      audioSamples = audioSamples,
      sampleRate = sampleRate,
      preferredLength = preferredLength,
      bpm = bpm,
      multiPass = multiPass,
      disableVolumeDynamics = disableVolumeDynamics,
      lengthSelectionMode = lengthSelectionMode,
      cleanupMode = cleanupMode,
      sourceTempoEstimate = sourceTempoEstimate,
    )
  }

  private fun transcribeSamplesAtBpm(
    audioSamples: FloatArray,
    sampleRate: Int,
    preferredLength: ShakuhachiLength,
    bpm: Int,
    sourceTempoEstimate: TempoEstimate?,
    multiPass: Boolean,
    disableVolumeDynamics: Boolean,
    lengthSelectionMode: TranscriptionLengthMode,
    cleanupMode: TranscriptionCleanupMode,
  ): AudioTranscription {
    val analysisFrameSize = scaleAnalysisSamples(ANALYSIS_FRAME_SIZE, sampleRate).coerceAtLeast(MIN_ANALYSIS_FRAME_SIZE)
    val analysisHopSize = scaleAnalysisSamples(ANALYSIS_HOP_SIZE, sampleRate).coerceAtLeast(1)
    val pyinDetector = PyinPitchDetector(frameSizeSamples = analysisFrameSize)
    val candidateFrames = pyinDetector.analyze(audioSamples, sampleRate, analysisHopSize)
    val minimumRecoveryRms = estimateRecoveryRmsThreshold(candidateFrames)
    val lengthSelection =
      if (lengthSelectionMode == TranscriptionLengthMode.KNOWN_LENGTH) {
        evaluateKnownLength(candidateFrames, preferredLength, minimumRecoveryRms)
      } else {
        chooseLengthSelection(candidateFrames, preferredLength, minimumRecoveryRms)
      }
    val selectedLength = lengthSelection.length
    val supportedPitches = ShakuhachiPitchDatabase.getPitchesWithRegister(selectedLength)
    var candidateScoreTotal = 0.0
    var aboveThresholdFrameCount = 0
    var supportedPitchFrameCount = 0
    val pitchContour = ArrayList<PitchContourPoint>(candidateFrames.size)
    candidateFrames.forEach { frame ->
      val frameSize = minOf(analysisFrameSize, audioSamples.size - frame.startSample)
      val frameCenterSample = frame.startSample + frameSize / 2
      val selectedCandidate = frame.selected
      pitchContour.add(
        PitchContourPoint(
          timeMs = frameCenterSample * 1000.0 / sampleRate,
          frequencyHz = selectedCandidate.pitchHz,
          periodicityEvidence = selectedCandidate.periodicityEvidence,
        ),
      )
      if (frame.signalRms >= minimumRecoveryRms) {
        aboveThresholdFrameCount++
        val observedCandidate = bestSupportedCandidate(frame.candidates, supportedPitches)
        if (observedCandidate != null) {
          candidateScoreTotal += observedCandidate.probability
          supportedPitchFrameCount++
        }
      }
    }
    TranscriptionHarmonicCorrection.correct(
      candidateFrames,
      audioSamples,
      sampleRate,
      minimumRecoveryRms,
      supportedPitches,
    )
    restoreSupportedCandidates(candidateFrames, supportedPitches, minimumRecoveryRms, sampleRate)
    val modulatedSustainFrames = TranscriptionPitchStabilizer.stabilize(candidateFrames, sampleRate, minimumRecoveryRms)
    // pYIN has its own voiced/unvoiced decoding; its posterior is not calibrated to the live YIN threshold.
    val aggressiveCleanup = cleanupMode == TranscriptionCleanupMode.AGGRESSIVE
    val session =
      FluteTranscriptionEngine(
        pitchDetector =
          CandidateSequenceDetector(
            candidateFrames,
            0f,
            analysisFrameSize,
            audioSamples.size,
            modulatedSustainFrames,
          ),
        hopSize = ANALYSIS_HOP_SIZE,
        minConfidence = 0f,
        preserveBriefPitchExcursions = !aggressiveCleanup,
        filterPlayerArticulations = aggressiveCleanup,
        enableVolumeDynamics = !disableVolumeDynamics,
        includeTranscriptionConfidence = true,
      ).createSession(
        FluteTranscriptionEngine.TranscriptionConfig(length = selectedLength, bpm = bpm, multiPass = multiPass),
        sampleRate,
        audioSamples.size * 1000L / sampleRate,
      )
    session.addSamples(audioSamples)
    val sourceNotes = session.finish()
    val notePitchEstimates =
      estimateNotePitchIdentities(
        notes = sourceNotes,
        pitchContour = pitchContour,
        pitches = supportedPitches,
        bpm = bpm,
        leadingSilenceMs = session.leadingSilenceMs,
      )
    val untransposedNotes = mapAudioNotesWithSequence(sourceNotes, notePitchEstimates, supportedPitches)
    val notation = ShakuhachiSequencePitchMapper.simplifyNotation(untransposedNotes)
    return AudioTranscription(
      notes = notation.notes,
      bpm = bpm,
      length = selectedLength,
      meanSupportedCandidateScore =
        if (aboveThresholdFrameCount == 0) 0f else (candidateScoreTotal / aboveThresholdFrameCount).toFloat(),
      supportedPitchFrameCoverage =
        if (aboveThresholdFrameCount == 0) 0f else supportedPitchFrameCount.toFloat() / aboveThresholdFrameCount,
      recordingTuning = lengthSelection.recordingTuning,
      leadingSilenceMs = session.leadingSilenceMs,
      lengthCandidates = lengthSelection.candidates,
      lengthIsAmbiguous = lengthSelection.isAmbiguous,
      pitchContour = pitchContour,
      notePitchEstimates = notePitchEstimates,
      sourceTempoEstimate = sourceTempoEstimate,
      notationTranspositionSemitones = notation.transpositionSemitones,
      untransposedNotes = untransposedNotes,
    )
  }

  private val pitchIdentityAmbiguityMarginCents = 5.0

  private fun estimateNotePitchIdentities(
    notes: List<ShakuhachiNoteWithRegister>,
    pitchContour: List<PitchContourPoint>,
    pitches: List<ShakuhachiPitchWithRegister>,
    bpm: Int,
    leadingSilenceMs: Long,
  ): List<AcousticPitchEstimate?> {
    val estimates = ArrayList<AcousticPitchEstimate?>(notes.size)
    var cursorMs = leadingSilenceMs.toDouble()
    var contourIndex = 0
    notes.forEach { note ->
      val durationMs = (note.measuredDurationMs ?: note.noteDuration * 60_000L / (bpm * 4L)).coerceAtLeast(1L)
      val startMs = cursorMs
      cursorMs += durationMs
      while (contourIndex < pitchContour.size && pitchContour[contourIndex].timeMs < startMs) {
        contourIndex++
      }
      val frequencies = ArrayList<Double>()
      while (contourIndex < pitchContour.size && pitchContour[contourIndex].timeMs < cursorMs) {
        pitchContour[contourIndex].frequencyHz?.let { frequency -> frequencies.add(frequency.toDouble()) }
        contourIndex++
      }
      if (
        note.note == ShakuhachiNote.REST ||
        note.note == ShakuhachiNote.PHRASE_END ||
        frequencies.isEmpty() ||
        pitches.isEmpty()
      ) {
        estimates.add(null)
      } else {
        frequencies.sort()
        val middle = frequencies.size / 2
        val medianFrequencyHz =
          if (frequencies.size % 2 == 0) {
            ((frequencies[middle - 1] + frequencies[middle]) / 2.0).toFloat()
          } else {
            frequencies[middle].toFloat()
          }
        var closestError = Double.MAX_VALUE
        pitches.forEach { pitch ->
          val cents = 1_200.0 * ln(pitch.frequency.toDouble() / medianFrequencyHz) / 0.6931471805599453
          closestError = minOf(closestError, abs(cents))
        }
        val alternatives = ArrayList<PitchIdentityAlternative>()
        pitches.forEach { pitch ->
          val cents = (1_200.0 * ln(pitch.frequency.toDouble() / medianFrequencyHz) / 0.6931471805599453).toFloat()
          if (abs(cents) <= closestError + pitchIdentityAmbiguityMarginCents) {
            alternatives.add(
              PitchIdentityAlternative(
                note = pitch.note,
                register = pitch.register,
                referenceFrequencyHz = pitch.frequency,
                centsFromMedian = cents,
              ),
            )
          }
        }
        estimates.add(AcousticPitchEstimate(medianFrequencyHz, alternatives))
      }
    }
    return estimates
  }

  private fun mapAudioNotesWithSequence(
    notes: List<ShakuhachiNoteWithRegister>,
    estimates: List<AcousticPitchEstimate?>,
    pitches: List<ShakuhachiPitchWithRegister>,
  ): List<ShakuhachiNoteWithRegister> {
    if (notes.isEmpty() || notes.size != estimates.size) return notes
    val mappedNotes = notes.toMutableList()
    var segmentStart = 0
    while (segmentStart < notes.size) {
      val segmentNote = notes[segmentStart]
      if (
        segmentNote.note == ShakuhachiNote.REST ||
        segmentNote.note == ShakuhachiNote.PHRASE_END ||
        estimates[segmentStart] == null
      ) {
        segmentStart++
        continue
      }
      val observedMidiPositions = ArrayList<Double>()
      val candidatesByEvent = ArrayList<List<ShakuhachiPitchSequenceCandidate>>()
      var hasAmbiguousEvent = false
      var segmentEnd = segmentStart
      while (segmentEnd < notes.size) {
        val note = notes[segmentEnd]
        val estimate = estimates[segmentEnd] ?: break
        if (note.note == ShakuhachiNote.REST || note.note == ShakuhachiNote.PHRASE_END) break
        val currentIdentityIsCandidate =
          estimate.pitchTableAlternatives.any { alternative ->
            alternative.note == note.note && alternative.register == note.register
          }
        val candidateOptions =
          if (estimate.pitchTableAlternatives.size > 1 && currentIdentityIsCandidate) {
            hasAmbiguousEvent = true
            estimate.pitchTableAlternatives.map { alternative ->
              ShakuhachiPitchSequenceCandidate(
                note = alternative.note,
                register = alternative.register,
                midiPosition = frequencyToMidiPosition(alternative.referenceFrequencyHz),
              )
            }
          } else {
            val pitch =
              pitches.firstOrNull { candidate ->
                candidate.note == note.note && candidate.register == note.register
              } ?: break
            listOf(
              ShakuhachiPitchSequenceCandidate(
                note = pitch.note,
                register = pitch.register,
                midiPosition = frequencyToMidiPosition(pitch.frequency),
              ),
            )
          }
        observedMidiPositions.add(frequencyToMidiPosition(estimate.medianFrequencyHz))
        candidatesByEvent.add(candidateOptions)
        segmentEnd++
      }
      if (hasAmbiguousEvent) {
        val mappedSequence = ShakuhachiSequencePitchMapper.mapSequence(observedMidiPositions, candidatesByEvent)
        mappedSequence?.forEachIndexed { index, candidate ->
          val eventIndex = segmentStart + index
          mappedNotes[eventIndex] =
            mappedNotes[eventIndex].copy(note = candidate.note, register = candidate.register)
        }
      }
      segmentStart = if (segmentEnd == segmentStart) segmentStart + 1 else segmentEnd
    }
    return mappedNotes
  }

  private fun frequencyToMidiPosition(frequencyHz: Float): Double = 69.0 + semitoneDistanceFromA4(frequencyHz)

  private fun semitoneDistanceFromA4(frequencyHz: Float): Double = 12.0 * ln(frequencyHz.toDouble() / 440.0) / LN_TWO

  // Use only when the score is known to be an uninterrupted melody; normal transcription preserves interior rests.
  internal fun transcribeContinuousMelody(
    filePath: String,
    preferredLength: ShakuhachiLength,
    bpmOverride: Int? = null,
    multiPass: Boolean = false,
    disableVolumeDynamics: Boolean = false,
    cleanupMode: TranscriptionCleanupMode = TranscriptionCleanupMode.PRESERVE_EVENTS,
    lengthSelectionMode: TranscriptionLengthMode = TranscriptionLengthMode.AUTOMATIC,
  ): AudioTranscription {
    val transcription =
      transcribe(
        filePath = filePath,
        preferredLength = preferredLength,
        bpmOverride = bpmOverride,
        multiPass = multiPass,
        disableVolumeDynamics = disableVolumeDynamics,
        cleanupMode = cleanupMode,
        lengthSelectionMode = lengthSelectionMode,
      )
    val sourceNotes = mergeInternalRestGaps(transcription.notes)
    val pitches = ShakuhachiPitchDatabase.getPitchesWithRegister(transcription.length)
    val notePitchEstimates =
      estimateNotePitchIdentities(
        notes = sourceNotes,
        pitchContour = transcription.pitchContour,
        pitches = pitches,
        bpm = transcription.bpm,
        leadingSilenceMs = transcription.leadingSilenceMs,
      )
    return transcription.copy(
      notes = sourceNotes,
      notePitchEstimates = notePitchEstimates,
      untransposedNotes = mergeInternalRestGaps(transcription.untransposedNotes),
    )
  }

  internal fun mergeInternalRestGaps(notes: List<ShakuhachiNoteWithRegister>): List<ShakuhachiNoteWithRegister> {
    if (notes.size < 3) return notes
    val hasFollowingPitch = BooleanArray(notes.size)
    var followingPitch = false
    for (index in notes.lastIndex downTo 0) {
      hasFollowingPitch[index] = followingPitch
      val note = notes[index].note
      if (note != ShakuhachiNote.REST && note != ShakuhachiNote.PHRASE_END) followingPitch = true
    }

    val merged = ArrayList<ShakuhachiNoteWithRegister>(notes.size)
    notes.forEachIndexed { index, note ->
      val previous = merged.lastOrNull()
      if (
        note.note == ShakuhachiNote.REST &&
        previous != null &&
        previous.note != ShakuhachiNote.REST &&
        previous.note != ShakuhachiNote.PHRASE_END &&
        hasFollowingPitch[index]
      ) {
        merged[merged.lastIndex] =
          previous.copy(
            noteDuration = previous.noteDuration + note.noteDuration,
            measuredDurationMs =
              if (previous.measuredDurationMs != null && note.measuredDurationMs != null) {
                previous.measuredDurationMs + note.measuredDurationMs
              } else {
                null
              },
          )
      } else {
        merged.add(note)
      }
    }
    return merged
  }

  // Viterbi can label audible frames unvoiced while retaining a shakuhachi-compatible pitch candidate.
  internal fun restoreSupportedCandidates(
    frames: List<PyinPitchDetector.FrameResult>,
    supportedPitches: List<ShakuhachiPitchWithRegister>,
    minimumRecoveryRms: Float,
    sampleRate: Int,
  ) {
    frames.forEachIndexed { frameIndex, frame ->
      if (frame.signalRms < minimumRecoveryRms) {
        frame.selected = LOW_RMS_UNVOICED_CANDIDATE
      } else if (!isSupportedCandidate(frame.selected, supportedPitches)) {
        bestSupportedCandidate(frame.candidates, supportedPitches, MIN_STABLE_RECOVERY_PERIODICITY_EVIDENCE)
          ?.takeIf { candidate ->
            candidate.periodicityEvidence >= MIN_RESTORATION_PERIODICITY_EVIDENCE ||
              hasStableCandidateRecoveryRun(
                frames,
                frameIndex,
                supportedPitches,
                minimumRecoveryRms,
              )
          }?.let { candidate -> frame.selected = candidate }
      }
    }
    val decodedPath = frames.map { frame -> frame.selected }
    var index = 0
    while (index < frames.size) {
      if (isSupportedCandidate(decodedPath[index], supportedPitches)) {
        index++
        continue
      }
      val gapStart = index
      while (index < frames.size && !isSupportedCandidate(decodedPath[index], supportedPitches)) index++
      if (
        gapStart == 0 ||
        index == frames.size ||
        frames[index].startSample - frames[gapStart].startSample >
        sampleRate * MAX_AUDIBLE_PITCH_RECOVERY_GAP_MS / 1_000
      ) {
        continue
      }

      val leftCandidate = decodedPath[gapStart - 1]
      val rightCandidate = decodedPath[index]
      val leftPitchHz = leftCandidate.pitchHz
      val rightPitchHz = rightCandidate.pitchHz
      val quietGapAllowed =
        frames[index].startSample - frames[gapStart].startSample <= sampleRate * MAX_QUIET_PITCH_RECOVERY_GAP_MS / 1_000
      val samePitchContext =
        leftPitchHz != null &&
          rightPitchHz != null &&
          frames[gapStart - 1].signalRms >= minimumRecoveryRms &&
          frames[index].signalRms >= minimumRecoveryRms &&
          centsDistance(leftPitchHz, rightPitchHz) <= MAX_CENTS_DEVIATION
      val hasAnchorEvidence =
        leftCandidate.periodicityEvidence >= MIN_STABLE_RECOVERY_PERIODICITY_EVIDENCE &&
          rightCandidate.periodicityEvidence >= MIN_STABLE_RECOVERY_PERIODICITY_EVIDENCE
      val strongAnchors =
        leftCandidate.periodicityEvidence >= MIN_RESTORATION_PERIODICITY_EVIDENCE &&
          rightCandidate.periodicityEvidence >= MIN_RESTORATION_PERIODICITY_EVIDENCE
      val neighboringAnchors =
        leftPitchHz != null &&
          rightPitchHz != null &&
          centsDistance(leftPitchHz, rightPitchHz) <= MAX_WEAK_ANCHOR_TRANSITION_CENTS
      val canInferTransition = hasAnchorEvidence && (strongAnchors || neighboringAnchors)
      var inferredLeft: PyinPitchDetector.Candidate? = null
      var inferredRight: PyinPitchDetector.Candidate? = null
      for (frameIndex in gapStart until index) {
        val frame = frames[frameIndex]
        var recovered: PyinPitchDetector.Candidate? = null
        for (candidate in frame.candidates) {
          val pitchHz = candidate.pitchHz ?: continue
          if (!isSupportedCandidate(candidate, supportedPitches)) continue
          val matchesContext =
            samePitchContext &&
              (frame.signalRms >= minimumRecoveryRms || quietGapAllowed) &&
              centsDistance(pitchHz, leftPitchHz) <= MAX_CENTS_DEVIATION &&
              centsDistance(pitchHz, rightPitchHz) <= MAX_CENTS_DEVIATION
          val supportedByEvidence =
            frame.signalRms >= minimumRecoveryRms && candidate.periodicityEvidence >= MIN_STABLE_RECOVERY_PERIODICITY_EVIDENCE
          if ((matchesContext || supportedByEvidence) && (recovered == null || candidate.probability > recovered.probability)) {
            recovered = candidate
          }
        }
        if (recovered == null && canInferTransition && frame.signalRms >= minimumRecoveryRms) {
          if (frameIndex - gapStart < (index - gapStart) / 2.0) {
            if (inferredLeft == null) inferredLeft = leftCandidate.copy(probability = 0f, periodicityEvidence = 0f)
            recovered = inferredLeft
          } else {
            if (inferredRight == null) inferredRight = rightCandidate.copy(probability = 0f, periodicityEvidence = 0f)
            recovered = inferredRight
          }
        }
        if (recovered != null) frame.selected = recovered
      }
    }
  }

  private fun hasStableCandidateRecoveryRun(
    frames: List<PyinPitchDetector.FrameResult>,
    frameIndex: Int,
    supportedPitches: List<ShakuhachiPitchWithRegister>,
    minimumRecoveryRms: Float,
  ): Boolean {
    val lastWindowStart = frames.size - MIN_STABLE_CANDIDATE_RECOVERY_FRAMES
    val firstWindowStart = maxOf(0, frameIndex - MIN_STABLE_CANDIDATE_RECOVERY_FRAMES + 1)
    for (windowStart in firstWindowStart..minOf(frameIndex, lastWindowStart)) {
      val firstCandidate =
        bestSupportedCandidate(frames[windowStart].candidates, supportedPitches, MIN_STABLE_RECOVERY_PERIODICITY_EVIDENCE)
          ?.takeIf { frames[windowStart].signalRms >= minimumRecoveryRms }
          ?: continue
      val referencePitchHz = firstCandidate.pitchHz ?: continue
      var stableRun = true
      for (offset in 1 until MIN_STABLE_CANDIDATE_RECOVERY_FRAMES) {
        val nextFrame = frames[windowStart + offset]
        val nextCandidate = bestSupportedCandidate(nextFrame.candidates, supportedPitches, MIN_STABLE_RECOVERY_PERIODICITY_EVIDENCE)
        val nextPitchHz = nextCandidate?.pitchHz
        if (
          nextFrame.signalRms < minimumRecoveryRms ||
          nextPitchHz == null ||
          centsDistance(referencePitchHz, nextPitchHz) > MAX_STABLE_CANDIDATE_RECOVERY_CENTS
        ) {
          stableRun = false
          break
        }
      }
      if (stableRun) return true
    }
    return false
  }

  private fun isSupportedCandidate(
    candidate: PyinPitchDetector.Candidate,
    supportedPitches: List<ShakuhachiPitchWithRegister>,
  ): Boolean {
    val detected = candidate.pitchHz ?: return false
    return supportedPitches.any { pitch -> centsDistance(detected, pitch.frequency) <= MAX_CENTS_DEVIATION }
  }

  private fun bestSupportedCandidate(
    candidates: List<PyinPitchDetector.Candidate>,
    supportedPitches: List<ShakuhachiPitchWithRegister>,
    minimumPeriodicityEvidence: Float = 0f,
  ): PyinPitchDetector.Candidate? {
    var bestCandidate: PyinPitchDetector.Candidate? = null
    for (candidate in candidates) {
      if (candidate.periodicityEvidence < minimumPeriodicityEvidence) continue
      if (!isSupportedCandidate(candidate, supportedPitches)) continue
      if (bestCandidate == null || candidate.probability > bestCandidate.probability) bestCandidate = candidate
    }
    return bestCandidate
  }

  internal fun chooseLength(
    frames: List<PyinPitchDetector.FrameResult>,
    preferredLength: ShakuhachiLength,
    minimumRecoveryRms: Float = MIN_RECOVERY_RMS_FLOOR,
  ): ShakuhachiLength = chooseLengthSelection(frames, preferredLength, minimumRecoveryRms).length

  internal fun estimateRecordingTuning(
    frames: List<PyinPitchDetector.FrameResult>,
    length: ShakuhachiLength,
    minimumRecoveryRms: Float = MIN_RECOVERY_RMS_FLOOR,
  ): RecordingTuningEstimate? {
    val pitches = ShakuhachiPitchDatabase.getPitchesWithRegister(length)
    val nonMeriPitches = pitches.filter { pitch -> pitch.note.meriLevel == MeriLevel.NONE }
    val offsetsByPitch = mutableMapOf<Int, MutableList<Double>>()
    frames.forEach { frame ->
      if (frame.signalRms < minimumRecoveryRms) return@forEach
      val candidate = bestSupportedCandidate(frame.candidates, nonMeriPitches) ?: return@forEach
      val detectedHz = candidate.pitchHz ?: return@forEach
      val nearestPitch = nearestPitch(detectedHz, pitches) ?: return@forEach
      if (nearestPitch.note.meriLevel != MeriLevel.NONE) return@forEach

      val offsetCents = signedCentsDifference(detectedHz, nearestPitch.frequency)
      if (abs(offsetCents) > MAX_RECORDING_TUNING_CENTS) return@forEach
      val pitchKeyCents =
        (1_200.0 * ln(nearestPitch.frequency.toDouble()) / LN_TWO).roundToInt()
      offsetsByPitch.getOrPut(pitchKeyCents) { mutableListOf() }.add(offsetCents)
    }

    val stablePitchOffsets =
      offsetsByPitch.values
        .filter { offsets -> offsets.size >= MIN_STABLE_TUNING_FRAMES_PER_PITCH }
        .map(::median)
    if (stablePitchOffsets.size < MIN_STABLE_TUNED_PITCHES) return null
    val centralOffsetCents = median(stablePitchOffsets)
    val consensusOffsets =
      stablePitchOffsets.filter { offset ->
        abs(offset - centralOffsetCents) <= MAX_TUNING_OFFSET_DISAGREEMENT_CENTS
      }
    if (consensusOffsets.size < MIN_STABLE_TUNED_PITCHES) return null
    return RecordingTuningEstimate(median(consensusOffsets).toFloat(), consensusOffsets.size)
  }

  private fun chooseLengthSelection(
    frames: List<PyinPitchDetector.FrameResult>,
    preferredLength: ShakuhachiLength,
    minimumRecoveryRms: Float,
  ): LengthSelection {
    val fits = ShakuhachiLength.allLengths.map { length -> evaluateLengthFit(frames, length, minimumRecoveryRms) }
    val rankedFits =
      fits.sortedWith(
        compareByDescending<LengthFit> { fit -> fit.matchedFrameCount }
          .thenBy { fit -> fit.meanAbsolutePitchErrorCents ?: Double.POSITIVE_INFINITY },
      )
    val bestFit = rankedFits.first()
    val matchCountMargin =
      maxOf(1, (bestFit.totalVoicedFrameCount * LENGTH_SELECTION_MATCH_SHARE_MARGIN).roundToInt())
    val candidates =
      rankedFits.filter { fit ->
        bestFit.matchedFrameCount - fit.matchedFrameCount <= matchCountMargin &&
          (
            bestFit.meanAbsolutePitchErrorCents == null ||
              fit.meanAbsolutePitchErrorCents == null ||
              fit.meanAbsolutePitchErrorCents <= bestFit.meanAbsolutePitchErrorCents + LENGTH_SELECTION_ERROR_MARGIN_CENTS
          )
      }
    val isAmbiguous = candidates.size > 1
    val selectedFit =
      if (isAmbiguous) {
        candidates.firstOrNull { fit -> fit.length == preferredLength } ?: bestFit
      } else {
        bestFit
      }
    return LengthSelection(
      length = selectedFit.length,
      candidates = (if (isAmbiguous) candidates else listOf(bestFit)).map { fit -> fit.toCandidate() },
      isAmbiguous = isAmbiguous,
      recordingTuning = if (isAmbiguous) null else selectedFit.tuningEstimate,
    )
  }

  private fun evaluateKnownLength(
    frames: List<PyinPitchDetector.FrameResult>,
    length: ShakuhachiLength,
    minimumRecoveryRms: Float,
  ): LengthSelection {
    val fit = evaluateLengthFit(frames, length, minimumRecoveryRms)
    return LengthSelection(length, listOf(fit.toCandidate()), false, fit.tuningEstimate)
  }

  private fun evaluateLengthFit(
    frames: List<PyinPitchDetector.FrameResult>,
    length: ShakuhachiLength,
    minimumRecoveryRms: Float,
  ): LengthFit {
    val pitches = ShakuhachiPitchDatabase.getPitchesWithRegister(length)
    val tuningEstimate = estimateRecordingTuning(frames, length, minimumRecoveryRms)
    val tuningOffsetCents = tuningEstimate?.offsetCents?.toDouble() ?: 0.0
    var matchedFrameCount = 0
    var totalVoicedFrameCount = 0
    var totalAbsolutePitchErrorCents = 0.0
    frames.forEach { frame ->
      if (frame.signalRms < minimumRecoveryRms) return@forEach
      totalVoicedFrameCount++
      val match = bestTunedSupportedCandidate(frame.candidates, pitches, tuningOffsetCents) ?: return@forEach
      matchedFrameCount++
      totalAbsolutePitchErrorCents += match.absoluteErrorCents
    }
    return LengthFit(
      length = length,
      tuningEstimate = tuningEstimate,
      matchedFrameCount = matchedFrameCount,
      totalVoicedFrameCount = totalVoicedFrameCount,
      meanAbsolutePitchErrorCents =
        if (matchedFrameCount == 0) null else totalAbsolutePitchErrorCents / matchedFrameCount,
    )
  }

  private fun bestTunedSupportedCandidate(
    candidates: List<PyinPitchDetector.Candidate>,
    supportedPitches: List<ShakuhachiPitchWithRegister>,
    tuningOffsetCents: Double,
  ): TunedPitchMatch? {
    var bestMatch: TunedPitchMatch? = null
    for (candidate in candidates) {
      val match = tunedSupportedCandidate(candidate, supportedPitches, tuningOffsetCents) ?: continue
      if (
        bestMatch == null ||
        candidate.probability > bestMatch.candidate.probability ||
        (
          candidate.probability == bestMatch.candidate.probability &&
            match.absoluteErrorCents < bestMatch.absoluteErrorCents
        )
      ) {
        bestMatch = match
      }
    }
    return bestMatch
  }

  private fun tunedSupportedCandidate(
    candidate: PyinPitchDetector.Candidate?,
    supportedPitches: List<ShakuhachiPitchWithRegister>,
    tuningOffsetCents: Double,
  ): TunedPitchMatch? {
    val detectedHz = candidate?.pitchHz ?: return null
    var bestErrorCents = Double.POSITIVE_INFINITY
    for (pitch in supportedPitches) {
      val errorCents = abs(signedCentsDifference(detectedHz, pitch.frequency) - tuningOffsetCents)
      if (errorCents <= MAX_CENTS_DEVIATION && errorCents < bestErrorCents) {
        bestErrorCents = errorCents
      }
    }
    return if (bestErrorCents.isFinite()) TunedPitchMatch(candidate, bestErrorCents) else null
  }

  private fun nearestPitch(
    frequency: Float,
    pitches: List<ShakuhachiPitchWithRegister>,
  ): ShakuhachiPitchWithRegister? {
    var nearest: ShakuhachiPitchWithRegister? = null
    var nearestError = Double.POSITIVE_INFINITY
    for (pitch in pitches) {
      val error = centsDistance(frequency, pitch.frequency)
      if (error < nearestError) {
        nearest = pitch
        nearestError = error
      }
    }
    return nearest
  }

  private fun signedCentsDifference(
    detectedHz: Float,
    referenceHz: Float,
  ): Double = 1_200.0 * ln(detectedHz.toDouble() / referenceHz.toDouble()) / LN_TWO

  private fun median(values: List<Double>): Double {
    val sorted = values.sorted()
    val middle = sorted.size / 2
    return if (sorted.size % 2 == 0) {
      (sorted[middle - 1] + sorted[middle]) / 2.0
    } else {
      sorted[middle]
    }
  }

  private data class TunedPitchMatch(
    val candidate: PyinPitchDetector.Candidate,
    val absoluteErrorCents: Double,
  )

  private data class LengthFit(
    val length: ShakuhachiLength,
    val tuningEstimate: RecordingTuningEstimate?,
    val matchedFrameCount: Int,
    val totalVoicedFrameCount: Int,
    val meanAbsolutePitchErrorCents: Double?,
  ) {
    fun toCandidate() =
      TranscriptionLengthCandidate(
        length = length,
        matchedFrameCount = matchedFrameCount,
        totalVoicedFrameCount = totalVoicedFrameCount,
        meanAbsolutePitchErrorCents = meanAbsolutePitchErrorCents?.toFloat(),
        recordingTuning = tuningEstimate,
      )
  }

  private data class LengthSelection(
    val length: ShakuhachiLength,
    val candidates: List<TranscriptionLengthCandidate>,
    val isAmbiguous: Boolean,
    val recordingTuning: RecordingTuningEstimate?,
  )

  private class CandidateSequenceDetector(
    private val frames: List<PyinPitchDetector.FrameResult>,
    recordingTuningCents: Float,
    private val analysisFrameSizeSamples: Int,
    private val totalSamples: Int,
    private val modulatedSustainFrames: BooleanArray,
  ) : PitchDetector {
    private val pitchNormalization = exp(-recordingTuningCents * LN_TWO / 1_200.0).toFloat()
    private var index = 0

    override fun detectPitch(
      samples: FloatArray,
      sampleRate: Int,
    ): PitchDetector.PitchResult {
      val frameIndex = index++
      val frame = frames.getOrNull(frameIndex)
      val selected = frame?.selected
      val availableSamples =
        frame?.let { result -> minOf(analysisFrameSizeSamples, totalSamples - result.startSample) } ?: 0
      val analysisTimeMs =
        frame?.let { result -> (result.startSample.toLong() + availableSamples / 2L) * 1000L / sampleRate }
      return PitchDetector.PitchResult(
        pitch = selected?.pitchHz?.times(pitchNormalization),
        confidence = selected?.probability ?: 0f,
        timestamp =
          frame
            ?.startSample
            ?.toLong()
            ?.times(1000L)
            ?.div(sampleRate) ?: 0L,
        analysisTimeMs = analysisTimeMs,
        continuesModulatedSustain = frameIndex < modulatedSustainFrames.size && modulatedSustainFrames[frameIndex],
      )
    }

    override fun detectPitch(
      samples: FloatArray,
      sampleRate: Int,
      minFrequencyHz: Float,
      maxFrequencyHz: Float,
    ): PitchDetector.PitchResult = detectPitch(samples, sampleRate)

    override fun reset() {
      index = 0
    }
  }

  private companion object {
    const val ANALYSIS_REFERENCE_SAMPLE_RATE = AudioTranscriptionAnalysisGeometry.REFERENCE_SAMPLE_RATE
    const val ANALYSIS_FRAME_SIZE = AudioTranscriptionAnalysisGeometry.FRAME_SIZE_SAMPLES
    const val ANALYSIS_HOP_SIZE = AudioTranscriptionAnalysisGeometry.HOP_SIZE_SAMPLES
    const val MIN_ANALYSIS_FRAME_SIZE = 128
    const val MAX_CENTS_DEVIATION = 80.0
    const val MAX_RECORDING_TUNING_CENTS = 40.0
    const val MAX_TUNING_OFFSET_DISAGREEMENT_CENTS = 15.0
    const val MIN_STABLE_TUNING_FRAMES_PER_PITCH = 4
    const val MIN_STABLE_TUNED_PITCHES = 3
    const val MAX_QUIET_PITCH_RECOVERY_GAP_MS = 100
    const val LN_TWO = 0.6931471805599453

    fun scaleAnalysisSamples(
      samples: Int,
      sampleRate: Int,
    ): Int = (samples * sampleRate.toDouble() / ANALYSIS_REFERENCE_SAMPLE_RATE).roundToInt()

    fun centsDistance(
      detectedHz: Float,
      referenceHz: Float,
    ): Double = abs(1200.0 * ln(detectedHz.toDouble() / referenceHz.toDouble()) / ln(2.0))
  }
}
