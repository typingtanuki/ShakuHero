package com.shaku.hero.data

import kotlinx.serialization.Serializable

@Serializable
data class SongTempoChange(
  val positionInSixteenths: Double,
  val beatsPerMinute: Float,
)

@Serializable
data class SongTimeSignatureChange(
  val positionInSixteenths: Double,
  val timeSignature: TimeSignature,
)

@Serializable
data class NoteExpressionPoint(
  val positionInSixteenths: Double,
  val pitchBend: Float? = null,
  val vibrato: Float? = null,
  val tremoloAmplitude: Float? = null,
  val decay: Float? = null,
  val expression: Float? = null,
  val brightness: Float? = null,
  val aftertouch: Float? = null,
  val portamento: Boolean? = null,
)
