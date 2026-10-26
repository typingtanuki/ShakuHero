package com.shaku.hero.data

import kotlinx.serialization.Serializable

@Serializable
data class PracticeSession(
  val id: String,
  val songTitle: String,
  val completedAtEpochMs: Long,
  val durationMs: Long,
  val tempoBpm: Int,
  val perNoteAccuracy: Map<Int, Float> = emptyMap(),
)

@Serializable
data class PracticeGoal(
  val targetMinutes: Int,
  val period: GoalPeriod,
) {
  init {
    require(targetMinutes in 1..1440)
  }
}

@Serializable
enum class GoalPeriod {
  DAILY,
  WEEKLY,
}

interface PracticeHistoryStorage {
  fun loadSessions(): List<PracticeSession>

  fun saveSession(session: PracticeSession)

  fun deleteSession(sessionId: String)

  fun loadGoal(): PracticeGoal?

  fun saveGoal(goal: PracticeGoal?)
}
