package com.shaku.hero.data

import kotlinx.serialization.Serializable

@Serializable
data class BeginnerLesson(
  val id: String,
  val title: String,
  val objective: String,
  val instructions: String,
  val song: ShakuhachiSong,
  val prerequisiteIds: List<String> = emptyList(),
)

object BeginnerCourse {
  val lessons: List<BeginnerLesson> =
    listOf(
      lesson(
        "notes",
        "Meet the notes",
        "Recognize and sustain the core written notes.",
        "Play each written note slowly and repeat the passage until the changes feel familiar.",
        "guided-long-tones",
      ),
      lesson(
        "transitions",
        "Connect neighboring notes",
        "Move between core notes without breaking the pulse.",
        "Play the ascending and descending scale at a comfortable tempo; repeat the passage as needed.",
        "guided-scale",
        listOf("notes"),
      ),
      lesson(
        "breathing",
        "Phrase and breathe",
        "Use written rests to organize short phrases.",
        "Play each phrase steadily and breathe only in the written rests.",
        "guided-breaths",
        listOf("transitions"),
      ),
      lesson(
        "meri",
        "Explore meri notes",
        "Compare base notes with their written meri variants.",
        "Match each base pitch, then try the altered note and use pitch feedback as a guide, not a technique score.",
        "guided-meri-pitch-finder",
        listOf("transitions"),
      ),
      lesson(
        "dai-meri",
        "Explore dai-meri notes",
        "Compare base notes with their written dai-meri variants.",
        "Repeat each pair at a slow tempo; use the fingering display and pitch feedback as references.",
        "guided-dai-meri-pitch-finder",
        listOf("meri"),
      ),
      lesson(
        "first-melody",
        "Play a first melody",
        "Connect familiar notes in a short musical passage.",
        "Play the passage slowly and repeat it while keeping an even pulse.",
        "guided-first-melody",
        listOf("breathing"),
      ),
    )

  private fun lesson(
    id: String,
    title: String,
    objective: String,
    instructions: String,
    exerciseId: String,
    prerequisites: List<String> = emptyList(),
  ): BeginnerLesson {
    val exercise = GuidedExerciseCatalog.exercises.single { it.id == exerciseId }
    return BeginnerLesson(id, title, objective, instructions, exercise, prerequisites)
  }
}

interface BeginnerCourseProgressStorage {
  fun loadCompletedLessonIds(): Set<String>

  fun saveCompletedLessonIds(ids: Set<String>)
}
