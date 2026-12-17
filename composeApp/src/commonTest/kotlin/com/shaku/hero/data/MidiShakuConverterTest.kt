package com.shaku.hero.data

import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlin.math.roundToLong
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MidiShakuConverterTest {
  private lateinit var converter: MidiShakuConverter
  private lateinit var volumeNeutralConverter: MidiShakuConverter

  @BeforeTest
  fun setup() {
    val reader =
      object : MidiResourceReader {
        override fun getMidiFilesFromResources(): List<String> = emptyList()

        override fun readFileAsBytes(filePath: String): ByteArray = ByteArray(0)
      }
    val parser = MidiParser(reader)
    converter = MidiShakuConverter(parser)
    volumeNeutralConverter = MidiShakuConverter(parser, transcribeVolumeDynamics = false)
  }

  @Test
  fun testComputeSongComplexity() {
    val otsuNotes =
      listOf(
        ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, 4),
        ShakuhachiNoteWithRegister(ShakuhachiNote.TSU, ShakuhachiRegister.OTSU, 4),
      )
    // Complexity should be 0 (all Otsu, no meri)
    assertEquals(0, MidiShakuConverter.computeSongComplexity(otsuNotes))

    val kanNotes =
      listOf(
        ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.KAN, 4),
      )
    // Complexity: 5 (Kan) / 1 note = 5
    assertEquals(5, MidiShakuConverter.computeSongComplexity(kanNotes))

    val meriNotes =
      listOf(
        ShakuhachiNoteWithRegister(ShakuhachiNote.RO_M, ShakuhachiRegister.OTSU, 4),
      )
    // Complexity: 3 (Meri) / 1 note = 3
    assertEquals(3, MidiShakuConverter.computeSongComplexity(meriNotes))
  }

  @Test
  fun testConvertMidiToShakuhachiNotes_Simple() {
    // RO in D (Standard 1.8 shakuhachi) is MIDI 62 (D4)
    // Let's assume the converter finds a scale that fits.
    // Ro=62, Tsu=65, Re=67, Chi=69, Ri=72, Hi=74
    val tempoBPM = 120f

    val midiNotes =
      listOf(
        MidiNote(62, 0, 500),
        MidiNote(65, 500, 500),
        MidiNote(67, 1000, 500),
        MidiNote(69, 1500, 500),
        MidiNote(72, 2000, 500),
        MidiNote(74, 2500, 500),
        MidiNote(74, 3000, 500),
        MidiNote(72, 3500, 500),
        MidiNote(69, 4000, 500),
        MidiNote(67, 4500, 500),
      )

    val result = converter.convertMidiToShakuhachiNotes(midiNotes, tempoBPM)

    assertNull(result.error)
    // MIDI Gaps are now separate REST notes if they are significant.
    // In this test there are no gaps.
    assertEquals(10, result.notes.size)
    assertEquals(ShakuhachiNote.RO, result.notes[0].note)
    assertEquals(ShakuhachiNote.TSU, result.notes[1].note)
    assertEquals(ShakuhachiNote.RE, result.notes[2].note)
    assertEquals(ShakuhachiNote.CHI, result.notes[3].note)
    assertEquals(ShakuhachiNote.RI, result.notes[4].note)
    assertEquals(ShakuhachiNote.HI, result.notes[5].note)
    assertEquals(KinkoNoteTiming(20, 4), result.noteTimings[5])
    assertEquals(KinkoNoteTiming(24, 4), result.noteTimings[6])
    assertEquals(result.notes.size, result.noteTimings.size)
    assertEquals(KinkoNoteTiming(0, 4), result.noteTimings.first())

    val scoreTiming =
      KinkoScoreTiming.fromMidiEvents(
        result.notes,
        result.noteTimings,
        TimeSignature.COMMON_TIME,
        emptyList(),
      )
    assertEquals(KinkoBeatPoint(0, KinkoBeatSide.DOWNBEAT), scoreTiming.beatPoints.first())
    assertEquals(KinkoBeatPoint(2, KinkoBeatSide.UPBEAT, silent = true), scoreTiming.beatPoints[1])
    assertEquals(KinkoBeatPoint(4, KinkoBeatSide.DOWNBEAT), scoreTiming.beatPoints[2])
  }

  @Test
  fun representsPositiveMidiNoteGapAsRest() {
    val midiNotes =
      listOf(
        MidiNote(62, 0, 250),
        MidiNote(65, 500, 500),
        MidiNote(67, 1_000, 500),
        MidiNote(69, 1_500, 500),
        MidiNote(72, 2_000, 500),
        MidiNote(74, 2_500, 500),
        MidiNote(74, 3_000, 500),
        MidiNote(72, 3_500, 500),
        MidiNote(69, 4_000, 500),
        MidiNote(67, 4_500, 500),
      )

    val result = converter.convertMidiToShakuhachiNotes(midiNotes, tempoBPM = 120f)

    assertNull(result.error)
    assertEquals(ShakuhachiNote.RO, result.notes[0].note)
    assertEquals(ShakuhachiNote.REST, result.notes[1].note)
    assertEquals(KinkoNoteTiming(2, 2), result.noteTimings[1])
    assertEquals(ShakuhachiNote.TSU, result.notes[2].note)
    assertEquals(KinkoNoteTiming(4, 4), result.noteTimings[2])
  }

  @Test
  fun preservesMidiVolumeCurveThroughSongConversion() {
    val midiNotes =
      listOf(62, 65, 67, 69, 72, 74, 74, 72, 69, 67)
        .mapIndexed { index, midi ->
          val curve =
            if (index == 0) {
              listOf(NoteExpressionPoint(0.0, expression = 0.25f), NoteExpressionPoint(2.0, expression = 0.75f))
            } else {
              emptyList()
            }
          MidiNote(midi, index * 500L, 500, expression = 0.25f, expressionCurve = curve)
        }

    val result = converter.convertMidiToShakuhachiNotes(midiNotes, 120f)

    assertNull(result.error)
    assertEquals(0.25f, result.notes.first().expression)
    val finalExpression =
      result.notes
        .first()
        .expressionCurve
        .last()
        .expression
    assertEquals(0.75f, finalExpression)
  }

  @Test
  fun canDisableMidiVolumeDynamicsWithoutRemovingPitchExpression() {
    val midiNotes =
      listOf(62, 65, 67, 69, 72, 74, 74, 72, 69, 67)
        .mapIndexed { index, midi ->
          MidiNote(
            midiNumber = midi,
            startTimeMs = index * 500L,
            durationMs = 500,
            velocity = if (index == 0) 0.25f else 0.8f,
            tremoloAmplitude = 0.6f,
            expression = 0.25f,
            expressionCurve =
              if (index == 0) {
                listOf(
                  NoteExpressionPoint(0.0, pitchBend = 0.25f, vibrato = 0.5f, tremoloAmplitude = 0.4f, expression = 0.25f),
                  NoteExpressionPoint(2.0, pitchBend = -0.1f, tremoloAmplitude = 0.7f, expression = 0.75f),
                )
              } else {
                emptyList()
              },
          )
        }

    val result = volumeNeutralConverter.convertMidiToShakuhachiNotes(midiNotes, 120f)
    assertNull(result.error)
    val note = result.notes.first()

    assertEquals(1f, note.volume)
    assertEquals(1f, note.attackStrength)
    assertEquals(1f, note.expression)
    assertEquals(0f, note.tremoloAmplitude)
    assertEquals(0, note.volumeFadeCount)
    assertEquals(0, note.volumeCrescendoCount)
    assertEquals(0.25f, note.pitchBend)
    assertEquals(0.5f, note.vibrato)
    assertNull(note.expressionCurve.first().expression)
    assertNull(note.expressionCurve.first().tremoloAmplitude)
    assertEquals(0.25f, note.expressionCurve.first().pitchBend)
    assertEquals(0.5f, note.expressionCurve.first().vibrato)
  }

  @Test
  fun midiLinearVolumeFadeExportsAsNotationFade() {
    val midiNotes =
      listOf(62, 65, 67, 69, 72, 74, 74, 72, 69, 67)
        .mapIndexed { index, midi ->
          val curve =
            if (index == 0) {
              listOf(
                NoteExpressionPoint(0.0, expression = 1f),
                NoteExpressionPoint(2.0, expression = 0.875f),
                NoteExpressionPoint(4.0, expression = 0.75f),
              )
            } else {
              emptyList()
            }
          MidiNote(midi, index * 500L, 500, expression = 1f, expressionCurve = curve)
        }

    val converted = converter.convertMidiToShakuhachiNotes(midiNotes, 120f)
    assertNull(converted.error)

    val notation = SongNotationParser.toNotationString(listOf(converted.notes.first()), null)
    val reparsedNote = SongNotationParser.parseNotation(notation).second.single()
    val convertedInitialExpression =
      converted.notes
        .first()
        .expressionCurve
        .first()
        .expression

    assertEquals(1, reparsedNote.volumeFadeCount)
    assertEquals(1f, convertedInitialExpression)
  }

  @Test
  fun midiLinearVolumeCrescendoExportsAsNotationCrescendo() {
    val midiNotes =
      listOf(62, 65, 67, 69, 72, 74, 74, 72, 69, 67)
        .mapIndexed { index, midi ->
          val curve =
            if (index == 0) {
              listOf(
                NoteExpressionPoint(0.0, expression = 0.25f),
                NoteExpressionPoint(2.0, expression = 0.5f),
                NoteExpressionPoint(4.0, expression = 0.75f),
              )
            } else {
              emptyList()
            }
          MidiNote(midi, index * 500L, 500, expression = 0.25f, expressionCurve = curve)
        }
    val converted = converter.convertMidiToShakuhachiNotes(midiNotes, 120f)
    assertNull(converted.error)

    val notation = SongNotationParser.toNotationString(listOf(converted.notes.first()), null)
    val reparsedNote = SongNotationParser.parseNotation(notation).second.single()

    assertEquals(2, reparsedNote.volumeCrescendoCount)
  }

  @Test
  fun midiExpressionCurveOnShortNoteDoesNotBecomeVolumeSuffix() {
    val midiNotes =
      listOf(62, 65, 67, 69, 72, 74, 74, 72, 69, 67)
        .mapIndexed { index, midi ->
          val curve =
            if (index == 0) {
              listOf(
                NoteExpressionPoint(0.0, expression = 0.5f),
                NoteExpressionPoint(1.0, expression = 0.75f),
                NoteExpressionPoint(2.0, expression = 1f),
              )
            } else {
              emptyList()
            }
          MidiNote(midi, index * 250L, 250, expression = 0.5f, expressionCurve = curve)
        }
    val converted = converter.convertMidiToShakuhachiNotes(midiNotes, 120f)
    assertNull(converted.error)

    val notation = SongNotationParser.toNotationString(listOf(converted.notes.first()), null)
    val reparsedNote = SongNotationParser.parseNotation(notation).second.single()

    assertEquals(4, reparsedNote.noteDuration)
    assertEquals(0, reparsedNote.volumeCrescendoCount)
  }

  @Test
  fun midiVelocityIsNormalizedAndPreservedByNotationExport() {
    val midiNotes =
      listOf(62, 65, 67, 69, 72, 74, 74, 72, 69, 67)
        .mapIndexed { index, midi ->
          MidiNote(
            midiNumber = midi,
            startTimeMs = index * 500L,
            durationMs = 500,
            velocity = if (index == 1) 0.8f else 1f,
          )
        }
    val converted = converter.convertMidiToShakuhachiNotes(midiNotes, 120f)
    assertNull(converted.error)
    val notation = SongNotationParser.toNotationString(converted.notes.take(2), null)
    val reparsed = SongNotationParser.parseNotation(notation).second

    assertEquals(1f, reparsed[0].volume)
    assertEquals(0.8f, reparsed[1].volume)
  }

  @Test
  fun midiReleaseVelocityUsesDefaultOrBoundedPlaybackRelease() {
    val notes =
      listOf(0f, 1f / 127f, 0.75f).mapIndexed { index, releaseVelocity ->
        MidiNote(midiNumber = 62 + index, startTimeMs = index * 500L, durationMs = 500, releaseVelocity = releaseVelocity)
      }

    val converted = converter.convertMidiToShakuhachiNotes(notes, 120f)

    assertNull(converted.error)
    assertEquals(listOf(0.5f, 0.25f, 0.75f), converted.notes.map { it.releaseStrength })
  }

  @Test
  fun overlappingNoteSelectionUsesPitchBendDistance() {
    val midiPitches = listOf(62, 64, 65, 67, 69, 72, 74, 74, 72, 69, 67)
    val overlappingLine =
      listOf(MidiNote(62, 0, 1000)) +
        listOf(
          MidiNote(63, 500, 1000, pitchBend = 1f),
          MidiNote(64, 500, 1000, pitchBend = -2f),
        ) +
        midiPitches.drop(2).mapIndexed { index, midi -> MidiNote(midi, (index + 3) * 500L, 500) }

    val actual = converter.convertMidiToShakuhachiNotes(overlappingLine, 120f)

    assertNull(actual.error)
    assertEquals(-2f, actual.notes[1].pitchBend)
  }

  @Test
  fun oneTickOverlapDoesNotHideFollowingMidiMelody() {
    val pitches = listOf(62, 65, 67, 69, 72, 74, 74, 72, 69, 67)
    val melody =
      pitches.mapIndexed { index, pitch ->
        sourceMidiNote(
          midiNumber = pitch,
          startTick = index * 1920L,
          endTick = (index + 1) * 1920L,
        )
      }
    val transientNote = sourceMidiNote(midiNumber = 63, startTick = 1922, endTick = 1923, velocity = 1f)

    val result = converter.convertMidiToShakuhachiNotes(melody + transientNote, 120f)

    assertNull(result.error)
  }

  @Test
  fun interruptedNoteResumesWithRebasedControllerStateAndInRangeCurve() {
    val curvedNote =
      sourceMidiNote(
        midiNumber = 62,
        startTick = 0,
        endTick = 3840,
        expression = 0.2f,
        expressionCurve =
          listOf(
            NoteExpressionPoint(0.0, pitchBend = 0f, expression = 0.2f),
            NoteExpressionPoint(2.0, pitchBend = 1f),
            NoteExpressionPoint(5.0, pitchBend = 2f, expression = 0.6f),
            NoteExpressionPoint(7.0, pitchBend = 3f),
          ),
      )
    val interruptingNote = sourceMidiNote(midiNumber = 65, startTick = 1920, endTick = 2880, velocity = 1f)
    val continuationPitches = listOf(67, 69, 72, 74, 72, 69, 67, 65, 62, 64)
    val continuation =
      continuationPitches.mapIndexed { index, pitch ->
        sourceMidiNote(
          midiNumber = pitch,
          startTick = 3840 + index * 1920L,
          endTick = 3840 + (index + 1) * 1920L,
        )
      }

    val result = converter.convertMidiToShakuhachiNotes(listOf(curvedNote, interruptingNote) + continuation, 120f)

    assertNull(result.error)
    val resumedNote = result.notes.firstOrNull { note -> note.pitchBend == 2f }
    assertNotNull(resumedNote)
    assertEquals(listOf(0.0, 1.0), resumedNote.expressionCurve.map { point -> point.positionInSixteenths })
    assertEquals(2f, resumedNote.expressionCurve.first().pitchBend)
    assertEquals(0.6f, resumedNote.expressionCurve.first().expression)
    assertEquals(3f, resumedNote.expressionCurve.last().pitchBend)
  }

  @Test
  fun midiSemitoneMappingPreservesAbsoluteOnePointEightPitch() {
    val midiNotes =
      listOf(62, 63, 67, 69, 72, 74, 74, 72, 69, 67)
        .mapIndexed { index, midi -> MidiNote(midi, index * 500L, 500) }

    val result = converter.convertMidiToShakuhachiNotes(midiNotes, 120f)

    assertNull(result.error)
    assertEquals(ShakuhachiNote.TSU_DM, result.notes[1].note)
    val standardPitches = ShakuhachiPitchDatabase.getPitchesWithRegister(ShakuhachiLength.L_1_8)
    val mergedPitches = listOf(62, 63, 67, 69, 72, 74, 74, 72, 69, 67)
    for (index in mergedPitches.indices) {
      val resultNote = result.notes[index]
      val pitch = standardPitches.first { it.note == resultNote.note && it.register == resultNote.register }
      assertEquals(mergedPitches[index], NoteFrequencyConverter.frequencyToMidiNote(pitch.frequency))
    }
  }

  @Test
  fun convertsShortMelodiesWithoutMinimumLengthGate() {
    val midiNotes =
      listOf(62, 65, 67).mapIndexed { index, pitch ->
        sourceMidiNote(
          midiNumber = pitch,
          startTick = index * 1920L,
          endTick = (index + 1) * 1920L,
        )
      }

    val result = converter.convertMidiToShakuhachiNotes(midiNotes, 120f)

    assertNull(result.error)
    assertEquals(3, result.notes.size)
    assertEquals(listOf(0, 4, 8), result.noteTimings.map { timing -> timing.onsetInSixteenths })
  }

  @Test
  fun rejectsMidiWithNoPlayableNoteSegments() {
    val result = converter.convertMidiToShakuhachiNotes(listOf(MidiNote(62, 0, 0)), 120f)

    assertEquals("No convertible note segments in midi", result.error)
    assertTrue(result.notes.isEmpty())
  }

  @Test
  fun preservesSinglePitchReattacksAndOffersExplicitSimplification() {
    val midiNotes =
      (0..2).map { index ->
        sourceMidiNote(
          midiNumber = 62,
          startTick = index * 1920L,
          endTick = (index + 1) * 1920L,
        )
      }

    val faithful = converter.convertMidiToShakuhachiNotes(midiNotes, 120f)
    val simplified =
      converter.convertMidiToShakuhachiNotes(
        midiNotes,
        120f,
        MidiNoteSimplificationMode.MERGE_TOUCHING_REATTACKS,
      )

    assertNull(faithful.error)
    assertEquals(3, faithful.notes.size)
    assertEquals(
      listOf(KinkoNoteTiming(0, 4), KinkoNoteTiming(4, 4), KinkoNoteTiming(8, 4)),
      faithful.noteTimings,
    )
    assertNull(simplified.error)
    assertEquals(1, simplified.notes.size)
    assertEquals(listOf(KinkoNoteTiming(0, 12)), simplified.noteTimings)
  }

  @Test
  fun returnsAllConvertibleTracksInInstrumentAndPitchFitOrder() {
    val pitches = listOf(62, 65, 67, 69, 72, 74, 72, 69, 67, 65)
    val midiBytes =
      buildMidiFile(
        buildNoteTrack(channel = 0, pitches = pitches, program = 73),
        buildNoteTrack(channel = 1, pitches = pitches, program = 106),
        buildNoteTrack(channel = 2, pitches = pitches, program = 77),
      )
    val parser =
      MidiParser(
        object : MidiResourceReader {
          override fun getMidiFilesFromResources(): List<String> = emptyList()

          override fun readFileAsBytes(filePath: String): ByteArray = midiBytes
        },
      )

    val result = MidiShakuConverter(parser).processFile("ranked.mid")

    assertNull(result.failure)
    assertEquals(3, result.candidates.size)
    val candidates = result.candidates
    val shakuhachiSong = candidates[0].song
    val shamisenSong = candidates[1].song
    val fluteSong = candidates[2].song
    val shakuhachiLabel = shakuhachiSong.versionLabel ?: ""
    val shamisenLabel = shamisenSong.versionLabel ?: ""
    val fluteLabel = fluteSong.versionLabel ?: ""
    assertTrue(shakuhachiLabel.contains("Shakuhachi"))
    assertTrue(shamisenLabel.contains("Shamisen"))
    assertTrue(fluteLabel.contains("Flute"))
    assertTrue(result.candidates[0].recommendationReason.contains("preferred instrument family"))
    assertTrue(result.candidates.all { candidate -> candidate.fitScore >= 0 })
  }

  @Test
  fun distinguishesInvalidUnsupportedAndUnsuitableMidiFiles() {
    val invalidResult = converter.processFile("invalid.mid")
    assertEquals(MidiImportFailureKind.INVALID_FILE, invalidResult.failure?.kind)

    val unsupportedBytes =
      buildMidiFile(
        buildNoteTrack(
          channel = 0,
          pitches = listOf(62, 65, 67, 69, 72, 74, 72, 69, 67, 65),
        ),
      ).apply {
        this[12] = 0x80.toByte()
      }
    val unsupportedParser =
      MidiParser(
        object : MidiResourceReader {
          override fun getMidiFilesFromResources(): List<String> = emptyList()

          override fun readFileAsBytes(filePath: String): ByteArray = unsupportedBytes
        },
      )
    val unsupportedResult = MidiShakuConverter(unsupportedParser).processFile("smpte.mid")
    assertEquals(MidiImportFailureKind.UNSUPPORTED_FORMAT, unsupportedResult.failure?.kind)

    val percussionBytes =
      buildMidiFile(
        buildNoteTrack(
          GENERAL_MIDI_PERCUSSION_CHANNEL,
          listOf(62, 65, 67, 69, 72, 74, 72, 69, 67, 65),
        ),
      )
    val percussionParser =
      MidiParser(
        object : MidiResourceReader {
          override fun getMidiFilesFromResources(): List<String> = emptyList()

          override fun readFileAsBytes(filePath: String): ByteArray = percussionBytes
        },
      )
    val unsuitableResult = MidiShakuConverter(percussionParser).processFile("drums.mid")
    assertEquals(MidiImportFailureKind.NO_SUITABLE_TRACKS, unsuitableResult.failure?.kind)
    val unsuitableReason = unsuitableResult.failure?.message.orEmpty()
    assertTrue(unsuitableReason.contains("percussion channel 10"))
  }

  @Test
  fun generalMidiPercussionChannelIsNotImportedAsPitchedMelody() {
    val midiBytes =
      buildMidiFile(
        buildNoteTrack(
          GENERAL_MIDI_PERCUSSION_CHANNEL,
          listOf(62, 65, 67, 69, 72, 74, 72, 69, 67, 65),
        ),
      )
    val parser =
      MidiParser(
        object : MidiResourceReader {
          override fun getMidiFilesFromResources(): List<String> = emptyList()

          override fun readFileAsBytes(filePath: String): ByteArray = midiBytes
        },
      )
    val track = parser.parseMidiFile("drums.mid").tracks.single()

    assertEquals(GENERAL_MIDI_PERCUSSION_CHANNEL, track.channel)
    assertEquals("Percussion", track.instrumentName)
    assertEquals(10, track.notes.size)
    val midiConverter = MidiShakuConverter(parser)
    assertNull(midiConverter.convertMidiToShakuhachiNotes(track.notes, track.tempoBPM).error)
    val result = midiConverter.processFile("drums.mid")
    assertTrue(result.candidates.isEmpty())
    assertEquals(MidiImportFailureKind.NO_SUITABLE_TRACKS, result.failure?.kind)
  }

  private fun sourceMidiNote(
    midiNumber: Int,
    startTick: Long,
    endTick: Long,
    velocity: Float = 0.8f,
    pitchBend: Float = 0f,
    expression: Float = 1f,
    expressionCurve: List<NoteExpressionPoint> = emptyList(),
  ): MidiNote {
    val startTimeMs = (startTick * 500.0 / 1920.0).roundToLong()
    val endTimeMs = (endTick * 500.0 / 1920.0).roundToLong()
    return MidiNote(
      midiNumber = midiNumber,
      startTimeMs = startTimeMs,
      durationMs = (endTimeMs - startTimeMs).toInt(),
      velocity = velocity,
      pitchBend = pitchBend,
      expression = expression,
      startTimeInSixteenths = startTick * 4.0 / 1920.0,
      durationInSixteenths = (endTick - startTick) * 4.0 / 1920.0,
      expressionCurve = expressionCurve,
      startTick = startTick,
      endTick = endTick,
    )
  }

  private fun buildNoteTrack(
    channel: Int,
    pitches: List<Int>,
    program: Int? = null,
  ): ByteArray {
    val bytes = mutableListOf<Byte>()
    if (program != null) {
      bytes.add(0x00)
      bytes.add((0xC0 or channel).toByte())
      bytes.add(program.toByte())
    }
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

  private fun buildMidiFile(vararg trackData: ByteArray): ByteArray {
    val bytes = mutableListOf<Byte>()
    bytes.addAll("MThd".encodeToByteArray().toList())
    bytes.addAll(byteArrayOf(0, 0, 0, 6, 0, 1, 0, trackData.size.toByte(), 1, 0xE0.toByte()).toList())
    trackData.forEach { track ->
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
