package com.shaku.hero.data

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class JvmPracticeHistoryStorageTest {
  @Test
  fun persistsSessionsGoalsAndDeletionAcrossInstances() {
    val directory = Files.createTempDirectory("practice-history-test").toFile()
    try {
      val storage = JvmPracticeHistoryStorage(directory)
      val session = PracticeSession("session_1", "Song", 1234L, 60_000L, 80, mapOf(0 to 0.9f))
      storage.saveSession(session)
      storage.saveGoal(PracticeGoal(20, GoalPeriod.DAILY))

      val reloaded = JvmPracticeHistoryStorage(directory)
      assertEquals(listOf(session), reloaded.loadSessions())
      assertEquals(PracticeGoal(20, GoalPeriod.DAILY), reloaded.loadGoal())
      reloaded.deleteSession(session.id)
      reloaded.saveGoal(null)
      assertEquals(emptyList(), reloaded.loadSessions())
      assertNull(reloaded.loadGoal())
    } finally {
      directory.deleteRecursively()
    }
  }

  @Test
  fun emptyHistoryIsEmpty() {
    val directory = Files.createTempDirectory("practice-history-empty").toFile()
    try {
      assertEquals(emptyList(), JvmPracticeHistoryStorage(directory).loadSessions())
    } finally {
      directory.deleteRecursively()
    }
  }
}
