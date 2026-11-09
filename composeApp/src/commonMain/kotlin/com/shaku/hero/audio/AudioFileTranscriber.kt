package com.shaku.hero.audio

import com.shaku.hero.data.AudioFileReader
import com.shaku.hero.data.MeriLevel
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiPitchDatabase
import com.shaku.hero.data.ShakuhachiPitchWithRegister
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlin.math.abs
import kotlin.math.ln

data class AudioTranscription(
  val notes: List<ShakuhachiNoteWithRegister>,
  val bpm: Int,
  val length: ShakuhachiLength,
  val meanPitchConfidence: Float,
)

class AudioFileTranscriber(
  private val audioFileReader: AudioFileReader,
) {
  fun transcribe(
    filePath: String,
    preferredLength: ShakuhachiLength,
    bpmOverride: Int? = null,
    multiPass: Boolean = false,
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
    val bpm =
      bpmOverride?.also {
        require(it in FluteTranscriptionEngine.TranscriptionConfig.MIN_BPM..FluteTranscriptionEngine.TranscriptionConfig.MAX_BPM)
      } ?: TempoDetector
        .bpmOrDefault(tempoSession?.finish())
        .coerceIn(
          FluteTranscriptionEngine.TranscriptionConfig.MIN_BPM,
          FluteTranscriptionEngine.TranscriptionConfig.MAX_BPM,
        )
    val audioSamples = if (sampleCount == samples.size) samples else samples.copyOf(sampleCount)
    val pyinDetector = PyinPitchDetector(frameSizeSamples = ANALYSIS_FRAME_SIZE)
    val candidateFrames = pyinDetector.analyze(audioSamples, sampleRate, ANALYSIS_HOP_SIZE)
    val selectedLength = chooseLength(candidateFrames, preferredLength)
    val supportedPitches = ShakuhachiPitchDatabase.getPitchesWithRegister(selectedLength)
    var confidenceTotal = 0.0
    var confidentFrameCount = 0
    candidateFrames.forEach { frame ->
      val observedCandidate =
        if (frame.signalRms >= MIN_RECOVERY_RMS) {
          bestSupportedCandidate(frame.candidates, supportedPitches)
        } else {
          null
        }
      if (observedCandidate != null) {
        confidenceTotal += observedCandidate.probability
        confidentFrameCount++
      }
    }
    restoreSupportedCandidates(candidateFrames, supportedPitches)
    // pYIN has its own voiced/unvoiced decoding; its posterior is not calibrated to the live YIN threshold.
    val session =
      FluteTranscriptionEngine(
        pitchDetector = CandidateSequenceDetector(candidateFrames),
        minConfidence = 0f,
        filterPlayerArticulations = true,
      ).createSession(
        FluteTranscriptionEngine.TranscriptionConfig(length = selectedLength, bpm = bpm, multiPass = multiPass),
        sampleRate,
        audioSamples.size * 1000L / sampleRate,
      )
    session.addSamples(audioSamples)
    return AudioTranscription(
      notes = session.finish(),
      bpm = bpm,
      length = selectedLength,
      meanPitchConfidence = if (confidentFrameCount == 0) 0f else (confidenceTotal / confidentFrameCount).toFloat(),
    )
  }

  // Use only when the score is known to be an uninterrupted melody; normal transcription preserves interior rests.
  internal fun transcribeContinuousMelody(
    filePath: String,
    preferredLength: ShakuhachiLength,
    bpmOverride: Int? = null,
    multiPass: Boolean = false,
  ): AudioTranscription {
    val transcription = transcribe(filePath, preferredLength, bpmOverride, multiPass)
    return transcription.copy(notes = mergeInternalRestGaps(transcription.notes))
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
  private fun restoreSupportedCandidates(
    frames: List<PyinPitchDetector.FrameResult>,
    supportedPitches: List<ShakuhachiPitchWithRegister>,
  ) {
    frames.forEach { frame ->
      if (
        frame.signalRms >= MIN_RECOVERY_RMS &&
        !isSupportedCandidate(frame.selected, supportedPitches)
      ) {
        bestSupportedCandidate(frame.candidates, supportedPitches)?.let { candidate -> frame.selected = candidate }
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
      if (gapStart == 0 || index == frames.size) continue

      val leftCandidate = decodedPath[gapStart - 1]
      val rightCandidate = decodedPath[index]
      for (frameIndex in gapStart until index) {
        val frame = frames[frameIndex]
        val candidate = bestSupportedCandidate(frame.candidates, supportedPitches)
        val recoveredCandidate =
          candidate?.takeIf { frame.signalRms >= MIN_RECOVERY_RMS }
            ?: if (frame.signalRms >= MIN_RECOVERY_RMS) {
              val progress = (frameIndex - gapStart + 0.5) / (index - gapStart)
              if (leftCandidate.pitchHz == rightCandidate.pitchHz || progress < 0.5) leftCandidate else rightCandidate
            } else {
              null
            }
        if (recoveredCandidate != null) frame.selected = recoveredCandidate
      }
    }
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
  ): PyinPitchDetector.Candidate? {
    var bestCandidate: PyinPitchDetector.Candidate? = null
    for (candidate in candidates) {
      if (!isSupportedCandidate(candidate, supportedPitches)) continue
      if (bestCandidate == null || candidate.probability > bestCandidate.probability) bestCandidate = candidate
    }
    return bestCandidate
  }

  private fun chooseLength(
    frames: List<PyinPitchDetector.FrameResult>,
    preferredLength: ShakuhachiLength,
  ): ShakuhachiLength {
    if (frames.isEmpty()) return preferredLength
    return ShakuhachiLength.allLengths.maxWithOrNull(
      compareBy<ShakuhachiLength> { length ->
        val nonMeriPitches =
          ShakuhachiPitchDatabase
            .getPitchesWithRegister(length)
            .filter { pitch -> pitch.note.meriLevel == MeriLevel.NONE }
        frames.count { frame ->
          frame.candidates.any { candidate ->
            val detected = candidate.pitchHz ?: return@any false
            nonMeriPitches.any { pitch -> centsDistance(detected, pitch.frequency) <= MAX_CENTS_DEVIATION }
          }
        }
      }.thenBy { length -> if (length == preferredLength) 1 else 0 },
    ) ?: preferredLength
  }

  private class CandidateSequenceDetector(
    private val frames: List<PyinPitchDetector.FrameResult>,
  ) : PitchDetector {
    private var index = 0

    override fun detectPitch(
      samples: FloatArray,
      sampleRate: Int,
    ): PitchDetector.PitchResult {
      val frame = frames.getOrNull(index++)
      val selected = frame?.selected
      return PitchDetector.PitchResult(
        selected?.pitchHz,
        selected?.probability ?: 0f,
        frame
          ?.startSample
          ?.toLong()
          ?.times(1000L)
          ?.div(sampleRate) ?: 0L,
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
    const val ANALYSIS_FRAME_SIZE = 4_096
    const val ANALYSIS_HOP_SIZE = 512
    const val MAX_CENTS_DEVIATION = 80.0
    const val MIN_RECOVERY_RMS = 0.005f

    fun centsDistance(
      detectedHz: Float,
      referenceHz: Float,
    ): Double = abs(1200.0 * ln(detectedHz.toDouble() / referenceHz.toDouble()) / ln(2.0))
  }
}
