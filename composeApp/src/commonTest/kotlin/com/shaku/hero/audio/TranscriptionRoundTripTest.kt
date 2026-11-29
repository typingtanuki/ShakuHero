package com.shaku.hero.audio

import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiPitchDatabase
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.SongNotationParser
import com.shaku.hero.data.WavFileParser
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class TranscriptionRoundTripTest {
  @Test
  fun transcriptionConfigAcceptsOnlySupportedBpmRange() {
    val length = ShakuhachiLength.L_1_8
    val minBpm = FluteTranscriptionEngine.TranscriptionConfig.MIN_BPM
    val maxBpm = FluteTranscriptionEngine.TranscriptionConfig.MAX_BPM

    assertEquals(minBpm, FluteTranscriptionEngine.TranscriptionConfig(length, minBpm).bpm)
    assertEquals(maxBpm, FluteTranscriptionEngine.TranscriptionConfig(length, maxBpm).bpm)
    for (bpm in listOf(-1, 0, minBpm - 1, maxBpm + 1)) {
      assertFailsWith<IllegalArgumentException> {
        FluteTranscriptionEngine.TranscriptionConfig(length, bpm)
      }
    }
  }

  @Test
  fun transcribesPitchesWithinToleranceBeyondDatabaseRangeEdges() {
    val length = ShakuhachiLength.L_1_8
    val pitches = ShakuhachiPitchDatabase.getPitchesWithRegister(length)
    val lowerTarget = pitches.minBy { pitch -> pitch.frequency }
    val upperTarget = pitches.maxBy { pitch -> pitch.frequency }
    val sampleRate = 44100

    for (useLowerEdge in listOf(true, false)) {
      val target = if (useLowerEdge) lowerTarget else upperTarget
      val cents = if (useLowerEdge) -18.0 else 18.0
      val frequency =
        target.frequency * 2.0.pow(cents / 1200.0).toFloat()
      val transcription =
        FluteTranscriptionEngine().transcribe(
          renderSineWave(frequency, sampleRate, durationMs = 500),
          sampleRate,
          FluteTranscriptionEngine.TranscriptionConfig(length, bpm = 80),
        )
      val detectedNotes = transcription.filter { note -> note.note != ShakuhachiNote.REST }

      assertTrue(detectedNotes.isNotEmpty(), "No pitch detected $cents cents from ${target.frequency} Hz")
      assertTrue(
        detectedNotes.all { note -> note.note == target.note && note.register == target.register },
        "Unexpected pitch outside the supported range: $transcription",
      )
    }
  }

  @Test
  fun rejectsPitchesBeyondClassifierToleranceOutsideDatabaseRange() {
    val length = ShakuhachiLength.L_1_8
    val pitches = ShakuhachiPitchDatabase.getPitchesWithRegister(length)
    val lowerTarget = pitches.minBy { pitch -> pitch.frequency }
    val upperTarget = pitches.maxBy { pitch -> pitch.frequency }
    val sampleRate = 44100

    for (useLowerEdge in listOf(true, false)) {
      val target = if (useLowerEdge) lowerTarget else upperTarget
      val cents = if (useLowerEdge) -100.0 else 100.0
      val frequency =
        target.frequency * 2.0.pow(cents / 1200.0).toFloat()
      val transcription =
        FluteTranscriptionEngine().transcribe(
          renderSineWave(frequency, sampleRate, durationMs = 500),
          sampleRate,
          FluteTranscriptionEngine.TranscriptionConfig(length, bpm = 80),
        )

      assertTrue(
        transcription.none { note -> note.note != ShakuhachiNote.REST },
        "Pitch outside classifier tolerance was transcribed: $transcription",
      )
    }
  }

  @Test
  fun wavReaderStreamsSamplesInBoundedChunks() {
    val source = FloatArray(20_000) { index -> if (index % 2 == 0) 0.25f else -0.5f }
    val wavBytes = encodeWav16BitMono(source, 48000)
    val samples = ArrayList<Float>()
    var sampleRate = 0
    var frameCount: Long? = null
    var offset = 0
    var chunkCount = 0

    WavFileParser.stream(
      read = { destination, destinationOffset, length ->
        if (offset >= wavBytes.size) {
          -1
        } else {
          val count = minOf(length, wavBytes.size - offset)
          wavBytes.copyInto(destination, destinationOffset, offset, offset + count)
          offset += count
          count
        }
      },
      onInfo = { info ->
        sampleRate = info.sampleRate
        frameCount = info.frameCount
      },
      onSamples = {
        samples.addAll(it.toList())
        chunkCount += 1
      },
    )

    assertEquals(48000, sampleRate)
    assertEquals(source.size.toLong(), frameCount)
    assertEquals(source.size, samples.size)
    assertTrue(chunkCount > 1)
    assertTrue(source.indices.all { abs(source[it] - samples[it]) < 0.0001f })
  }

  @Test
  fun preservesOneSixteenthNoteInRenderedAudioAcrossTempoSettings() {
    val expected =
      listOf(
        ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, 4),
        ShakuhachiNoteWithRegister(ShakuhachiNote.TSU, ShakuhachiRegister.OTSU, 1),
        ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, 4),
      )
    val sampleRate = 48000
    val samples = renderNotesToSamples(expected, ShakuhachiLength.L_1_8, 120, sampleRate)
    val transcriptions =
      listOf(40, 80, 120).map { bpm ->
        FluteTranscriptionEngine().transcribe(
          samples,
          sampleRate,
          FluteTranscriptionEngine.TranscriptionConfig(ShakuhachiLength.L_1_8, bpm),
        )
      }

    assertEquals(
      listOf(
        NoteSnapshot(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, 4),
        NoteSnapshot(ShakuhachiNote.TSU, ShakuhachiRegister.OTSU, 1),
        NoteSnapshot(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, 4),
      ),
      simplifySequence(transcriptions.last()),
    )

    assertTrue(
      transcriptions.all { notes ->
        notes.map { it.note to it.register } ==
          listOf(
            ShakuhachiNote.RO to ShakuhachiRegister.OTSU,
            ShakuhachiNote.TSU to ShakuhachiRegister.OTSU,
            ShakuhachiNote.RO to ShakuhachiRegister.OTSU,
          )
      },
      "A real sixteenth note was removed from the pitch sequence",
    )
    val durationTotals = transcriptions.map { notes -> notes.sumOf { it.measuredDurationMs ?: 0L } }
    val expectedDurationMs = samples.size * 1000L / sampleRate
    assertTrue(
      durationTotals.all { abs(it - expectedDurationMs) <= 3L } &&
        durationTotals.maxOrNull()!! - durationTotals.minOrNull()!! <= 3L,
      "Measured durations changed by BPM: $durationTotals",
    )
  }

  @Test
  fun multiPassRecoversAHighConfidenceOneUnitPassingPitch() {
    val expected =
      listOf(
        ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, 4),
        ShakuhachiNoteWithRegister(ShakuhachiNote.TSU, ShakuhachiRegister.OTSU, 1),
        ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, 4),
      )
    val sampleRate = 48000
    val samples = renderNotesToSamples(expected, ShakuhachiLength.L_1_8, 120, sampleRate)
    val transcribed =
      FluteTranscriptionEngine().transcribe(
        samples,
        sampleRate,
        FluteTranscriptionEngine.TranscriptionConfig(ShakuhachiLength.L_1_8, 120, multiPass = true),
      )

    assertEquals(
      expected.map { note -> note.note to note.register },
      transcribed.map { note -> note.note to note.register },
      "Transcribed events with measured durations: $transcribed",
    )
  }

  @Test
  fun preservesTwoUnitPassingPitchInRenderedAudio() {
    val expected =
      listOf(
        ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, 4),
        ShakuhachiNoteWithRegister(ShakuhachiNote.TSU, ShakuhachiRegister.OTSU, 2),
        ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, 4),
      )
    val samples = renderNotesToSamples(expected, ShakuhachiLength.L_1_8, 120, 48000)
    val transcribed =
      FluteTranscriptionEngine().transcribe(
        samples,
        48000,
        FluteTranscriptionEngine.TranscriptionConfig(ShakuhachiLength.L_1_8, 120),
      )

    assertEquals(simplifySequence(expected), simplifySequence(transcribed))
  }

  @Test
  fun preservesRepeatedPitchEventsSeparatedByAnArticulationGap() {
    val bpm = 120
    val sampleRate = 48000
    val expected =
      listOf(
        ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, 4),
        ShakuhachiNoteWithRegister(ShakuhachiNote.REST, ShakuhachiRegister.OTSU, 4),
        ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, 4),
      )
    val samples = renderNotesToSamples(expected, ShakuhachiLength.L_1_8, bpm, sampleRate)
    val transcribed =
      FluteTranscriptionEngine().transcribe(
        samples,
        sampleRate,
        FluteTranscriptionEngine.TranscriptionConfig(ShakuhachiLength.L_1_8, bpm),
      )
    val expectedEvents = timedEvents(expected, bpm)
    val actualEvents = timedEvents(transcribed, bpm)

    assertEquals(expectedEvents.size, actualEvents.size, "Repeated pitch event count changed")
    var maxOnsetErrorMs = 0.0
    var maxOffsetErrorMs = 0.0
    for (index in expectedEvents.indices) {
      assertEquals(expectedEvents[index].note, actualEvents[index].note)
      assertEquals(expectedEvents[index].register, actualEvents[index].register)
      maxOnsetErrorMs = maxOf(maxOnsetErrorMs, abs(expectedEvents[index].startMs - actualEvents[index].startMs))
      maxOffsetErrorMs = maxOf(maxOffsetErrorMs, abs(expectedEvents[index].endMs - actualEvents[index].endMs))
    }
    val oneFrameMs = 2048 * 1000.0 / sampleRate
    println(
      "Repeated-pitch event baseline: events=${actualEvents.size}, missed=0, extra=0, substitutions=0, " +
        "max onset/offset error=${"%.1f".format(maxOnsetErrorMs)}/${"%.1f".format(maxOffsetErrorMs)} ms",
    )
    assertTrue(
      maxOnsetErrorMs <= oneFrameMs && maxOffsetErrorMs <= oneFrameMs,
      "Repeated pitch timing exceeded one analysis frame: onset=$maxOnsetErrorMs ms, offset=$maxOffsetErrorMs ms",
    )
  }

  @Test
  fun separatesRepeatedSamePitchAfterShortArticulationGap() {
    val sampleRate = 48000
    val length = ShakuhachiLength.L_1_8
    val pitch = ShakuhachiPitchDatabase.getPitches(length, ShakuhachiRegister.OTSU).first { it.note == ShakuhachiNote.RO }
    val samples = renderSamePitchWithShortGap(pitch.frequency, sampleRate, noteDurationMs = 500, gapMs = 30)
    val transcribed =
      FluteTranscriptionEngine().transcribe(
        samples,
        sampleRate,
        FluteTranscriptionEngine.TranscriptionConfig(length, bpm = 120),
      )
    val notes = transcribed.filter { it.note != ShakuhachiNote.REST }

    assertEquals(2, notes.size, "Repeated same-pitch articulations were not separated: $transcribed")
    assertTrue(notes.all { it.note == ShakuhachiNote.RO && it.register == ShakuhachiRegister.OTSU })
    assertTrue(notes.all { abs((it.measuredDurationMs ?: 0L) - 500L) <= 35L }, "Unexpected event durations: $notes")
  }

  @Test
  fun keepsShortArticulatedPitchTransitions() {
    val length = ShakuhachiLength.L_1_8
    val sampleRate = 48000
    val samples =
      renderPitchSegments(
        listOf(
          PitchSegment(ShakuhachiNote.RO, 200),
          PitchSegment(null, 30),
          PitchSegment(ShakuhachiNote.RE, 50),
          PitchSegment(null, 30),
          PitchSegment(ShakuhachiNote.RO, 200),
        ),
        sampleRate,
      )

    val transcribed =
      FluteTranscriptionEngine().transcribe(
        samples,
        sampleRate,
        FluteTranscriptionEngine.TranscriptionConfig(length, bpm = 120),
      )
    val detectedNotes = transcribed.filter { it.note != ShakuhachiNote.REST }.map { it.note }

    assertEquals(listOf(ShakuhachiNote.RO, ShakuhachiNote.RE, ShakuhachiNote.RO), detectedNotes)
    assertTrue(
      abs((transcribed[1].measuredDurationMs ?: 0L) - 80L) <= 25L,
      "Unexpected short-note duration: ${transcribed[1]}",
    )
  }

  @Test
  fun transcribesLowRegisterPitchChangesInOrder() {
    val length = ShakuhachiLength.L_1_8
    val bpm = 120
    val sampleRate = 48000
    val expected =
      listOf(
        ShakuhachiNoteWithRegister(ShakuhachiNote.RO_M, ShakuhachiRegister.OTSU, 2),
        ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, 2),
        ShakuhachiNoteWithRegister(ShakuhachiNote.TSU_DM, ShakuhachiRegister.OTSU, 2),
        ShakuhachiNoteWithRegister(ShakuhachiNote.RO_M, ShakuhachiRegister.OTSU, 2),
      )
    val samples = renderNotesToSamples(expected, length, bpm, sampleRate)
    val transcribed =
      FluteTranscriptionEngine().transcribe(
        samples,
        sampleRate,
        FluteTranscriptionEngine.TranscriptionConfig(length, bpm),
      )

    assertEquals(simplifySequence(expected), simplifySequence(transcribed))
  }

  @Test
  fun pitchSequenceIsIndependentOfTranscriptionBpm() {
    val length = ShakuhachiLength.L_1_8
    val notes =
      listOf(
        ShakuhachiNoteWithRegister(ShakuhachiNote.RO_M, ShakuhachiRegister.OTSU, 4),
        ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, 3),
        ShakuhachiNoteWithRegister(ShakuhachiNote.TSU_DM, ShakuhachiRegister.OTSU, 4),
      )
    val samples = renderNotesToSamples(notes, length, bpm = 120, sampleRate = 48000)
    val sequences =
      listOf(60, 80, 120).map { bpm ->
        FluteTranscriptionEngine()
          .transcribe(
            samples,
            48000,
            FluteTranscriptionEngine.TranscriptionConfig(length, bpm),
          ).map { "${it.note}/${it.register}" }
      }

    assertTrue(sequences.all { it == sequences.first() }, "Pitch sequence changed with BPM: $sequences")
  }

  @Test
  fun testNotationToWavToTranscriptionRoundTrip() {
    val notation =
      "リ||チ~~~/ レ||リ||レ~~~/ ロ||レ||ロ~~~/" +
        " 甲ツメロ|乙リ|チ|レ|チ|0/ チ|リ|チ|レ|ツメレ/ チ-/"

    val bpm = 120
    val length = ShakuhachiLength.L_1_8
    val sampleRate = 48000

    val (_, parsedNotes) = SongNotationParser.parseNotation(notation)
    val samples = ToneGeneratorTestRenderer.renderNotation(notation, length, bpm, sampleRate)

    // Create a WAV file in memory from samples, then parse it back to simulate real input
    val wavBytes = encodeWav16BitMono(samples, sampleRate)
    val wavData = WavFileParser.parse(wavBytes)

    val engine = FluteTranscriptionEngine()
    val transcribed =
      engine.transcribe(
        samples = wavData.samples,
        sampleRate = wavData.sampleRate,
        config = FluteTranscriptionEngine.TranscriptionConfig(length = length, bpm = bpm),
      )

    val expectedSeq = simplifySequence(parsedNotes)
    val actualSeq = simplifySequence(transcribed)
    val expectedEvents = timedEvents(parsedNotes, bpm)
    val actualEvents = timedEvents(transcribed, bpm)

    assertEquals(
      expectedSeq.size,
      actualSeq.size,
      "Expected ${expectedSeq.size} notes, but got ${actualSeq.size}.\nExpected=$expectedSeq\nActual=$actualSeq",
    )

    var maxOnsetErrorMs = 0.0
    var maxOffsetErrorMs = 0.0
    for (index in expectedEvents.indices) {
      val expectedEvent = expectedEvents[index]
      val actualEvent = actualEvents[index]
      assertEquals(expectedEvent.note, actualEvent.note)
      assertEquals(expectedEvent.register, actualEvent.register)
      maxOnsetErrorMs = maxOf(maxOnsetErrorMs, abs(expectedEvent.startMs - actualEvent.startMs))
      maxOffsetErrorMs = maxOf(maxOffsetErrorMs, abs(expectedEvent.endMs - actualEvent.endMs))
    }
    val oneFrameMs = 2048 * 1000.0 / sampleRate
    assertTrue(
      maxOnsetErrorMs <= oneFrameMs && maxOffsetErrorMs <= oneFrameMs,
      "Event timing error exceeded one analysis frame: onset=$maxOnsetErrorMs ms, offset=$maxOffsetErrorMs ms",
    )

    val mismatchReport = buildMismatchReport(expectedSeq, actualSeq)

    val expectedDuration = totalDuration16th(parsedNotes)
    val actualDuration = totalDuration16th(transcribed)

    assertTrue(
      mismatchReport.isEmpty(),
      "Transcribed notes differ:\n$mismatchReport",
    )
    assertTrue(
      abs(expectedDuration - actualDuration) <= 2,
      "Total duration drift too large. Expected=$expectedDuration, Actual=$actualDuration",
    )
  }

  @Test
  fun transcriptionRetainsMidiStyleStartingVolumesAndCrescendoNotation() {
    val expected =
      listOf(
        ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, 8, volume = 0.5f),
        ShakuhachiNoteWithRegister(ShakuhachiNote.TSU, ShakuhachiRegister.OTSU, 8, volume = 1f),
        ShakuhachiNoteWithRegister(
          ShakuhachiNote.RE,
          ShakuhachiRegister.OTSU,
          8,
          volume = 0.4f,
          volumeCrescendoCount = 2,
        ),
        ShakuhachiNoteWithRegister(
          ShakuhachiNote.CHI,
          ShakuhachiRegister.OTSU,
          8,
          volume = 0.2f,
          volumeFadeCount = 2,
        ),
        ShakuhachiNoteWithRegister(ShakuhachiNote.REST, ShakuhachiRegister.OTSU, 2),
        ShakuhachiNoteWithRegister(ShakuhachiNote.CHI, ShakuhachiRegister.OTSU, 8, volume = 1f),
      )
    val sampleRate = 48_000
    val samples = renderNotesToSamples(expected, ShakuhachiLength.L_1_8, bpm = 120, sampleRate = sampleRate)
    val transcribed =
      FluteTranscriptionEngine().transcribe(
        samples,
        sampleRate,
        FluteTranscriptionEngine.TranscriptionConfig(ShakuhachiLength.L_1_8, 120),
      )

    assertEquals(expected.map { it.note }, transcribed.map { it.note })
    val transcribedRest = transcribed.single { it.note == ShakuhachiNote.REST }
    assertEquals(2, transcribedRest.noteDuration)
    assertTrue(abs(transcribed[0].volume - 0.5f) < 0.15f, "First note volume: ${transcribed[0].volume}")
    assertTrue(abs(transcribed[1].volume - 1f) < 0.15f, "Loudest note volume: ${transcribed[1].volume}")
    assertTrue(abs(transcribed[2].volume - 0.4f) < 0.2f, "Crescendo starting volume: ${transcribed[2].volume}")
    assertTrue(abs(transcribed[3].volume - 0.2f) < 0.15f, "Fade starting volume: ${transcribed[3].volume}")
    assertEquals(2, transcribed[2].volumeCrescendoCount)
    assertEquals(2, transcribed[3].volumeFadeCount)

    val notation = SongNotationParser.toNotationString(transcribed, null)
    val reparsed = SongNotationParser.parseNotation(notation).second
    assertEquals(transcribed.map { (it.volume * 10f).roundToInt() / 10f }, reparsed.map { it.volume })
    assertEquals(transcribed.map { it.volumeFadeCount }, reparsed.map { it.volumeFadeCount })
    assertEquals(transcribed.map { it.volumeCrescendoCount }, reparsed.map { it.volumeCrescendoCount })
  }

  private fun renderSamePitchWithShortGap(
    frequency: Float,
    sampleRate: Int,
    noteDurationMs: Int,
    gapMs: Int,
  ): FloatArray {
    val noteSamples = noteDurationMs * sampleRate / 1000
    val gapSamples = gapMs * sampleRate / 1000
    val samples = FloatArray(noteSamples * 2 + gapSamples)
    for (index in samples.indices) {
      if (index !in noteSamples until noteSamples + gapSamples) {
        val phase = 2.0 * Math.PI * frequency * index / sampleRate
        samples[index] = (0.35 * kotlin.math.sin(phase) + 0.12 * kotlin.math.sin(2.0 * phase)).toFloat()
      }
    }
    return samples
  }

  private fun renderPitchSegments(
    segments: List<PitchSegment>,
    sampleRate: Int,
  ): FloatArray {
    val samples = FloatArray(segments.sumOf { it.durationMs * sampleRate / 1000 })
    val pitches = ShakuhachiPitchDatabase.getPitches(ShakuhachiLength.L_1_8, ShakuhachiRegister.OTSU)
    var sampleOffset = 0

    for (segment in segments) {
      val sampleCount = segment.durationMs * sampleRate / 1000
      val frequency = segment.note?.let { note -> pitches.first { it.note == note }.frequency }
      if (frequency != null) {
        for (index in 0 until sampleCount) {
          val phase = 2.0 * Math.PI * frequency * index / sampleRate
          samples[sampleOffset + index] = (0.35 * kotlin.math.sin(phase) + 0.12 * kotlin.math.sin(phase * 2.0)).toFloat()
        }
      }
      sampleOffset += sampleCount
    }

    return samples
  }

  private fun renderNotesToSamples(
    notes: List<ShakuhachiNoteWithRegister>,
    length: ShakuhachiLength,
    bpm: Int,
    sampleRate: Int,
  ): FloatArray = ToneGeneratorTestRenderer.renderNotes(notes, length, bpm, sampleRate)

  private data class TimedNoteEvent(
    val note: ShakuhachiNote,
    val register: ShakuhachiRegister,
    val startMs: Double,
    val endMs: Double,
  )

  private data class PitchSegment(
    val note: ShakuhachiNote?,
    val durationMs: Int,
  )

  private data class NoteSnapshot(
    val note: ShakuhachiNote,
    val register: ShakuhachiRegister,
    val duration: Int,
  )

  private fun simplifySequence(notes: List<ShakuhachiNoteWithRegister>): List<NoteSnapshot> =
    notes
      .filter { it.note != ShakuhachiNote.PHRASE_END }
      .map { NoteSnapshot(it.note, it.register, it.noteDuration) }

  private fun timedEvents(
    notes: List<ShakuhachiNoteWithRegister>,
    bpm: Int,
  ): List<TimedNoteEvent> {
    val events = ArrayList<TimedNoteEvent>(notes.size)
    val msPer16th = 60000.0 / bpm / 4.0
    var currentTimeMs = 0.0
    for (note in notes) {
      val endTimeMs = currentTimeMs + note.noteDuration * msPer16th
      if (note.note != ShakuhachiNote.PHRASE_END) {
        events.add(TimedNoteEvent(note.note, note.register, currentTimeMs, endTimeMs))
      }
      currentTimeMs = endTimeMs
    }
    return events
  }

  private fun buildMismatchReport(
    expected: List<NoteSnapshot>,
    actual: List<NoteSnapshot>,
  ): String {
    val maxSize = maxOf(expected.size, actual.size)
    val lines = ArrayList<String>(maxSize + 3)

    if (expected.size != actual.size) {
      lines.add("Length mismatch: expected=${expected.size}, actual=${actual.size}")
    }

    for (index in 0 until maxSize) {
      val expectedNote = expected.getOrNull(index)
      val actualNote = actual.getOrNull(index)
      val status = if (expectedNote == actualNote) "OK" else "MISMATCH"

      val expectedText = expectedNote?.let { "${it.note} ${it.register} d=${it.duration}" } ?: "<missing>"
      val actualText = actualNote?.let { "${it.note} ${it.register} d=${it.duration}" } ?: "<missing>"

      lines.add(
        "${index + 1}. $status | expected=$expectedText | actual=$actualText",
      )
    }

    return lines.filter { it.contains("MISMATCH") || it.contains("Length mismatch") }.joinToString("\n")
  }

  private fun totalDuration16th(notes: List<ShakuhachiNoteWithRegister>): Int =
    notes
      .filter { it.note != ShakuhachiNote.PHRASE_END }
      .sumOf { it.noteDuration }

  private fun renderSineWave(
    frequencyHz: Float,
    sampleRate: Int,
    durationMs: Int,
  ): FloatArray {
    val sampleCount = sampleRate * durationMs / 1000
    return FloatArray(sampleCount) { index ->
      (0.5 * sin(2.0 * PI * frequencyHz * index / sampleRate)).toFloat()
    }
  }

  private fun encodeWav16BitMono(
    samples: FloatArray,
    sampleRate: Int,
  ): ByteArray {
    val numChannels = 1
    val bitsPerSample = 16
    val bytesPerSample = bitsPerSample / 8
    val dataSize = samples.size * bytesPerSample
    val headerSize = 44
    val totalSize = headerSize + dataSize
    val byteRate = sampleRate * numChannels * bytesPerSample
    val blockAlign = numChannels * bytesPerSample

    val bytes = ByteArray(totalSize)

    fun writeString(
      offset: Int,
      value: String,
    ) {
      value.encodeToByteArray().copyInto(bytes, offset, 0, value.length)
    }

    fun writeIntLE(
      offset: Int,
      value: Int,
    ) {
      bytes[offset] = (value and 0xFF).toByte()
      bytes[offset + 1] = ((value shr 8) and 0xFF).toByte()
      bytes[offset + 2] = ((value shr 16) and 0xFF).toByte()
      bytes[offset + 3] = ((value shr 24) and 0xFF).toByte()
    }

    fun writeShortLE(
      offset: Int,
      value: Int,
    ) {
      bytes[offset] = (value and 0xFF).toByte()
      bytes[offset + 1] = ((value shr 8) and 0xFF).toByte()
    }

    writeString(0, "RIFF")
    writeIntLE(4, totalSize - 8)
    writeString(8, "WAVE")

    writeString(12, "fmt ")
    writeIntLE(16, 16)
    writeShortLE(20, 1) // PCM
    writeShortLE(22, numChannels)
    writeIntLE(24, sampleRate)
    writeIntLE(28, byteRate)
    writeShortLE(32, blockAlign)
    writeShortLE(34, bitsPerSample)

    writeString(36, "data")
    writeIntLE(40, dataSize)

    var offset = headerSize
    for (s in samples) {
      val clamped = s.coerceIn(-1.0f, 1.0f)
      val sample = (clamped * Short.MAX_VALUE).roundToInt()
      writeShortLE(offset, sample)
      offset += 2
    }

    return bytes
  }
}
