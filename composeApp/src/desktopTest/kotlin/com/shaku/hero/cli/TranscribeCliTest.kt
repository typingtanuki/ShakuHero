package com.shaku.hero.cli

import com.shaku.hero.audio.AudioTranscription
import com.shaku.hero.audio.TranscriptionLengthCandidate
import com.shaku.hero.audio.TranscriptionLengthMode
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TranscribeCliTest {
  @Test
  fun disableVolumeFlagIsParsed() {
    val parsed = TranscribeCli.parseArgs(arrayOf("input.wav", "output.txt", "--disable-volume"))

    assertEquals("input.wav", parsed.inputPath)
    assertEquals("output.txt", parsed.outputPath)
    assertTrue(parsed.disableVolume)
    assertFalse(TranscribeCli.parseArgs(arrayOf("input.wav", "output.txt")).disableVolume)
  }

  @Test
  fun multiPassFlagIsParsed() {
    val parsed = TranscribeCli.parseArgs(arrayOf("input.wav", "output.txt", "--multi-pass"))

    assertEquals("input.wav", parsed.inputPath)
    assertEquals("output.txt", parsed.outputPath)
    assertTrue(parsed.multiPass)
    assertFalse(TranscribeCli.parseArgs(arrayOf("input.wav", "output.txt")).multiPass)
  }

  @Test
  fun continuousMelodyFlagIsParsed() {
    val parsed = TranscribeCli.parseArgs(arrayOf("input.wav", "output.txt", "--continuous-melody"))

    assertEquals("input.wav", parsed.inputPath)
    assertEquals("output.txt", parsed.outputPath)
    assertTrue(parsed.continuousMelody)
    assertFalse(TranscribeCli.parseArgs(arrayOf("input.wav", "output.txt")).continuousMelody)
  }

  @Test
  fun lengthSelectionDefaultsToAutomaticAndExplicitLengthIsKnown() {
    val automatic = TranscribeCli.parseArgs(arrayOf("input.wav", "output.txt"))
    val explicit = TranscribeCli.parseArgs(arrayOf("input.wav", "output.txt", "--length", "L_2_4"))
    val overridden = TranscribeCli.parseArgs(arrayOf("input.wav", "output.txt", "--length", "L_2_4", "--auto-length"))

    assertEquals(TranscriptionLengthMode.AUTOMATIC, automatic.lengthSelectionMode)
    assertEquals(ShakuhachiLength.L_2_4, explicit.length)
    assertEquals(TranscriptionLengthMode.KNOWN_LENGTH, explicit.lengthSelectionMode)
    assertEquals(TranscriptionLengthMode.AUTOMATIC, overridden.lengthSelectionMode)
  }

  @Test
  fun reportsCandidateMetricsSeparatelyAndDoesNotGateOnAnUncalibratedScore() {
    val candidates =
      listOf(ShakuhachiLength.L_1_8, ShakuhachiLength.L_2_4).map { length ->
        TranscriptionLengthCandidate(
          length = length,
          matchedFrameCount = 1,
          totalVoicedFrameCount = 2,
          meanAbsolutePitchErrorCents = null,
          recordingTuning = null,
        )
      }
    val transcription =
      AudioTranscription(
        notes =
          listOf(
            ShakuhachiNoteWithRegister(
              note = ShakuhachiNote.RO,
              register = ShakuhachiRegister.OTSU,
              noteDuration = 1,
            ),
          ),
        bpm = 80,
        length = ShakuhachiLength.L_1_8,
        meanSupportedCandidateScore = 0.1f,
        supportedPitchFrameCoverage = 0.2f,
        lengthCandidates = candidates,
        lengthIsAmbiguous = true,
      )

    val summary = TranscribeCli.formatAudioMetrics(transcription)

    assertTrue(summary.contains("Mean supported-candidate score per above-threshold frame: 0.100"))
    assertTrue(summary.contains("Supported-pitch frame coverage: 20.00% of above-threshold frames"))
    assertTrue(summary.contains("Length inference ambiguous: true"))
    assertTrue(summary.contains("Plausible lengths: 1.8 shaku, 2.4 shaku"))
    assertEquals(0, TranscribeCli.audioTranscriptionExitCode(transcription))
    assertEquals(1, TranscribeCli.audioTranscriptionExitCode(transcription.copy(notes = emptyList())))
  }

  @Test
  fun disableVolumeOmitsStartingLevelAndFadeMarkersFromNotation() {
    val note =
      ShakuhachiNoteWithRegister(
        note = ShakuhachiNote.RO,
        register = ShakuhachiRegister.OTSU,
        noteDuration = 4,
        volume = 0.5f,
        volumeFadeCount = 2,
      )

    assertEquals("5乙ロvv", TranscribeCli.notationForOutput(listOf(note), null, null, disableVolume = false))
    assertEquals("乙ロ", TranscribeCli.notationForOutput(listOf(note), null, null, disableVolume = true))
  }
}
