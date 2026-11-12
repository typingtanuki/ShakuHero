package com.shaku.hero.audio

import com.shaku.hero.data.AudioFileReader
import com.shaku.hero.data.AudioStreamInfo
import com.shaku.hero.data.MeriLevel
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiPitchDatabase
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class AudioFileTranscriberTest {
  @Test
  fun keepsRaw180BpmEstimateSeparateFromTranscriptionRangeClamp() {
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
          ) {
            onInfo(AudioStreamInfo(sampleRate, channels = 1, durationMs = samples.size * 1000L / sampleRate))
            onSamples(samples)
          }
        },
      )
    val transcription = transcriber.transcribe("beat-annotated-180-bpm.wav", ShakuhachiLength.L_1_8)
    val rawTempoError = abs(tempoEstimate.bpm - expectedBpm)
    val usedTempoError = abs(transcription.bpm - expectedBpm)
    val halfOrDoubleTime =
      abs(tempoEstimate.bpm - expectedBpm / 2) <= 3 || abs(tempoEstimate.bpm - expectedBpm * 2) <= 3

    println(
      "Beat-annotated transcription tempo: expected=$expectedBpm BPM, raw=${tempoEstimate.bpm} BPM " +
        "(error=$rawTempoError BPM, confidence=${"%.3f".format(tempoEstimate.confidence)}), " +
        "used=${transcription.bpm} BPM (error=$usedTempoError BPM), halfOrDouble=$halfOrDoubleTime",
    )
    assertTrue(rawTempoError <= 3, "Raw tempo error was $rawTempoError BPM.")
    assertTrue(tempoEstimate.confidence >= 0.2f)
    assertEquals(120, transcription.bpm)
    assertTrue(!halfOrDoubleTime, "Raw tempo should not be classified at half or double the annotated beat.")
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
  fun lengthSelectionUsesSupportedCandidatesOnlyAboveRecoveryFloor() {
    val pitchSets =
      ShakuhachiLength.allLengths.map { length ->
        length to
          ShakuhachiPitchDatabase
            .getPitchesWithRegister(length)
            .filter { pitch -> pitch.note.meriLevel == MeriLevel.NONE }
      }
    val target =
      pitchSets
        .asSequence()
        .flatMap { entry -> entry.second.asSequence().map { pitch -> entry.first to pitch } }
        .firstOrNull { candidate ->
          pitchSets.count { entry ->
            entry.second.any { pitch ->
              kotlin.math.abs(
                1_200.0 * kotlin.math.ln(candidate.second.frequency / pitch.frequency) / kotlin.math.ln(2.0),
              ) <= 80.0
            }
          } == 1
        } ?: error("Expected one shakuhachi pitch to uniquely identify a length")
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
  ): AudioTranscription =
    AudioFileTranscriber(
      object : AudioFileReader {
        override fun streamAudioFile(
          path: String,
          onInfo: (AudioStreamInfo) -> Unit,
          onSamples: (FloatArray) -> Unit,
        ) {
          onInfo(AudioStreamInfo(sampleRate, channels = 1, durationMs = durationMs))
          onSamples(samples)
        }
      },
    ).transcribe("memory.wav", preferredLength, bpmOverride = 80, disableVolumeDynamics = disableVolumeDynamics)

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
