package com.shaku.hero.screening

import com.shaku.hero.audio.PyinPitchDetector
import kotlin.math.ceil
import kotlin.math.sqrt

const val SCREENING_POLICY_VERSION = "solo-screening-v1-unvalidated"

private const val SAMPLE_RATE_HZ = 16_000
private const val WINDOW_SIZE_SAMPLES = 15_360
private const val HOP_SIZE_SAMPLES = 7_680
private const val ACTIVE_RMS_THRESHOLD = 0.002f
private const val WIND_EVENT_THRESHOLD = 0.45f
private const val ACCOMPANIMENT_EVENT_THRESHOLD = 0.40f
private const val POLYPHONY_THRESHOLD = 0.30f
private const val MAX_SOLO_POLYPHONY_FRACTION = 0.10f
private const val MIN_SOLO_VOICED_FRACTION = 0.75f
private const val SOLO_WINDOW_SHARE = 0.75f
private const val MIXED_WINDOW_SHARE = 0.25f
private const val MIN_MUSIC_EVENT_THRESHOLD = 0.45f
private const val MIN_SECONDARY_CANDIDATE_SCORE = 0.12f

/** YAMNet scores for the generic AudioSet labels used by the conservative screening policy. */
data class AudioEventScores(
  val flute: Float,
  val windInstrument: Float,
  val singing: Float,
  val speech: Float,
  val pluckedStringInstrument: Float,
  val percussion: Float,
  val music: Float,
)

interface AudioEventClassifier {
  val modelVersion: String

  /** Classifies one mono, normalized 0.96-second window sampled at 16 kHz. */
  fun classifyWindow(samples: FloatArray): AudioEventScores
}

enum class ScreeningDecision {
  SOLO_LIKELY,
  MIXED,
  UNCERTAIN,
}

data class AudioScreeningWindow(
  val startMs: Long,
  val active: Boolean,
  val rms: Float,
  val eventScores: AudioEventScores,
  val voicedFrameFraction: Float,
  val multiPitchFrameFraction: Float,
  val reasonCodes: List<String>,
)

data class AudioActiveSpan(
  val startMs: Long,
  val endMs: Long,
)

data class AudioScreeningResult(
  val contentHash: String,
  val durationMs: Long,
  val modelVersion: String,
  val policyVersion: String,
  val decision: ScreeningDecision,
  val reasonCodes: List<String>,
  val meanActiveEventScores: AudioEventScores?,
  val activeWindowCount: Int,
  val activeSpans: List<AudioActiveSpan>,
  val windows: List<AudioScreeningWindow>,
)

/**
 * Combines generic YAMNet event evidence with acoustic periodicity and multi-pitch evidence.
 * Scores and thresholds remain provisional until screening-specific held-out validation.
 */
