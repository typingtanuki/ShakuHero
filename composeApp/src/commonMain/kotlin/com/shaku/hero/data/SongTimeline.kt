package com.shaku.hero.data

import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister

/**
 * Represents a timeline of notes with their scheduled playback times.
 * This allows for generating the entire song sequence upfront and playing it back
 * without blocking delays in the main coroutine.
 */
data class SongTimeline(
  val notes: List<ShakuhachiNoteWithRegister>,
  val events: List<TimelineEvent>,
) {
  /**
   * Total duration of the song in milliseconds
   */
  val totalDuration: Long
    get() = events.maxOfOrNull { it.time + it.duration } ?: 0L
}

/**
 * A single event in the timeline (either a note playback or a pause)
 */
data class TimelineEvent(
  val time: Long,
  val duration: Long,
  val noteIndex: Int?,
  val frequency: Float?,
)

/**
 * Utility function to create a timeline from a list of notes
 */
fun createSongTimeline(notes: List<ShakuhachiNoteWithRegister>): SongTimeline = createSongTimeline(notes, null)

fun createSongTimeline(song: ShakuhachiSong): SongTimeline = createSongTimeline(song.notes, song.kinkoScoreTiming)

private fun createSongTimeline(
  notes: List<ShakuhachiNoteWithRegister>,
  kinkoScoreTiming: KinkoScoreTiming?,
): SongTimeline {
  val events = mutableListOf<TimelineEvent>()
  var currentTime = 0L

  notes.forEachIndexed { index, note ->
    val noteTiming = kinkoScoreTiming?.noteTimings?.get(index)
    val eventTime = noteTiming?.onsetInSixteenths?.toLong() ?: currentTime
    val eventDuration = noteTiming?.durationInSixteenths?.toLong() ?: note.noteDuration.toLong()
    if (note.note == ShakuhachiNote.PHRASE_END && eventDuration == 0L) return@forEachIndexed

    val isRest = note.note == ShakuhachiNote.REST || note.note == ShakuhachiNote.PHRASE_END

    events.add(
      TimelineEvent(
        time = eventTime,
        duration = eventDuration,
        noteIndex = if (isRest) null else index,
        frequency = null,
      ),
    )

    // Update current time to end of this note/rest
    currentTime = maxOf(currentTime, eventTime + eventDuration)
  }

  return SongTimeline(notes = notes, events = events)
}
