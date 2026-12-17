package com.shaku.hero.data

import com.shaku.hero.audio.AudioCapture
import com.shaku.hero.audio.GoertzelNoteDetector
import com.shaku.hero.audio.ToneGeneratorTestRenderer
import com.shaku.hero.audio.TonePlayer
import com.shaku.hero.data.notation.NotationPreset
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import com.shaku.hero.viewmodel.HeroViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import javax.sound.midi.MetaMessage
import javax.sound.midi.MidiEvent
import javax.sound.midi.MidiSystem
import javax.sound.midi.Sequence
import javax.sound.midi.ShortMessage
import kotlin.math.abs
import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MidiTrackPlaybackTest {
  @Test
  fun bundledSustainPedalFilesPassStrictMidiValidation() {
    val parser = MidiParser(JvmMidiResourceReader())
    val fileNames =
      listOf(
        "Matsuri Bayashi.mid",
        "Koito Utatote 2.mid",
        "Sakura Piano.mid",
        "Dokkoisho.mid",
        "Ha Uta.mid",
        "Jizuki Uta Piano.mid",
      )

    fileNames.forEach { fileName ->
      assertTrue(parser.parseMidiFile(fileName, rejectUnsupportedFeatures = true).tracks.isNotEmpty(), fileName)
    }
  }

  @Test
  fun importedPitchBendIsAppliedOnceInGuideAudioAndMidiExport() {
    val tempoBpm = 120f
    val midiPitch = 61
    val unbentMidiLine =
      (0..9).map { index ->
        val startInSixteenths = if (index == 0) 0.0 else 16.0 + (index - 1) * 4.0
        val durationInSixteenths = if (index == 0) 16.0 else 4.0
        MidiNote(
          midiNumber = midiPitch + index,
          startTimeMs = (startInSixteenths * 125).toLong(),
          durationMs = (durationInSixteenths * 125).toInt(),
          startTimeInSixteenths = startInSixteenths,
          durationInSixteenths = durationInSixteenths,
        )
      }
    val pitchBendCurve =
      listOf(
        NoteExpressionPoint(positionInSixteenths = 0.0, pitchBend = 1f),
        NoteExpressionPoint(positionInSixteenths = 8.0, pitchBend = 0.5f),
      )
    val bentMidiLine =
      unbentMidiLine.mapIndexed { index, note ->
        if (index == 0) note.copy(pitchBend = 1f, expressionCurve = pitchBendCurve) else note
      }
    val converter = MidiShakuConverter(MidiParser(JvmMidiResourceReader()))
    val unbentResult = converter.convertMidiToShakuhachiNotes(unbentMidiLine, tempoBpm)
    val bentResult = converter.convertMidiToShakuhachiNotes(bentMidiLine, tempoBpm)
    assertNull(unbentResult.error)
    assertNull(bentResult.error)
    assertEquals(unbentMidiLine.size, unbentResult.notes.size)
    assertEquals(unbentMidiLine.size, bentResult.notes.size)

    val unbentNote = unbentResult.notes.first()
    val bentNote = bentResult.notes.first()

    assertEquals(unbentNote.note, bentNote.note)
    assertEquals(unbentNote.register, bentNote.register)
    assertEquals(1f, bentNote.pitchBend)
    assertTrue(
      bentNote.expressionCurve.any { point ->
        point.positionInSixteenths == 8.0 && point.pitchBend == 0.5f
      },
    )

    val basePitch =
      ShakuhachiPitchDatabase
        .getPitches(ShakuhachiLength.L_1_8, unbentNote.register)
        .first { pitch -> pitch.note == unbentNote.note }
    val expectedBaseMidiPitch =
      ShakuhachiLengthToMidiConverter.lengthToRoMidiNote(shakuToCm(ShakuhachiLength.L_1_8.value)) +
        unbentNote.note.intervalFromRo + unbentNote.register.registerShift
    assertEquals(midiPitch, expectedBaseMidiPitch)

    val sampleRate = 22_050
    val guideAudio =
      ToneGeneratorTestRenderer.renderNotes(
        bentResult.notes,
        ShakuhachiLength.L_1_8,
        tempoBpm.toInt(),
        sampleRate,
      )
    val expectedAttackFrequency = basePitch.frequency * 2.0.pow(1.0 / 12.0).toFloat()
    val expectedInNoteFrequency = basePitch.frequency * 2.0.pow(0.5 / 12.0).toFloat()
    val attackFrequency = estimateFrequency(guideAudio, sampleRate, 200, 800)
    val inNoteFrequency = estimateFrequency(guideAudio, sampleRate, 1_200, 1_800)
    assertTrue(abs(attackFrequency - expectedAttackFrequency) < 3f, "Unexpected attack frequency: $attackFrequency")
    assertTrue(abs(inNoteFrequency - expectedInNoteFrequency) < 3f, "Unexpected in-note frequency: $inNoteFrequency")

    val song =
      ShakuhachiSong(
        id = "pitch-bend-export",
        title = "Pitch bend export",
        notes = bentResult.notes,
        recommendedLength = ShakuhachiLength.L_1_8,
        initialTempoBpm = tempoBpm,
      )
    val sequence = MidiSystem.getSequence(ByteArrayInputStream(MidiFileExporter.encode(song, tempoBpm)))
    val events =
      sequence.tracks.single().let { track ->
        (0 until track.size()).map { index -> track.get(index) }
      }
    val noteOns =
      events.filter { event ->
        val message = event.message as? ShortMessage
        message?.command == ShortMessage.NOTE_ON && message.data2 > 0
      }
    assertEquals(unbentMidiLine.size, noteOns.size)
    assertEquals(expectedBaseMidiPitch, (noteOns.first().message as ShortMessage).data1)

    val pitchBends =
      events.mapNotNull { event ->
        val message = event.message as? ShortMessage
        if (message?.command == ShortMessage.PITCH_BEND) {
          event.tick to (message.data1 or (message.data2 shl 7))
        } else {
          null
        }
      }
    assertTrue(pitchBends.any { event -> event.first == 0L && event.second == 12_288 })
    assertTrue(pitchBends.any { event -> event.first == 960L && event.second == 10_240 })
    assertTrue(pitchBends.any { event -> event.first == 1_920L && event.second == 8_192 })
  }

  @Test
  fun importedMidiTakeIdsUseContentAndOriginalTrackChannel() =
    runBlocking {
      val firstMidi =
        createTwoChannelMidiFile(
          listOf(62, 65, 67, 69, 72, 74, 72, 69, 67, 65),
        )
      val secondMidi =
        createTwoChannelMidiFile(
          listOf(62, 65, 67, 69, 72, 74, 72, 69, 67, 62),
        )
      val midiFiles =
        mapOf(
          "first/Practice.mid" to firstMidi,
          "second/Practice.mid" to secondMidi,
          "copy/Practice.mid" to firstMidi,
        )
      val reader =
        object : MidiResourceReader {
          override fun getMidiFilesFromResources() = emptyList<String>()

          override fun readFileAsBytes(filePath: String): ByteArray =
            when (filePath) {
              "bundled-songs.json", "imported-notation-index.json" -> "[]".encodeToByteArray()
              else -> midiFiles[filePath] ?: error("Unexpected MIDI resource: $filePath")
            }
        }
      val storageDirectory = Files.createTempDirectory("imported-midi-takes").toFile()
      val storage = JvmPerformanceTakeStorage(storageDirectory)
      val viewModel =
        HeroViewModel(
          audioCapture = SilentAudioCapture(),
          expectedNoteDetector = GoertzelNoteDetector(),
          preferences = InMemoryAppPreferences(),
          songDatabase = ShakuhachiSongDatabase(MidiShakuConverter(MidiParser(reader))),
          savedSongStorage = InMemorySavedSongStorage(),
          songShareService = InMemorySongShareService(),
          tonePlayer = RecordingTonePlayer(),
          performanceTakeStorage = storage,
          playbackWaitScale = 0f,
        )

      try {
        viewModel.importFile("first/Practice.mid", "Practice.mid")
        withTimeout(2_000) {
          while (viewModel.uiState.value.importedMidiTracks.size != 2) delay(5)
        }
        val firstCandidates = viewModel.uiState.value.importedMidiTracks
        val firstSongs = firstCandidates.map { candidate -> candidate.song }
        val firstIds = firstSongs.map { song -> song.id }.toSet()
        assertEquals(2, firstIds.size)
        assertTrue(firstIds.any { id -> id.endsWith("_track2_channel0") })
        assertTrue(firstIds.any { id -> id.endsWith("_track2_channel1") })
        assertEquals("Practice.mid", viewModel.uiState.value.importedFileName)
        assertFalse(viewModel.uiState.value.isImportingFile)
        assertTrue(firstSongs.any { song -> song.versionLabel.orEmpty().contains("Track 2") })
        assertTrue(firstSongs.any { song -> song.versionLabel.orEmpty().contains("Lead") })
        assertTrue(firstSongs.any { song -> song.versionLabel.orEmpty().contains("Flute") })
        assertTrue(firstSongs.any { song -> song.versionLabel.orEmpty().contains("Channel 1") })
        assertTrue(firstSongs.any { song -> song.versionLabel.orEmpty().contains("Piccolo") })
        assertTrue(firstSongs.any { song -> song.versionLabel.orEmpty().contains("Channel 2") })

        viewModel.importFile("second/Practice.mid", "Practice.mid")
        withTimeout(2_000) {
          while (
            viewModel.uiState.value.isImportingFile ||
            viewModel.uiState.value.importedMidiTracks.size != 2
          ) {
            delay(5)
          }
        }
        val secondCandidates = viewModel.uiState.value.importedMidiTracks
        val secondSongs = secondCandidates.map { candidate -> candidate.song }
        val secondIds = secondSongs.map { song -> song.id }.toSet()
        assertEquals(2, secondIds.size)
        assertTrue(firstIds.intersect(secondIds).isEmpty())

        viewModel.importFile("copy/Practice.mid", "Practice.mid")
        withTimeout(2_000) {
          while (
            viewModel.uiState.value.importedMidiTracks
              .map { candidate -> candidate.song.id }
              .toSet() != firstIds
          ) {
            delay(5)
          }
        }
        assertEquals(
          firstIds,
          viewModel.uiState.value.importedMidiTracks
            .map { candidate -> candidate.song.id }
            .toSet(),
        )

        val firstChannelSong = firstSongs.single { song -> song.id.endsWith("_track2_channel0") }
        val secondChannelSong = secondSongs.single { song -> song.id.endsWith("_track2_channel0") }
        val firstTake = PerformanceTake(firstChannelSong.id, 44_100, 0, 0f, ShortArray(4_410))
        val secondTake = PerformanceTake(secondChannelSong.id, 44_100, 0, 0f, ShortArray(8_820))
        storage.save(firstTake)
        storage.save(secondTake)

        viewModel.selectSong(firstChannelSong)
        withTimeout(2_000) {
          while (viewModel.uiState.value.selectedSong
              ?.id != firstChannelSong.id
          ) {
            delay(5)
          }
        }
        assertTrue(viewModel.uiState.value.hasPerformanceTake)
        assertEquals(firstTake.durationMs, viewModel.uiState.value.performanceTakeDurationMs)

        viewModel.selectSong(secondChannelSong)
        withTimeout(2_000) {
          while (viewModel.uiState.value.selectedSong
              ?.id != secondChannelSong.id
          ) {
            delay(5)
          }
        }
        assertTrue(viewModel.uiState.value.hasPerformanceTake)
        assertEquals(secondTake.durationMs, viewModel.uiState.value.performanceTakeDurationMs)
        viewModel.importFile("missing/Practice.mid", "broken.mid")
        withTimeout(2_000) {
          while (
            viewModel.uiState.value.errorMessage
              ?.contains("broken.mid") != true
          ) {
            delay(5)
          }
        }
        val failedState = viewModel.uiState.value
        assertTrue(failedState.importedMidiTracks.isEmpty())
        assertFalse(failedState.isImportingFile)
        assertEquals("broken.mid", failedState.importedFileName)
      } finally {
        viewModel.cleanup()
        storageDirectory.deleteRecursively()
      }
    }

  @Test
  fun previewingAnImportedMidiCandidatePlaysAndStopsItsTone() =
    runBlocking {
      val reader =
        object : MidiResourceReader {
          override fun getMidiFilesFromResources() = emptyList<String>()

          override fun readFileAsBytes(filePath: String): ByteArray =
            when (filePath) {
              "bundled-songs.json", "imported-notation-index.json" -> "[]".encodeToByteArray()
              else -> ByteArray(0)
            }
        }
      val tonePlayer = RecordingTonePlayer()
      val viewModel =
        HeroViewModel(
          audioCapture = SilentAudioCapture(),
          expectedNoteDetector = GoertzelNoteDetector(),
          preferences = InMemoryAppPreferences(),
          songDatabase = ShakuhachiSongDatabase(MidiShakuConverter(MidiParser(reader))),
          savedSongStorage = InMemorySavedSongStorage(),
          songShareService = InMemorySongShareService(),
          tonePlayer = tonePlayer,
          performanceTakeStorage = null,
        )
      val song =
        ShakuhachiSong(
          id = "preview-midi-track",
          title = "Preview",
          notes =
            listOf(
              ShakuhachiNoteWithRegister(
                note = ShakuhachiNote.RO,
                register = ShakuhachiRegister.OTSU,
                noteDuration = 16,
              ),
            ),
          recommendedLength = ShakuhachiLength.L_1_8,
        )

      try {
        viewModel.previewImportedMidiTrack(MidiTrackCandidate(song, 0, 0, "Shakuhachi patch"))
        withTimeout(2_000) {
          while (tonePlayer.tones.isEmpty()) delay(5)
        }
        assertEquals(song.id, viewModel.uiState.value.previewingMidiTrackId)
        val stopCount = tonePlayer.stopCount
        viewModel.stopMidiPreview()
        assertEquals(null, viewModel.uiState.value.previewingMidiTrackId)
        assertEquals(stopCount + 1, tonePlayer.stopCount)
      } finally {
        viewModel.cleanup()
      }
    }

  @Test
  fun midiImportOptionsReprocessCandidatesWithoutChangingFaithfulSourceTiming() =
    runBlocking {
      val midiBytes = createTwoChannelMidiFile(listOf(62, 62, 62))
      val reader =
        object : MidiResourceReader {
          override fun getMidiFilesFromResources() = emptyList<String>()

          override fun readFileAsBytes(filePath: String): ByteArray =
            when (filePath) {
              "bundled-songs.json", "imported-notation-index.json" -> "[]".encodeToByteArray()
              "repeated.mid" -> midiBytes
              else -> error("Unexpected MIDI resource: $filePath")
            }
        }
      val viewModel =
        HeroViewModel(
          audioCapture = SilentAudioCapture(),
          expectedNoteDetector = GoertzelNoteDetector(),
          preferences = InMemoryAppPreferences(),
          songDatabase = ShakuhachiSongDatabase(MidiShakuConverter(MidiParser(reader))),
          savedSongStorage = InMemorySavedSongStorage(),
          songShareService = InMemorySongShareService(),
          performanceTakeStorage = null,
        )

      try {
        viewModel.importFile("repeated.mid", "repeated.mid")
        withTimeout(2_000) {
          while (
            viewModel.uiState.value.isImportingFile ||
            viewModel.uiState.value.importedMidiTracks.size != 2
          ) {
            delay(5)
          }
        }
        val faithfulSong =
          viewModel
            .uiState
            .value
            .importedMidiTracks
            .first()
            .song
        assertEquals(3, faithfulSong.notes.size)
        assertEquals(3, faithfulSong.kinkoScoreTiming?.noteTimings?.size)

        viewModel.setMidiNoteSimplificationMode(MidiNoteSimplificationMode.MERGE_TOUCHING_REATTACKS)
        withTimeout(2_000) {
          while (
            viewModel.uiState.value.isImportingFile ||
            viewModel
              .uiState
              .value
              .importedMidiTracks
              .firstOrNull()
              ?.song
              ?.notes
              ?.size != 1
          ) {
            delay(5)
          }
        }
        val simplifiedSong =
          viewModel
            .uiState
            .value
            .importedMidiTracks
            .first()
            .song
        assertEquals(1, simplifiedSong.notes.size)
        assertEquals(1, simplifiedSong.kinkoScoreTiming?.noteTimings?.size)
        assertNotEquals(faithfulSong.id, simplifiedSong.id)

        viewModel.setLength(ShakuhachiLength.L_1_6)
        viewModel.setMidiPitchFitMode(MidiPitchFitMode.SELECTED_LENGTH)
        withTimeout(2_000) {
          while (
            viewModel.uiState.value.isImportingFile ||
            viewModel
              .uiState
              .value
              .importedMidiTracks
              .firstOrNull()
              ?.song
              ?.recommendedLength != ShakuhachiLength.L_1_6
          ) {
            delay(5)
          }
        }
        assertEquals(
          ShakuhachiLength.L_1_6,
          viewModel
            .uiState
            .value
            .importedMidiTracks
            .first()
            .song
            .recommendedLength,
        )
      } finally {
        viewModel.cleanup()
      }
    }

  @Test
  fun playsEntireZuizuiTrackAtMidiTempo() =
    runBlocking {
      assertTrackPlayback("Zuizui.mid")
    }

  @Test
  fun playsEntireFirstImportableAsadoyaYuntaTrackAtMidiTempo() =
    runBlocking {
      assertTrackPlayback("Asadoya Yunta.mid")
    }

  private fun createTwoChannelMidiFile(notePitches: List<Int>): ByteArray {
    val sequence = Sequence(Sequence.PPQ, 480)
    sequence.createTrack()
    val noteTrack = sequence.createTrack()
    val trackName = MetaMessage()
    val trackNameBytes = "Lead".encodeToByteArray()
    trackName.setMessage(0x03, trackNameBytes, trackNameBytes.size)
    noteTrack.add(MidiEvent(trackName, 0L))
    for (channel in 0..1) {
      val programChange = ShortMessage()
      val programNumber = if (channel == 0) 73 else 72
      programChange.setMessage(ShortMessage.PROGRAM_CHANGE, channel, programNumber, 0)
      noteTrack.add(MidiEvent(programChange, 0L))
    }
    notePitches.forEachIndexed { index, pitch ->
      val startTick = index * 480L
      val endTick = startTick + 480L
      for (channel in 0..1) {
        val noteOn = ShortMessage()
        noteOn.setMessage(ShortMessage.NOTE_ON, channel, pitch, 96)
        noteTrack.add(MidiEvent(noteOn, startTick))
        val noteOff = ShortMessage()
        noteOff.setMessage(ShortMessage.NOTE_OFF, channel, pitch, 0)
        noteTrack.add(MidiEvent(noteOff, endTick))
      }
    }
    val output = ByteArrayOutputStream()
    assertTrue(MidiSystem.write(sequence, 1, output) > 0)
    return output.toByteArray()
  }

  private suspend fun assertTrackPlayback(fileName: String) {
    val midiParser = MidiParser(JvmMidiResourceReader())
    val midi = midiParser.parseMidiFile(fileName)
    val sourceTrack = midi.tracks.maxBy { it.notes.size }
    val song =
      MidiShakuConverter(midiParser)
        .processFile(fileName)
        .candidates
        .first()
        .song
    assertTrue(song.notes.isNotEmpty(), "$fileName did not convert to a song")
    assertTrue(song.kinkoScoreTiming?.noteTimings?.size == song.notes.size)
    assertTrue(song.kinkoScoreTiming.beatPoints.any { it.silent })
    val bpm = sourceTrack.tempoBPM.toInt().coerceIn(40, 120)
    val recorder = RecordingTonePlayer()
    val recommendedLength = song.recommendedLength ?: ShakuhachiLength.L_1_8
    val initialNotation = NotationPreset.Kinko.toSettings()
    val emptyMidiParser =
      MidiParser(
        object : MidiResourceReader {
          override fun getMidiFilesFromResources() = emptyList<String>()

          override fun readFileAsBytes(filePath: String) =
            when (filePath) {
              "bundled-songs.json", "imported-notation-index.json" -> "[]".encodeToByteArray()
              else -> error("No MIDI resources expected: $filePath")
            }
        },
      )
    val viewModel =
      HeroViewModel(
        audioCapture = SilentAudioCapture(),
        expectedNoteDetector = GoertzelNoteDetector(),
        preferences =
          InMemoryAppPreferences(
            initialNotation = initialNotation,
            initialLength = recommendedLength,
          ),
        songDatabase = ShakuhachiSongDatabase(MidiShakuConverter(emptyMidiParser)),
        savedSongStorage = InMemorySavedSongStorage(),
        songShareService = InMemorySongShareService(),
        tonePlayer = recorder,
        playbackWaitScale = 0f,
      )

    viewModel.setBpm(bpm)
    waitUntil(
      "preferred instrument length",
      { "expected=$recommendedLength; actual=${viewModel.uiState.value.selectedLength}" },
    ) { viewModel.uiState.value.selectedLength == recommendedLength }
    viewModel.selectSong(song)
    waitUntil("song selection", { "selected=${viewModel.uiState.value.selectedSong == song}" }) {
      viewModel.uiState.value.selectedSong == song
    }
    viewModel.playSongByMachine()
    waitUntil(
      "playback",
      {
        val state = viewModel.uiState.value
        "status=${state.statusMessage}, playing=${state.isPlaying}, " +
          "note=${state.playbackNoteIndex}/${state.totalNotes}, " +
          "current=${state.songNotes.getOrNull(state.playbackNoteIndex)}"
      },
    ) { viewModel.uiState.value.statusMessage == "Playback finished" }
    assertTrue(!viewModel.uiState.value.isPlaying)

    val length = viewModel.uiState.value.selectedLength
    val calibration = viewModel.uiState.value.tozanPitchCalibration
    val expectedSegments = mutableListOf<RequestedTone>()
    song.notes.forEachIndexed { index, note ->
      val noteStartInSixteenths = song.noteStartInSixteenths(index)
      val noteDurationInSixteenths = song.noteDurationInSixteenths(index)
      val durationMs = song.durationMsAt(noteStartInSixteenths, noteDurationInSixteenths, bpm.toFloat())
      if (isPlayable(note)) {
        val pitch = ShakuhachiPitchDatabase.resolvePitchTarget(note, length, null, calibration)
        if (pitch != null) {
          var elapsedMs = 0L
          for (point in note.expressionCurve.drop(1)) {
            val eventTimeMs = song.durationMsAt(noteStartInSixteenths, point.positionInSixteenths, bpm.toFloat())
            if (eventTimeMs <= elapsedMs) continue
            val segmentDurationMs = (eventTimeMs - elapsedMs).coerceAtMost(durationMs - elapsedMs)
            if (segmentDurationMs > 0L) expectedSegments.add(RequestedTone(pitch.frequency, segmentDurationMs))
            elapsedMs += segmentDurationMs
          }
          val finalSegmentDurationMs = durationMs - elapsedMs
          if (finalSegmentDurationMs > 0L) expectedSegments.add(RequestedTone(pitch.frequency, finalSegmentDurationMs))
        }
      }
    }

    assertEquals(expectedSegments.size, recorder.tones.size, "$fileName requested a different number of tone segments")
    expectedSegments.zip(recorder.tones).forEach { entry ->
      assertEquals(entry.first.frequency, entry.second.frequency, 0.01f)
      assertEquals(entry.first.durationMs, entry.second.durationMs)
    }
    viewModel.cleanup()
  }

  private fun estimateFrequency(
    samples: FloatArray,
    sampleRate: Int,
    startMs: Int,
    endMs: Int,
  ): Float {
    val startSample = startMs * sampleRate / 1_000
    val endSample = endMs * sampleRate / 1_000
    var risingCrossings = 0
    for (sampleIndex in startSample + 1 until endSample) {
      if (samples[sampleIndex - 1] <= 0f && samples[sampleIndex] > 0f) risingCrossings++
    }
    return risingCrossings * sampleRate.toFloat() / (endSample - startSample)
  }

  private suspend fun waitUntil(
    stage: String,
    details: () -> String,
    condition: () -> Boolean,
  ) {
    repeat(900) {
      if (condition()) return
      delay(100)
    }
    assertTrue(
      condition(),
      "Timed out waiting for $stage: ${details()}",
    )
  }

  private fun isPlayable(note: ShakuhachiNoteWithRegister) = note.note != ShakuhachiNote.REST && note.note != ShakuhachiNote.PHRASE_END

  private data class RequestedTone(
    val frequency: Float,
    val durationMs: Long,
  )

  private class RecordingTonePlayer : TonePlayer {
    val tones = mutableListOf<RequestedTone>()
    var stopCount = 0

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
      tones.add(RequestedTone(frequency, durationMs))
    }

    override fun stopTone() {
      stopCount += 1
    }
  }

  private class SilentAudioCapture : AudioCapture {
    override val captureState = MutableStateFlow(AudioCapture.CaptureState.IDLE)
    override val audioSamples = MutableStateFlow(AudioCapture.AudioSample(FloatArray(0), 44100, 0L))

    override suspend fun startCapture(
      sampleRate: Int,
      bufferSize: Int,
    ) = true

    override suspend fun stopCapture() = Unit

    override suspend fun hasMicrophonePermission() = true

    override suspend fun requestMicrophonePermission() = true

    override fun release() = Unit
  }
}