class AudioScreeningAnalyzer(
  private val eventClassifier: AudioEventClassifier,
) {
  private val pitchDetector = PyinPitchDetector(maxCandidatesPerFrame = 5)

  fun analyze(
    samples16k: FloatArray,
    contentHash: String,
  ): AudioScreeningResult {
    require(contentHash.matches(Regex("[0-9a-f]{64}"))) { "contentHash must be a lowercase SHA-256 hex digest." }
    if (samples16k.isEmpty()) {
      return AudioScreeningResult(
        contentHash = contentHash,
        durationMs = 0L,
        modelVersion = eventClassifier.modelVersion,
        policyVersion = SCREENING_POLICY_VERSION,
        decision = ScreeningDecision.UNCERTAIN,
        reasonCodes = listOf("NO_AUDIO"),
        meanActiveEventScores = null,
        activeWindowCount = 0,
        activeSpans = emptyList(),
        windows = emptyList(),
      )
    }

    val windowCount =
      1 +
        ceil(
          (samples16k.size - WINDOW_SIZE_SAMPLES).coerceAtLeast(0).toDouble() / HOP_SIZE_SAMPLES,
        ).toInt()
    val windows = ArrayList<AudioScreeningWindow>(windowCount)
    val activeScores = ArrayList<AudioEventScores>(windowCount)
    val spectralPitchAnalyzer = SpectralMultiPitchAnalyzer()
    for (windowIndex in 0 until windowCount) {
      val startSample = windowIndex * HOP_SIZE_SAMPLES
      val validSampleCount = (samples16k.size - startSample).coerceAtMost(WINDOW_SIZE_SAMPLES)
      val samples = FloatArray(WINDOW_SIZE_SAMPLES)
      samples16k.copyInto(samples, endIndex = startSample + validSampleCount, startIndex = startSample)
      val rms = calculateRms(samples, validSampleCount)
      val active = rms >= ACTIVE_RMS_THRESHOLD
      val eventScores = eventClassifier.classifyWindow(samples)
      val pitchEvidence =
        if (active) {
          analyzePitchEvidence(samples, spectralPitchAnalyzer)
        } else {
          PitchEvidence(0f, 0f)
        }
      val windowReasons = reasonCodesForWindow(active, eventScores, pitchEvidence)
      windows.add(
        AudioScreeningWindow(
          startMs = startSample.toLong() * 1000L / SAMPLE_RATE_HZ,
          active = active,
          rms = rms,
          eventScores = eventScores,
          voicedFrameFraction = pitchEvidence.voicedFrameFraction,
          multiPitchFrameFraction = pitchEvidence.multiPitchFrameFraction,
          reasonCodes = windowReasons,
        ),
      )
      if (active) activeScores.add(eventScores)
    }

    val meanScores = activeScores.takeIf { it.isNotEmpty() }?.let(::meanScores)
    val decision = decide(windows)
    val decisionReasons = reasonCodesForDecision(decision, activeScores.size)
    val durationMs = samples16k.size.toLong() * 1000L / SAMPLE_RATE_HZ
    return AudioScreeningResult(
      contentHash = contentHash,
      durationMs = durationMs,
      modelVersion = eventClassifier.modelVersion,
      policyVersion = SCREENING_POLICY_VERSION,
      decision = decision,
      reasonCodes = decisionReasons,
      meanActiveEventScores = meanScores,
      activeWindowCount = activeScores.size,
      activeSpans = groupActiveSpans(windows, durationMs),
      windows = windows,
    )
  }

  private fun analyzePitchEvidence(
    samples: FloatArray,
    spectralPitchAnalyzer: SpectralMultiPitchAnalyzer,
  ): PitchEvidence {
    val frames = pitchDetector.analyze(samples, SAMPLE_RATE_HZ, hopSizeSamples = 2_048)
    var voicedFrames = 0
    var multiPitchFrames = 0
    for (frame in frames) {
      val fundamentalHz = frame.selected.pitchHz ?: continue
      voicedFrames++
      val hasIndependentCandidate =
        frame.candidates.any { candidate ->
          val candidateHz = candidate.pitchHz ?: return@any false
          candidateHz != fundamentalHz &&
            candidate.probability >= MIN_SECONDARY_CANDIDATE_SCORE &&
            candidate.probability >= frame.selected.probability * 0.2f &&
            !isHarmonicPitchPair(fundamentalHz, candidateHz)
        }
      if (hasIndependentCandidate) multiPitchFrames++
    }
    val pYinMultiPitchFraction = if (voicedFrames == 0) 0f else multiPitchFrames.toFloat() / voicedFrames
    val voicedFrameFraction = if (frames.isEmpty()) 0f else voicedFrames.toFloat() / frames.size
    val spectralMultiPitchFraction =
      if (voicedFrameFraction >= 0.5f) {
        spectralPitchAnalyzer.multiPitchFrameFraction(samples)
      } else {
        0f
      }
    return PitchEvidence(
      voicedFrameFraction = voicedFrameFraction,
      multiPitchFrameFraction = maxOf(pYinMultiPitchFraction, spectralMultiPitchFraction),
    )
  }

  private fun reasonCodesForWindow(
    active: Boolean,
    eventScores: AudioEventScores,
    pitchEvidence: PitchEvidence,
  ): List<String> {
    if (!active) return listOf("INACTIVE_AUDIO")
    val reasons = ArrayList<String>(3)
    if (maxOf(eventScores.flute, eventScores.windInstrument) >= WIND_EVENT_THRESHOLD) reasons.add("WIND_EVENT_SUPPORT")
    if (pitchEvidence.voicedFrameFraction >= MIN_SOLO_VOICED_FRACTION) reasons.add("STABLE_PERIODIC_AUDIO")
    if (pitchEvidence.multiPitchFrameFraction >= POLYPHONY_THRESHOLD) reasons.add("MULTI_PITCH_EVIDENCE")
    if (hasAccompanimentEvidence(eventScores)) reasons.add("ACCOMPANIMENT_EVENT_SUPPORT")
    if (reasons.isEmpty()) reasons.add("INSUFFICIENT_WINDOW_EVIDENCE")
    return reasons
  }

  private fun decide(windows: List<AudioScreeningWindow>): ScreeningDecision {
    val activeWindows = windows.filter { it.active }
    if (activeWindows.isEmpty()) return ScreeningDecision.UNCERTAIN
    val mixedWindowCount = activeWindows.count(::hasMixedEvidence)
    if (mixedWindowCount.toFloat() / activeWindows.size >= MIXED_WINDOW_SHARE) return ScreeningDecision.MIXED
    val soloWindowCount = activeWindows.count(::hasSoloEvidence)
    if (soloWindowCount.toFloat() / activeWindows.size >= SOLO_WINDOW_SHARE) return ScreeningDecision.SOLO_LIKELY
    return ScreeningDecision.UNCERTAIN
  }

  private fun hasSoloEvidence(window: AudioScreeningWindow): Boolean =
    maxOf(window.eventScores.flute, window.eventScores.windInstrument) >= WIND_EVENT_THRESHOLD &&
      window.voicedFrameFraction >= MIN_SOLO_VOICED_FRACTION &&
      window.multiPitchFrameFraction <= MAX_SOLO_POLYPHONY_FRACTION &&
      !hasAccompanimentEvidence(window.eventScores)

  private fun hasMixedEvidence(window: AudioScreeningWindow): Boolean {
    val windEvidence = maxOf(window.eventScores.flute, window.eventScores.windInstrument) >= 0.2f
    val supportedMultiPitch =
      window.multiPitchFrameFraction >= POLYPHONY_THRESHOLD &&
        (windEvidence || window.eventScores.music >= MIN_MUSIC_EVENT_THRESHOLD)
    val windWithAccompaniment = windEvidence && hasAccompanimentEvidence(window.eventScores)
    return supportedMultiPitch || windWithAccompaniment
  }

  private fun hasAccompanimentEvidence(scores: AudioEventScores): Boolean =
    maxOf(scores.singing, scores.speech, scores.pluckedStringInstrument, scores.percussion) >= ACCOMPANIMENT_EVENT_THRESHOLD

  private fun reasonCodesForDecision(
    decision: ScreeningDecision,
    activeWindowCount: Int,
  ): List<String> =
    when {
      activeWindowCount == 0 -> listOf("NO_ACTIVE_AUDIO")
      decision == ScreeningDecision.SOLO_LIKELY -> listOf("MONOPHONIC_WIND_EVIDENCE")
      decision == ScreeningDecision.MIXED -> listOf("MIXED_EVENT_OR_MULTI_PITCH_EVIDENCE")
      else -> listOf("INSUFFICIENT_OR_CONFLICTING_EVIDENCE")
    }

  private fun groupActiveSpans(
    windows: List<AudioScreeningWindow>,
    durationMs: Long,
  ): List<AudioActiveSpan> {
    val spans = ArrayList<AudioActiveSpan>()
    var activeStartMs: Long? = null
    var activeEndMs = 0L
    for (window in windows) {
      if (window.active) {
        if (activeStartMs == null) activeStartMs = window.startMs
        activeEndMs = (window.startMs + WINDOW_SIZE_SAMPLES * 1000L / SAMPLE_RATE_HZ).coerceAtMost(durationMs)
      } else if (activeStartMs != null) {
        spans.add(AudioActiveSpan(activeStartMs, activeEndMs))
        activeStartMs = null
      }
    }
    if (activeStartMs != null) spans.add(AudioActiveSpan(activeStartMs, activeEndMs))
    return spans
  }

  private fun meanScores(scores: List<AudioEventScores>): AudioEventScores {
    val scale = 1f / scores.size
    return AudioEventScores(
      flute = scores.sumOf { it.flute.toDouble() }.toFloat() * scale,
      windInstrument = scores.sumOf { it.windInstrument.toDouble() }.toFloat() * scale,
      singing = scores.sumOf { it.singing.toDouble() }.toFloat() * scale,
      speech = scores.sumOf { it.speech.toDouble() }.toFloat() * scale,
      pluckedStringInstrument = scores.sumOf { it.pluckedStringInstrument.toDouble() }.toFloat() * scale,
      percussion = scores.sumOf { it.percussion.toDouble() }.toFloat() * scale,
      music = scores.sumOf { it.music.toDouble() }.toFloat() * scale,
    )
  }

  private fun calculateRms(
    samples: FloatArray,
    validSampleCount: Int,
  ): Float {
    if (validSampleCount == 0) return 0f
    var power = 0.0
    for (index in 0 until validSampleCount) {
      val sample = samples[index].toDouble()
      power += sample * sample
    }
    return sqrt(power / validSampleCount).toFloat()
  }

  private data class PitchEvidence(
    val voicedFrameFraction: Float,
    val multiPitchFrameFraction: Float,
  )
}
