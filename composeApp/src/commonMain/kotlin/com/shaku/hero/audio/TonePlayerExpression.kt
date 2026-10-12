package com.shaku.hero.audio

import com.shaku.hero.data.ShakuhachiSong
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlinx.coroutines.delay

suspend fun TonePlayer.playNoteWithExpressionCurve(
  frequency: Float,
  atariFrequency: Float?,
  note: ShakuhachiNoteWithRegister,
  song: ShakuhachiSong,
  noteStartInSixteenths: Double,
  bpm: Int,
  durationMs: Long,
  startProgress: Float,
  waitScale: Float = 1f,
) {
  var expression = note.expression
  var pitchBend = note.pitchBend
  var vibrato = note.vibrato
  var tremoloAmplitude = note.tremoloAmplitude
  var decay = note.decay
  var brightness = note.brightness
  var aftertouch = note.aftertouch
  var portamento = note.portamento
  var elapsedMs = (durationMs * startProgress).toLong()

  fun playSegment(segmentDurationMs: Long) {
    if (segmentDurationMs <= 0L) return
    playTone(
      frequency = frequency,
      durationMs = segmentDurationMs,
      volume = 1.0f,
      atariFrequency = atariFrequency,
      attackStrength = note.attackStrength,
      releaseStrength = note.releaseStrength,
      vibrato = vibrato,
      tremoloAmplitude = tremoloAmplitude,
      pitchBend = pitchBend,
      decay = decay,
      expression = expression,
      brightness = brightness,
      aftertouch = aftertouch,
      portamento = portamento,
    )
  }

  for (point in note.expressionCurve.drop(1)) {
    val eventTimeMs =
      song.durationMsAt(noteStartInSixteenths, point.positionInSixteenths, bpm.toFloat())
    if (eventTimeMs <= elapsedMs) continue
    val segmentDuration = (eventTimeMs - elapsedMs).coerceAtMost(durationMs - elapsedMs)
    playSegment(segmentDuration)
    delay((segmentDuration * waitScale).toLong())
    elapsedMs += segmentDuration
    point.pitchBend?.let { pitchBend = it }
    point.vibrato?.let { vibrato = it }
    point.tremoloAmplitude?.let { tremoloAmplitude = it }
    point.decay?.let { decay = it }
    point.expression?.let { expression = it }
    point.brightness?.let { brightness = it }
    point.aftertouch?.let { aftertouch = it }
    point.portamento?.let { portamento = it }
  }
  playSegment(durationMs - elapsedMs)
}
