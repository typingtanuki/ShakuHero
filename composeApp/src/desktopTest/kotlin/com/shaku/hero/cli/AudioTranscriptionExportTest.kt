package com.shaku.hero.cli

import com.shaku.hero.audio.AudioImportPreprocessingReport
import com.shaku.hero.audio.AudioPreparationProfile
import com.shaku.hero.audio.AudioTranscription
import com.shaku.hero.audio.TempoEstimate
import com.shaku.hero.audio.TonePlayer
import com.shaku.hero.audio.TranscriptionLengthCandidate
import com.shaku.hero.data.AudioChannelSelection
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiPitchDatabase
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.SongNotationParser
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull

class AudioTranscriptionExportTest {
  @OptIn(ExperimentalCoroutinesApi::class)
  @Test
  fun renamedExportRetainsSourceEvidenceAndPlaysMeasuredTimingAtSelectedLength() =
    runTest {
      val directory = Files.createTempDirectory("transcription-export").toFile()
      try {
        val source = directory.resolve("original.wav")
        source.writeText("abc")
        val options =
          TranscribeCli.parseArgs(
            arrayOf(
              source.absolutePath,
              "output.txt",
              "--length",
              "L_2_4",
              "--auto-length",
              "--bpm",
              "105",
              "--multi-pass",
              "--continuous-melody",
              "--disable-volume",
              "--song",
              "Frozen take",
            ),
          )
        val notes =
          listOf(
            note(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, 37L, 0.9f),
            note(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, 41L, 0.2f),
            note(ShakuhachiNote.RO, ShakuhachiRegister.KAN, 73L, 0.8f),
            note(ShakuhachiNote.REST, ShakuhachiRegister.OTSU, 29L, null),
            note(ShakuhachiNote.TSU_M, ShakuhachiRegister.KAN, 31L, 0.1f),
            note(ShakuhachiNote.TSU_DM, ShakuhachiRegister.KAN, 33L, 0.8f),
          )
        val untransposedNotes =
          notes.mapIndexed { index, note ->
            note.copy(
              note =
                when (index) {
                  0, 1, 2 -> ShakuhachiNote.TSU_M
                  4 -> ShakuhachiNote.RE_M
                  5 -> ShakuhachiNote.TSU
                  else -> note.note
                },
            )
          }
        val transcription =
          AudioTranscription(
            notes = notes,
            bpm = 105,
            length = ShakuhachiLength.L_2_4,
            meanSupportedCandidateScore = 0.73f,
            supportedPitchFrameCoverage = 0.4f,
            leadingSilenceMs = 13L,
            lengthCandidates =
              listOf(
                TranscriptionLengthCandidate(ShakuhachiLength.L_2_4, 7, 10, 5f, null),
                TranscriptionLengthCandidate(ShakuhachiLength.L_1_8, 7, 10, 7f, null),
              ),
            lengthIsAmbiguous = true,
            sourceTempoEstimate = TempoEstimate(84, 0.7f),
            notationTranspositionSemitones = -2,
            untransposedNotes = untransposedNotes,
            audioPreparationReport =
              AudioImportPreprocessingReport(
                profile = AudioPreparationProfile.ANNOTATION_V1,
                sourceSampleCount = 1_000L,
                sourceSampleRate = 8_000,
                analysisSampleCount = 1_000,
                analysisSampleRate = 8_000,
                leadingBlankMs = 50L,
                trailingBlankMs = 20L,
                estimatedNoiseFloorRms = 0.01f,
                noiseGateThresholdRms = 0.02f,
                normalizationGain = 2f,
              ),
            audioChannelSelection = AudioChannelSelection.RIGHT,
          )
        val exported = AudioTranscriptionExport.song(transcription, options, source)
        val text = SongNotationParser.toSongText(exported)
        val renamed = directory.resolve("unrelated-name.txt")
        renamed.writeText(text)
        source.delete()
        val song = SongNotationParser.parseSongText(renamed.readText())
        val diagnostics = assertNotNull(song.transcriptionDiagnostics)

        assertEquals("Frozen take", song.title)
        assertEquals(105f, song.initialTempoBpm)
        assertEquals(ShakuhachiLength.L_2_4, song.recommendedLength)
        assertEquals(listOf(37L, 41L, 73L, 29L, 31L, 33L), song.notes.map { note -> note.measuredDurationMs })
        assertEquals(listOf(0.9f, 0.2f, 0.8f, null, 0.1f, 0.8f), song.notes.map { note -> note.transcriptionConfidence })
        assertEquals(AudioChannelSelection.RIGHT, diagnostics.audioChannelSelection)
        assertEquals(List(6) { 1f }, song.notes.map { note -> note.volume })
        assertEquals(List(6) { 0 }, song.notes.map { note -> note.volumeFadeCount })
        assertEquals("original.wav", diagnostics.sourceFileName)
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", diagnostics.sourceSha256)
        assertFalse(text.contains(directory.absolutePath))
        assertEquals("AUTOMATIC", diagnostics.lengthSelectionMode)
        assertEquals(ShakuhachiLength.L_2_4, diagnostics.preferredLength)
        assertEquals(105, diagnostics.bpmOverride)
        assertEquals(true, diagnostics.multiPass)
        assertEquals(true, diagnostics.continuousMelody)
        assertEquals(false, diagnostics.volumeDynamics)
        assertEquals("PRESERVE_EVENTS", diagnostics.cleanupMode)
        assertEquals(84, diagnostics.detectedSourceBpm)
        assertEquals(0.7f, diagnostics.sourceTempoConfidence)
        assertEquals(true, diagnostics.lengthIsAmbiguous)
        assertEquals(listOf(ShakuhachiLength.L_2_4, ShakuhachiLength.L_1_8), diagnostics.plausibleLengths)
        assertEquals(-2, diagnostics.notationTranspositionSemitones)
        assertEquals(listOf(2, 2, 14, null, 16, 15), diagnostics.untransposedIntervalsFromRo)
        assertEquals(0.73f, diagnostics.meanSupportedCandidateScore)
        assertEquals(0.4f, diagnostics.supportedPitchFrameCoverage)
        assertEquals(5, diagnostics.pitchedEventCount)
        assertEquals(1, diagnostics.restEventCount)
        assertEquals(2, diagnostics.meriEventCount)
        assertEquals(1, diagnostics.daiMeriEventCount)
        assertEquals(1, diagnostics.octaveTransitionCount)
        assertEquals(1, diagnostics.repeatedPitchEdgeCount)
        assertEquals(listOf(2, 5), diagnostics.uncertainEventNumbers)
        assertEquals(AudioPreparationProfile.ANNOTATION_V1, diagnostics.audioPreparationReport?.profile)
        assertEquals(50L, diagnostics.audioPreparationReport?.leadingBlankMs)

        val player = RecordingTonePlayer { testScheduler.currentTime }
        NotationSongPlayer.play(song, PlayNotationCli.playbackLength(song, null), player)
        assertEquals(listOf(37L, 41L, 73L, 31L, 33L), player.tones.map { tone -> tone.durationMs })
        assertEquals(listOf(13L, 50L, 91L, 193L, 224L), player.tones.map { tone -> tone.startMs })
        assertEquals(257L, testScheduler.currentTime)
        val recommendedRo =
          ShakuhachiPitchDatabase
            .getPitches(ShakuhachiLength.L_2_4, ShakuhachiRegister.OTSU)
            .first { pitch -> pitch.note == ShakuhachiNote.RO }
        assertEquals(recommendedRo.frequency, player.tones.first().frequency)

        val overriddenPlayer = RecordingTonePlayer { testScheduler.currentTime }
        NotationSongPlayer.play(song, PlayNotationCli.playbackLength(song, ShakuhachiLength.L_1_8), overriddenPlayer)
        val overriddenRo =
          ShakuhachiPitchDatabase
            .getPitches(ShakuhachiLength.L_1_8, ShakuhachiRegister.OTSU)
            .first { pitch -> pitch.note == ShakuhachiNote.RO }
        assertEquals(overriddenRo.frequency, overriddenPlayer.tones.first().frequency)
        assertEquals(37L, overriddenPlayer.tones.first().durationMs)
      } finally {
        directory.deleteRecursively()
      }
    }

