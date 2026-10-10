package com.shaku.hero.data

import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * Utility class for converting between musical notes and frequencies.
 *
 * This provides two main functions:
 * 1. Convert a note name (e.g., "C", "D#", "A4") to frequency in Hz
 * 2. Convert a frequency in Hz to a western note name (e.g., "A4", "C#3")
 */
object NoteFrequencyConverter {
  private const val A4_FREQUENCY = 440.0f // Standard tuning frequency for A4
  private val NOTE_NAMES = listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")

  /**
   * Convert a western note name to frequency in Hz.
   *
   * Supported formats:
   * - "C", "D#", "Eb" (no octave, defaults to octave 4)
   * - "C4", "D#3", "A5" (with octave)
   *
   * @param noteName The note name (e.g., "C", "D#", "A4")
   * @return Frequency in Hz
   * @throws IllegalArgumentException if the note name is invalid
   */
  fun noteToFrequency(noteName: String): Float {
    val result = parseNoteName(noteName)
    val midiNote = midiNoteFromNoteAndOctave(result.note, result.octave)
    return frequencyFromMidiNote(midiNote)
  }

  /**
   * Convert a frequency to a western note name.
   *
   * @param frequency Frequency in Hz
   * @return Note name in format "NOTE OCTAVE" (e.g., "A4", "C#3")
   */
  fun frequencyToNote(frequency: Float): String = getWesternNoteName(frequency)

  /**
   * Convert a frequency to MIDI note number.
   *
   * @param frequency Frequency in Hz
   * @return MIDI note number (69 = A4, 0-127 valid range)
   */
  fun frequencyToMidiNote(frequency: Float): Int {
    require(frequency > 0) { "Frequency must be greater than 0, got $frequency" }
    // Formula: n = 12 * log2(f / 440) + 69
    return (12 * log2(frequency.toDouble() / A4_FREQUENCY.toDouble()) + 69).roundToInt()
  }

  /**
   * Convert MIDI note number to frequency.
   *
   * @param midiNote MIDI note number (0-127)
   * @return Frequency in Hz
   */
  fun midiNoteToFrequency(midiNote: Int): Float {
    require(midiNote in 0..127) { "MIDI note must be between 0 and 127, got $midiNote" }
    return frequencyFromMidiPosition(midiNote.toDouble())
  }

  fun midiPositionToFrequency(midiPosition: Double): Float {
    require(midiPosition.isFinite() && midiPosition in 0.0..127.0) { "MIDI position must be between 0 and 127, got $midiPosition" }
    return frequencyFromMidiPosition(midiPosition)
  }

  private fun frequencyFromMidiPosition(midiPosition: Double): Float =
    (A4_FREQUENCY * 2.0.pow((midiPosition - 69.0) / 12.0)).roundToLong().toFloat()

  /**
   * Convert MIDI note number to western note name.
   *
   * @param midiNote MIDI note number (0-127)
   * @return Note name in format "NOTE OCTAVE" (e.g., "A4", "C#3")
   */
  fun midiNoteToNote(midiNote: Int): String {
    require(midiNote in 0..127) { "MIDI note must be between 0 and 127, got $midiNote" }
    val noteName = NOTE_NAMES[midiNote % 12]
    val octave = (midiNote / 12) - 1
    return "$noteName$octave"
  }

  /**
   * Convert western note name to MIDI note number.
   *
   * @param noteName The note name (e.g., "C", "D#", "A4")
   * @return MIDI note number
   */
  fun noteToMidiNote(noteName: String): Int {
    val result = parseNoteName(noteName)
    return midiNoteFromNoteAndOctave(result.note, result.octave)
  }

  /**
   * Get all standard western notes with their frequencies for a given octave.
   */
  fun getNotesInOctave(octave: Int): List<NoteFrequency> =
    NOTE_NAMES.map { note ->
      val midiNote = midiNoteFromNoteAndOctave(note, octave)
      val frequency = midiNoteToFrequency(midiNote)
      NoteFrequency("$note$octave", frequency)
    }

  /**
   * Get all standard western notes with their frequencies across multiple octaves.
   */
  fun getAllNotes(
    minOctave: Int = 0,
    maxOctave: Int = 8,
  ): List<NoteFrequency> {
    val result = mutableListOf<NoteFrequency>()
    for (octave in minOctave..maxOctave) {
      result.addAll(getNotesInOctave(octave))
    }
    return result
  }

  // Private helper functions

  private fun parseNoteName(noteName: String): ParsedNoteName {
    val noteRegex = "^([A-Ga-g][#b]?)(\\d+)?$".toRegex()
    val matchResult =
      noteRegex.matchEntire(noteName)
        ?: throw IllegalArgumentException("Invalid note name: $noteName. Expected format like 'C', 'D#', or 'A4'")

    val notePart = matchResult.groupValues[1].uppercase()
    val octavePart = matchResult.groupValues[2]

    // Validate note - convert flats to sharps for consistency
    val normalizedNote =
      when (notePart) {
        "DB" -> "C#"
        "EB" -> "D#"
        "GB" -> "F#"
        "AB" -> "G#"
        "BB" -> "A#"
        else -> notePart
      }

    val validNotes = setOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
    if (normalizedNote !in validNotes) {
      throw IllegalArgumentException("Invalid note: $notePart. Must be one of: C, C#, D, D#, E, F, F#, G, G#, A, A#, B")
    }

    // Parse octave (default to 4 if not specified)
    val octave =
      if (octavePart.isEmpty()) {
        4
      } else {
        octavePart.toInt()
      }

    return ParsedNoteName(normalizedNote, octave)
  }

  private fun frequencyFromMidiNote(midiNote: Int): Float {
    require(midiNote in 0..127) { "MIDI note must be between 0 and 127, got $midiNote" }
    return (A4_FREQUENCY * 2.0.pow((midiNote - 69).toDouble() / 12.0)).roundToLong().toFloat()
  }

  private fun midiNoteFromNoteAndOctave(
    note: String,
    octave: Int,
  ): Int {
    val noteIndex = NOTE_NAMES.indexOf(note)
    if (noteIndex == -1) {
      throw IllegalArgumentException("Invalid note: $note")
    }
    // MIDI notes: C-1=0, C0=12, C1=24, C2=36, C3=48, C4=60, A4=69
    return noteIndex + (octave + 1) * 12
  }

  /**
   * Convert frequency to western note name (e.g., "A4", "C#3")
   */
  private fun getWesternNoteName(frequency: Float): String {
    // Formula: n = 12 * log2(f / 440) + 69
    val midiNote = frequencyToMidiNote(frequency)

    return getWesternNoteNameFromMidi(midiNote)
  }

  /**
   * Convert midi note to western note name (e.g., "A4", "C#3")
   */
  fun getWesternNoteNameFromMidi(midiNote: Int): String {
    require(midiNote in 0..127) { "MIDI note must be between 0 and 127, got $midiNote" }
    val noteName = NOTE_NAMES[midiNote % 12]
    val octave = (midiNote / 12) - 1

    return "$noteName$octave"
  }
}
