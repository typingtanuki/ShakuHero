package com.shaku.hero.data

import com.shaku.hero.audio.AudioCapture
import com.shaku.hero.audio.GoertzelNoteDetector
import com.shaku.hero.audio.TonePlayer
import com.shaku.hero.data.notation.NotationPreset
import com.shaku.hero.data.notation.ToneMapping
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
  fun playsEntireZuizuiTrackAtMidiTempo() =
    runBlocking {
      assertTrackPlayback("Zuizui.mid")
    }

  @Test
  fun playsEntireFirstImportableAsadoyaYuntaTrackAtMidiTempo() =
    runBlocking {
      assertTrackPlayback("Asadoya_Yunta.mid")
    }

  private suspend fun assertTrackPlayback(fileName: String) {
    val midiParser = MidiParser(JvmMidiResourceReader())
    val midi = midiParser.parseMidiFile(fileName)
    val sourceTrack = midi.tracks.maxBy { it.notes.size }
    val song = MidiShakuConverter(midiParser).processFile(fileName).first()
    assertTrue(song.notes.isNotEmpty(), "$fileName did not convert to a song")
    val bpm = sourceTrack.tempoBPM.toInt().coerceIn(40, 120)
    val recorder = RecordingTonePlayer()
    val recommendedLength = song.recommendedLength ?: ShakuhachiLength.L_1_8
    val recommendedMapping = song.recommendedToneMapping ?: ToneMapping.KINKO
    val emptyMidiParser =
      MidiParser(
        object : MidiResourceReader {
          override fun getMidiFilesFromResources() = emptyList<String>()

          override fun readFileAsBytes(filePath: String) = error("No bundled MIDI files expected")
        },
      )
    val viewModel =
      HeroViewModel(
        audioCapture = SilentAudioCapture(),
        expectedNoteDetector = GoertzelNoteDetector(),
        preferences =
          InMemoryAppPreferences(
            initialNotation = recommendedMapping.toPreset().toSettings(),
            initialLength = recommendedLength,
          ),
        songDatabase = ShakuhachiSongDatabase(MidiShakuConverter(emptyMidiParser)),
        audioFileReader =
          object : AudioFileReader {
            override fun streamAudioFile(
              path: String,
              onInfo: (AudioStreamInfo) -> Unit,
              onSamples: (FloatArray) -> Unit,
            ) = Unit
          },
        tonePlayer = recorder,
        playbackWaitScale = 0f,
      )

    viewModel.setLength(recommendedLength)
    viewModel.setNotation(recommendedMapping.toPreset().toSettings())
    viewModel.setBpm(bpm)
    waitUntil(
      "preferences",
      { "length=${viewModel.uiState.value.selectedLength}, notation=${viewModel.uiState.value.notation.toneMapping}" },
    ) {
      viewModel.uiState.value.selectedLength == recommendedLength &&
        viewModel.uiState.value.notation.toneMapping == recommendedMapping
    }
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

    val notation = viewModel.uiState.value.notation
    val length = viewModel.uiState.value.selectedLength
    val calibration = viewModel.uiState.value.tozanPitchCalibration
    val expectedNotes =
      song.notes.mapIndexedNotNull { noteIndex, note ->
        if (!isPlayable(note)) return@mapIndexedNotNull null
        val pitch = ShakuhachiPitchDatabase.resolvePitchTarget(note, notation, length, null, calibration)
        pitch?.let { Triple(noteIndex, note, it) }
      }
    assertEquals(expectedNotes.size, recorder.tones.size, "$fileName requested a different number of pitched notes")
    expectedNotes.zip(recorder.tones).forEach { entry ->
      val expected = entry.first
      val requested = entry.second
      assertEquals(expected.third.frequency, requested.frequency, 0.01f)
      assertEquals(
        song.durationMsAt(
          song.noteStartInSixteenths(expected.first),
          expected.second.noteDuration.toDouble(),
          bpm.toFloat(),
        ),
        requested.durationMs,
      )
    }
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

  private fun ToneMapping.toPreset() =
    when (this) {
      ToneMapping.KINKO -> NotationPreset.Kinko
      ToneMapping.CHIKUHO -> NotationPreset.Chikuho
      ToneMapping.TOZAN -> NotationPreset.Tozan
      ToneMapping.MYOAN -> NotationPreset.Myoan
    }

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
      atariFrequency: Float?,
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
