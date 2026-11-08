package com.shaku.hero.data

import com.shaku.hero.audio.AudioCapture
import com.shaku.hero.audio.GoertzelNoteDetector
import com.shaku.hero.audio.TonePlayer
import com.shaku.hero.data.notation.NotationPreset
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import com.shaku.hero.viewmodel.HeroViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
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
  fun playsEntireZuizuiTrackAtMidiTempo() =
    runBlocking {
      assertTrackPlayback("Zuizui.mid")
    }

  @Test
  fun playsEntireFirstImportableAsadoyaYuntaTrackAtMidiTempo() =
    runBlocking {
      assertTrackPlayback("Asadoya Yunta.mid")
    }

  private suspend fun assertTrackPlayback(fileName: String) {
    val midiParser = MidiParser(JvmMidiResourceReader())
    val midi = midiParser.parseMidiFile(fileName)
    val sourceTrack = midi.tracks.maxBy { it.notes.size }
    val song = MidiShakuConverter(midiParser).processFile(fileName).first()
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
        audioFileReader =
          object : AudioFileReader {
            override fun streamAudioFile(
              path: String,
              onInfo: (AudioStreamInfo) -> Unit,
              onSamples: (FloatArray) -> Unit,
            ) = Unit
          },
        printedScoreImportService = testPrintedScoreImportService(),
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

    override fun stopTone() = Unit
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
