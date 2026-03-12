package com.shaku.hero.data

/**
 * Key for identifying an active MIDI note by channel and note number
 */
data class MidiNoteKey(
  val channel: Int,
  val noteNumber: Int,
)
