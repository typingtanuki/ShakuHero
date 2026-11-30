package com.shaku.hero.cli

import com.shaku.hero.audio.SongToneStyle
import com.shaku.hero.audio.TonePlayer
import com.shaku.hero.audio.playNoteWithExpressionCurve
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiPitchDatabase
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.ShakuhachiSong
import kotlinx.coroutines.delay

internal object NotationSongPlayer {
  private const val DEFAULT_BPM = 80f

  suspend fun play(
    song: ShakuhachiSong,
    length: ShakuhachiLength,
    tonePlayer: TonePlayer,
  ) {
    val pitchesByRegister =
      ShakuhachiRegister.allRegisters.associateWith { register ->
        ShakuhachiPitchDatabase
          .getPitches(length, register, includeKskSpecificNotes = true)
          .associateBy { pitch -> pitch.note }
      }
    val bpm = song.initialTempoBpm ?: DEFAULT_BPM
    require(bpm > 0f) { "Song tempo must be greater than zero." }
    val leadingSilenceMs = song.transcriptionDiagnostics?.leadingSilenceMs ?: 0L
    try {
      tonePlayer.prepare().getOrThrow()
      if (leadingSilenceMs > 0L) delay(leadingSilenceMs)
      song.notes.forEachIndexed { index, note ->
        val noteStart = song.noteStartInSixteenths(index)
        val noteDuration = song.audibleNoteDurationInSixteenths(index)
        val durationMs = song.durationMsAt(noteStart, noteDuration, bpm, note.measuredDurationMs)
        when (note.note) {
          ShakuhachiNote.REST -> {
            tonePlayer.stopTone()
            if (durationMs > 0) delay(durationMs)
          }

          ShakuhachiNote.PHRASE_END -> tonePlayer.stopTone()
          else -> {
            val pitch =
              pitchesByRegister[note.register]?.get(note.note)
                ?: throw IllegalArgumentException(
                  "No pitch for ${note.note} in ${note.register} on a ${length.value} shakuhachi.",
                )
            tonePlayer.playNoteWithExpressionCurve(
              frequency = pitch.frequency,
              note = note,
              song = song,
              noteStartInSixteenths = noteStart,
              bpm = bpm.toInt().coerceAtLeast(1),
              durationMs = durationMs,
              startProgress = 0f,
              style = SongToneStyle.NEUTRAL,
            )
          }
        }
      }
    } finally {
      tonePlayer.stopTone()
    }
  }
}
