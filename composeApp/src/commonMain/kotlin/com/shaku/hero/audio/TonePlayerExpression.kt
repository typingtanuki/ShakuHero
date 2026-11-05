package com.shaku.hero.audio

import com.shaku.hero.data.NoteExpressionPoint
import com.shaku.hero.data.ShakuhachiSong
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlinx.coroutines.delay

suspend fun TonePlayer.playNoteWithExpressionCurve(
  frequency: Float,
  note: ShakuhachiNoteWithRegister,
  song: ShakuhachiSong,
  noteStartInSixteenths: Double,
  bpm: Int,
  durationMs: Long,
  startProgress: Float,
  waitScale: Float = 1f,
  style: SongToneStyle = SongToneStyle.NEUTRAL,
  repeatArticulation: Boolean = note.repeatArticulation,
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
  var firstSegment = true
  val volumeDrop =
    if (
      note.volumeFadeCount == 0 &&
      note.volumeCrescendoCount == 0 &&
      style == SongToneStyle.INTERPRETIVE &&
      note.noteDuration > 16
    ) {
      ((note.noteDuration - 16) / 48f).coerceAtMost(1f) / 3f
    } else {
      0f
    }
  val fadeMultiplier = 1f - note.volumeFadeCount * 0.25f
  val crescendoChange = note.volumeCrescendoCount * 0.25f
  val generatedExpression =
    if (style == SongToneStyle.INTERPRETIVE && note.noteDuration >= 8) {
      buildList {
        if (note.vibrato == 0f && note.expressionCurve.none { it.vibrato != null }) {
          add(NoteExpressionPoint(note.noteDuration * 0.55, vibrato = 0.14f))
        }
        if (note.pitchBend == 0f && note.expressionCurve.none { it.pitchBend != null }) {
          add(NoteExpressionPoint(note.noteDuration * 0.68, pitchBend = 0.08f))
          add(NoteExpressionPoint(note.noteDuration * 0.8, pitchBend = -0.05f))
          add(NoteExpressionPoint(note.noteDuration * 0.94, pitchBend = 0f))
        }
      }
    } else {
      emptyList()
    }
  val expressionCurve = (note.expressionCurve.drop(1) + generatedExpression).sortedBy { it.positionInSixteenths }

  fun playSegment(segmentDurationMs: Long) {
    if (segmentDurationMs <= 0L) return

    fun volumeAt(elapsed: Long): Float {
      val progress = (elapsed.toFloat() / durationMs).coerceIn(0f, 1f)
      val noteVolume =
        if (note.volumeFadeCount > 0) {
          note.volume * (1f - (1f - fadeMultiplier) * progress)
        } else {
          note.volume + crescendoChange * progress
        }
      return (noteVolume * (1f - volumeDrop * progress)).coerceIn(0f, 1f)
    }
    playTone(
      frequency = frequency,
      durationMs = segmentDurationMs,
      volume = volumeAt(elapsedMs),
      endVolume = volumeAt(elapsedMs + segmentDurationMs),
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
      repeatArticulation = firstSegment && elapsedMs == 0L && repeatArticulation,
    )
    firstSegment = false
  }

  for (point in expressionCurve) {
    val eventTimeMs =
      if (point in generatedExpression && note.measuredDurationMs != null && note.noteDuration > 0) {
        (durationMs * point.positionInSixteenths / note.noteDuration).toLong()
      } else {
        song.durationMsAt(noteStartInSixteenths, point.positionInSixteenths, bpm.toFloat())
      }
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
  val finalSegmentDurationMs = (durationMs - elapsedMs).coerceAtLeast(0L)
  playSegment(finalSegmentDurationMs)
  delay((finalSegmentDurationMs * waitScale).toLong())
}
