package com.shaku.hero.audio

import com.shaku.hero.data.JvmAudioFileReader
import com.shaku.hero.data.JvmMidiResourceReader
import com.shaku.hero.data.MidiParser
import com.shaku.hero.data.MidiShakuConverter
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiPitchDatabase
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BundledMidiToneRoundTripTest {
  @Test
  fun tenSeededBundledMidiTracksRoundTripThroughToneGenerator() {
    val midiParser = MidiParser(JvmMidiResourceReader())
    val converter = MidiShakuConverter(midiParser, transcribeVolumeDynamics = false)
    val midiFiles =
      File("src/commonMain/resources/midi")
        .listFiles()
        ?.filter { file -> file.isFile && file.extension.equals("mid", ignoreCase = true) }
        ?.map { file -> file.nameWithoutExtension }
        ?.sorted()
        ?: emptyList()
    assertTrue(midiFiles.isNotEmpty(), "No bundled MIDI resource files were found")

    val selectedSongs =
      midiFiles
        .shuffled(Random(SELECTION_SEED))
        .asSequence()
        .mapNotNull { fileName ->
          converter.processFile("$fileName.mid").candidates.firstOrNull()?.song?.let { song ->
            if (song.notes.any { note -> note.note != ShakuhachiNote.REST && note.note != ShakuhachiNote.PHRASE_END }) {
              fileName to song
            } else {
              null
            }
          }
        }.take(SAMPLE_SIZE)
        .toList()

    assertEquals(SAMPLE_SIZE, selectedSongs.size, "Expected ten compatible MIDI tracks from the bundled resources")

    val transcriber = AudioFileTranscriber(JvmAudioFileReader())
    val sampleResults =
      selectedSongs.map { selectedSong ->
        val fileName = selectedSong.first
        val song = selectedSong.second
        val length = song.recommendedLength ?: ShakuhachiLength.L_1_8
        val bpm = (song.initialTempoBpm ?: DEFAULT_BPM.toFloat()).toInt().coerceIn(MIN_BPM, MAX_BPM)
        val notationNotes = mergeAdjacentSameNotes(song.notes, bpm)
        val renderedAudio = ToneGeneratorTestRenderer.renderNotes(notationNotes, length, bpm, SAMPLE_RATE)
        val transcription =
          transcriber.transcribeSamples(
            audioSamples = renderedAudio,
            sampleRate = SAMPLE_RATE,
            preferredLength = length,
            bpmOverride = bpm,
            disableVolumeDynamics = true,
          )
        val expectedEvents = evaluationEvents(notationNotes, length, bpm)
        val actualEvents = evaluationEvents(transcription.notes, transcription.length, bpm)
        assertTrue(actualEvents.any { event -> event.pitchCents != null }, "$fileName produced no detected pitches")
        val metrics = TranscriptionEventEvaluator.evaluate(expectedEvents, actualEvents)
        println(
          "$fileName: track=${song.versionLabel}, length=$length, detectedLength=${transcription.length}, bpm=$bpm, " +
            "midiEvents=${song.notes.size}, normalizedEvents=${expectedEvents.size}, detectedEvents=${actualEvents.size}, " +
            "eventF1=${percent(metrics.f1)}, insertions=${metrics.insertions}, " +
            "deletions=${metrics.deletions}, substitutions=${metrics.substitutions}, " +
            "pitchCountDelta=${metrics.pitchNoteCountDelta}, " +
            "relativeCents=${metrics.relativeCentsMatched}/${metrics.relativeCentsCompared}, " +
            "meanDurationError=${metrics.meanAbsoluteDurationErrorPercent?.let(::format)}%, " +
            "meanOnsetError=${metrics.meanAbsoluteOnsetErrorMs?.let(::format)}ms",
        )
        metrics
      }

    val totalMatched = sampleResults.sumOf { metrics -> metrics.matchedEvents }
    val totalInsertions = sampleResults.sumOf { metrics -> metrics.insertions }
    val totalDeletions = sampleResults.sumOf { metrics -> metrics.deletions }
    val totalSubstitutions = sampleResults.sumOf { metrics -> metrics.substitutions }
    val precision = totalMatched.toDouble() / (totalMatched + totalInsertions + totalSubstitutions)
    val recall = totalMatched.toDouble() / (totalMatched + totalDeletions + totalSubstitutions)
    val f1 = 2.0 * precision * recall / (precision + recall)
    val pitchCountDifference = sampleResults.sumOf { metrics -> abs(metrics.pitchNoteCountDelta) }
    val relativeCentsMatched = sampleResults.sumOf { metrics -> metrics.relativeCentsMatched }
    val relativeCentsCompared = sampleResults.sumOf { metrics -> metrics.relativeCentsCompared }
    val relativeCentsPercent = relativeCentsMatched.toDouble() / relativeCentsCompared
    val meanDurationError =
      sampleResults.mapNotNull { metrics -> metrics.meanAbsoluteDurationErrorPercent }.average()
    val meanOnsetError =
      sampleResults.mapNotNull { metrics -> metrics.meanAbsoluteOnsetErrorMs }.average()
    println(
      "Tone-generator MIDI round trip: files=${selectedSongs.joinToString { item -> item.first }}, " +
        "matched=$totalMatched, insertions=$totalInsertions, deletions=$totalDeletions, " +
        "substitutions=$totalSubstitutions, pitchCountAbsDelta=$pitchCountDifference, eventF1=${percent(f1)}, " +
        "relativeCents=$relativeCentsMatched/$relativeCentsCompared (${percent(relativeCentsPercent)}%), " +
        "meanDurationError=${format(meanDurationError)}%, meanOnsetError=${format(meanOnsetError)}ms, " +
        "baseline=(eventF1=${percent(BASELINE_EVENT_F1)}, relativeCents=${percent(BASELINE_RELATIVE_CENTS_PERCENT)}%, " +
        "pitchCountAbsDelta=$BASELINE_PITCH_COUNT_ABS_DELTA, durationError=${format(BASELINE_DURATION_ERROR_PERCENT)}%, " +
        "onsetError=${format(BASELINE_ONSET_ERROR_MS)}ms)",
    )
    assertTrue(
      f1 >= BASELINE_EVENT_F1 - MAX_EVENT_F1_DROP,
      "Aggregate event F1 ${percent(f1)}% is more than ${percent(MAX_EVENT_F1_DROP)}pp below baseline.",
    )
    assertTrue(
      relativeCentsPercent >= BASELINE_RELATIVE_CENTS_PERCENT - MAX_RELATIVE_CENTS_DROP,
      "Relative-cents match ${percent(relativeCentsPercent)}% is more than " +
        "${percent(MAX_RELATIVE_CENTS_DROP)}pp below baseline.",
    )
    assertTrue(
      pitchCountDifference <= BASELINE_PITCH_COUNT_ABS_DELTA + MAX_PITCH_COUNT_DELTA_INCREASE,
      "Pitch-event count delta $pitchCountDifference exceeds the baseline allowance.",
    )
    assertTrue(
      meanDurationError <= BASELINE_DURATION_ERROR_PERCENT + MAX_DURATION_ERROR_INCREASE,
      "Mean duration error ${format(meanDurationError)}% exceeds the baseline allowance.",
    )
    assertTrue(
      meanOnsetError <= BASELINE_ONSET_ERROR_MS + MAX_ONSET_ERROR_INCREASE_MS,
      "Mean onset error ${format(meanOnsetError)}ms exceeds the baseline allowance.",
    )
  }

  private fun mergeAdjacentSameNotes(
    notes: List<ShakuhachiNoteWithRegister>,
    bpm: Int,
  ): List<ShakuhachiNoteWithRegister> {
    val merged = ArrayList<ShakuhachiNoteWithRegister>(notes.size)
    for (note in notes) {
      val previous = merged.lastOrNull()
      if (
        previous != null &&
        note.note != ShakuhachiNote.REST &&
        note.note != ShakuhachiNote.PHRASE_END &&
        previous.note == note.note &&
        previous.register == note.register
      ) {
        val measuredDurationMs =
          if (previous.measuredDurationMs != null || note.measuredDurationMs != null) {
            (previous.measuredDurationMs ?: gridDurationMs(previous.noteDuration, bpm)) +
              (note.measuredDurationMs ?: gridDurationMs(note.noteDuration, bpm))
          } else {
            null
          }
        merged[merged.lastIndex] =
          previous.copy(
            noteDuration = previous.noteDuration + note.noteDuration,
            measuredDurationMs = measuredDurationMs,
          )
      } else {
        merged.add(note)
      }
    }
    return merged
  }

  private fun gridDurationMs(
    noteDuration: Int,
    bpm: Int,
  ): Long = (noteDuration * SIXTEENTH_MS_PER_BPM / bpm).toLong()

  private fun evaluationEvents(
    notes: List<ShakuhachiNoteWithRegister>,
    length: ShakuhachiLength,
    bpm: Int,
  ): List<EvaluationEvent> =
    notes
      .filter { note -> note.note != ShakuhachiNote.PHRASE_END }
      .map { note ->
        val frequency =
          if (note.note == ShakuhachiNote.REST) {
            null
          } else {
            ShakuhachiPitchDatabase
              .getPitches(length, note.register)
              .first { pitch -> pitch.note == note.note }
              .frequency
              .toDouble() * 2.0.pow(note.pitchBend.toDouble() / 12.0)
          }
        EvaluationEvent(
          pitchCents = frequency?.let { pitchHz -> 1200.0 * ln(pitchHz) / LN_TWO },
          durationMs = note.measuredDurationMs?.toDouble() ?: note.noteDuration * SIXTEENTH_MS_PER_BPM / bpm,
        )
      }

  private fun percent(value: Double): String = format(value * 100.0)

  private fun format(value: Double): String = String.format(Locale.ROOT, "%.1f", value)

  private companion object {
    const val DEFAULT_BPM = 80
    const val MIN_BPM = 40
    const val MAX_BPM = 120
    const val SAMPLE_RATE = 22_050
    const val SAMPLE_SIZE = 10
    const val SELECTION_SEED = 0x5EED
    const val LN_TWO = 0.6931471805599453
    const val SIXTEENTH_MS_PER_BPM = 15_000.0
    // Fixed 0x5EED baseline; independent tolerances prevent gains on one metric from hiding another's regression.

    const val BASELINE_EVENT_F1 = 0.778
    const val MAX_EVENT_F1_DROP = 0.03
    const val BASELINE_RELATIVE_CENTS_PERCENT = 0.873
    const val MAX_RELATIVE_CENTS_DROP = 0.03
    const val BASELINE_PITCH_COUNT_ABS_DELTA = 96
    const val MAX_PITCH_COUNT_DELTA_INCREASE = 10
    const val BASELINE_DURATION_ERROR_PERCENT = 40.9
    const val MAX_DURATION_ERROR_INCREASE = 5.0
    const val BASELINE_ONSET_ERROR_MS = 352.0
    const val MAX_ONSET_ERROR_INCREASE_MS = 50.0
  }
}
