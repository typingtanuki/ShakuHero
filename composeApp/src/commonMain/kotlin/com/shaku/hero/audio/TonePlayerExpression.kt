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
      !note.hasVolumeRamp() &&
      style == SongToneStyle.INTERPRETIVE &&
      note.noteDuration > 16
    ) {
      ((note.noteDuration - 16) / 48f).coerceAtMost(1f) / 3f
    } else {
      0f
    }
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
  val sampleClockPlayer = (this as? SampleClockTonePlayer)?.takeIf { player -> player.sampleRateHz > 0 }
  val scheduleGeneration = sampleClockPlayer?.beginScheduledPlayback()
  var scheduledSamplePosition = sampleClockPlayer?.currentSamplePosition() ?: 0L
  val scheduleStartSample = scheduledSamplePosition
  val scheduleStartElapsedMs = elapsedMs
  var scheduledEndSample = scheduledSamplePosition

  fun eventTimeMs(point: NoteExpressionPoint): Long =
    if (point in generatedExpression && note.measuredDurationMs != null && note.noteDuration > 0) {
      (durationMs * point.positionInSixteenths / note.noteDuration).toLong()
    } else {
      song.durationMsAt(noteStartInSixteenths, point.positionInSixteenths, bpm.toFloat())
    }

  fun playSegment(segmentDurationMs: Long) {
    if (segmentDurationMs <= 0L) return

    fun volumeAt(elapsed: Long): Float {
      val progress = (elapsed.toFloat() / durationMs).coerceIn(0f, 1f)
      return (note.volumeAtProgress(progress.toDouble()) * (1f - volumeDrop * progress)).coerceIn(0f, 1f)
    }
    val startVolume = volumeAt(elapsedMs)
    val finishVolume = volumeAt(elapsedMs + segmentDurationMs)
    val player = sampleClockPlayer
    val generation = scheduleGeneration
    if (player != null && generation != null) {
      val targetSamplePosition =
        scheduleStartSample +
          player.samplesForDurationMs((elapsedMs + segmentDurationMs - scheduleStartElapsedMs) * waitScale.toDouble())
      val durationSamples = (targetSamplePosition - scheduledSamplePosition).coerceAtLeast(0L)
      check(
        player.scheduleToneSamples(
          generation = generation,
          samplePosition = scheduledSamplePosition,
          durationSamples = durationSamples,
          frequency = frequency,
          volume = startVolume,
          endVolume = finishVolume,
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
          retrigger = firstSegment,
        ),
      ) { "Tone playback event queue is full." }
      scheduledSamplePosition += durationSamples
      scheduledEndSample = scheduledSamplePosition
    } else {
      playTone(
        frequency = frequency,
        durationMs = segmentDurationMs,
        volume = startVolume,
        endVolume = finishVolume,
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
    }
    firstSegment = false
  }

  var pointIndex = 0
  while (pointIndex < expressionCurve.size) {
    val pointTimeMs = eventTimeMs(expressionCurve[pointIndex])
    if (pointTimeMs > elapsedMs) {
      val segmentDurationMs =
        (pointTimeMs - elapsedMs).coerceAtMost(
          (durationMs - elapsedMs).coerceAtLeast(0L),
        )
      playSegment(segmentDurationMs)
      if (sampleClockPlayer == null) delay((segmentDurationMs * waitScale).toLong())
      elapsedMs += segmentDurationMs
    }
    var groupEnd = pointIndex + 1
    while (
      groupEnd < expressionCurve.size &&
      eventTimeMs(expressionCurve[groupEnd]) == pointTimeMs
    ) {
      groupEnd++
    }
    while (pointIndex < groupEnd) {
      val point = expressionCurve[pointIndex]
      point.pitchBend?.let { pitchBend = it }
      point.vibrato?.let { vibrato = it }
      point.tremoloAmplitude?.let { tremoloAmplitude = it }
      point.decay?.let { decay = it }
      point.expression?.let { expression = it }
      point.brightness?.let { brightness = it }
      point.aftertouch?.let { aftertouch = it }
      point.portamento?.let { portamento = it }
      pointIndex++
    }
  }
  val finalSegmentDurationMs = (durationMs - elapsedMs).coerceAtLeast(0L)
  playSegment(finalSegmentDurationMs)
  if (sampleClockPlayer == null) {
    delay((finalSegmentDurationMs * waitScale).toLong())
  } else {
    while (sampleClockPlayer.currentSamplePosition() < scheduledEndSample) delay(1L)
  }
}