  private fun note(
    note: ShakuhachiNote,
    register: ShakuhachiRegister,
    measuredDurationMs: Long,
    confidence: Float?,
  ): ShakuhachiNoteWithRegister =
    ShakuhachiNoteWithRegister(
      note = note,
      register = register,
      noteDuration = 4,
      measuredDurationMs = measuredDurationMs,
      transcriptionConfidence = confidence,
      volume = 0.3f,
      volumeFadeCount = if (note == ShakuhachiNote.REST) 0 else 2,
    )

  private class RecordingTonePlayer(
    private val timeMs: () -> Long,
  ) : TonePlayer {
    val tones = mutableListOf<PlayedTone>()

    override fun playTone(
      frequency: Float,
      durationMs: Long,
      volume: Float,
      attackStrength: Float,
      releaseStrength: Float,
      vibrato: Float,
      tremoloAmplitude: Float,
      pitchBend: Float,
      decay: Float,
      expression: Float,
      brightness: Float,
      aftertouch: Float,
      portamento: Boolean,
      repeatArticulation: Boolean,
      endVolume: Float,
    ) {
      tones.add(PlayedTone(frequency, durationMs, timeMs()))
    }

    override fun stopTone() = Unit
  }

  private data class PlayedTone(
    val frequency: Float,
    val durationMs: Long,
    val startMs: Long,
  )
}
