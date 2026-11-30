package com.shaku.hero.cli

import com.shaku.hero.audio.AudioTranscription
import com.shaku.hero.audio.TranscriptionLengthCandidate
import com.shaku.hero.audio.TranscriptionLengthMode
import com.shaku.hero.data.JvmMidiResourceReader
import com.shaku.hero.data.MidiParser
import com.shaku.hero.data.MidiShakuConverter
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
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

  @Test
  fun midiTrackListingAndSelectionUseTheRankedCandidateNumber() {
    val directory = Files.createTempDirectory("transcribe-midi-selection").toFile()
    try {
      val input = directory.resolve("two-tracks.mid")
      input.writeBytes(
        buildMidiFile(
          buildNoteTrack(0, 73, listOf(62, 65, 67, 69, 72, 74, 72, 69, 67, 65)),
          buildNoteTrack(1, 77, listOf(65, 67, 69, 72, 74, 76, 74, 72, 69, 67)),
        ),
      )

      assertEquals(0, TranscribeCli.run(arrayOf(input.absolutePath, "--list-tracks")))
      val candidates =
        MidiShakuConverter(MidiParser(JvmMidiResourceReader()))
          .processFile(input.absolutePath)
          .candidates
      val listing = TranscribeCli.formatMidiTrackList(candidates)
      assertTrue(listing.contains("Recommended"))
      assertTrue(listing.contains("Track 1"))
      assertTrue(listing.contains("Track 2"))

      val firstOutput = directory.resolve("first.txt")
      val secondOutput = directory.resolve("second.txt")
      assertEquals(0, TranscribeCli.run(arrayOf(input.absolutePath, firstOutput.absolutePath, "--track", "1")))
      assertEquals(0, TranscribeCli.run(arrayOf(input.absolutePath, secondOutput.absolutePath, "--track", "2")))
      assertNotEquals(firstOutput.readText(), secondOutput.readText())
    } finally {
      directory.deleteRecursively()
    }
  }

  private fun buildNoteTrack(
    channel: Int,
    program: Int,
    pitches: List<Int>,
  ): ByteArray {
    val bytes = mutableListOf<Byte>()
    bytes.add(0x00)
    bytes.add((0xC0 or channel).toByte())
    bytes.add(program.toByte())
    for (pitch in pitches) {
      bytes.add(0x00)
      bytes.add((0x90 or channel).toByte())
      bytes.add(pitch.toByte())
      bytes.add(100)
      bytes.add(0x81.toByte())
      bytes.add(0x70)
      bytes.add((0x80 or channel).toByte())
      bytes.add(pitch.toByte())
      bytes.add(0x00)
    }
    bytes.addAll(byteArrayOf(0x00, 0xFF.toByte(), 0x2F, 0x00).toList())
    return bytes.toByteArray()
  }

  private fun buildMidiFile(vararg tracks: ByteArray): ByteArray {
    val bytes = mutableListOf<Byte>()
    bytes.addAll("MThd".encodeToByteArray().toList())
    bytes.addAll(byteArrayOf(0, 0, 0, 6, 0, 1, 0, tracks.size.toByte(), 1, 0xE0.toByte()).toList())
    tracks.forEach { track ->
      bytes.addAll("MTrk".encodeToByteArray().toList())
      bytes.addAll(
        byteArrayOf(
          (track.size shr 24).toByte(),
          (track.size shr 16).toByte(),
          (track.size shr 8).toByte(),
          track.size.toByte(),
        ).toList(),
      )
      bytes.addAll(track.toList())
    }
    return bytes.toByteArray()
  }
}
