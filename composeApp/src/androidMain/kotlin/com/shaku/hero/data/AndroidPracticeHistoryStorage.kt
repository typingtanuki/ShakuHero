package com.shaku.hero.data

import android.content.Context
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException

class AndroidPracticeHistoryStorage(
  context: Context,
) : PracticeHistoryStorage {
  private val directory = File(context.filesDir, "practice-history")

  override fun loadSessions(): List<PracticeSession> =
    directory
      .listFiles { file -> file.isFile && file.extension == "json" }
      .orEmpty()
      .mapNotNull { file ->
        runCatching { Json.decodeFromString<PracticeSession>(file.readText()) }.getOrNull()
      }.sortedByDescending { it.completedAtEpochMs }

  override fun saveSession(session: PracticeSession) {
    require(session.id.isSafePracticeId())
    require(session.durationMs >= 0 && session.tempoBpm > 0)
    write("${session.id}.json", Json.encodeToString(session))
  }

  override fun deleteSession(sessionId: String) {
    require(sessionId.isSafePracticeId())
    File(directory, "$sessionId.json").let { if (it.exists() && !it.delete()) throw IOException("Could not delete practice session.") }
  }

  override fun loadGoal(): PracticeGoal? =
    File(
      directory,
      "goal.json",
    ).takeIf { it.isFile }?.let { runCatching { Json.decodeFromString<PracticeGoal>(it.readText()) }.getOrNull() }

  override fun saveGoal(goal: PracticeGoal?) {
    val file = File(directory, "goal.json")
    if (goal == null) {
      if (file.exists() && !file.delete()) throw IOException("Could not delete practice goal.")
    } else {
      write("goal.json", Json.encodeToString(goal))
    }
  }

  private fun write(
    name: String,
    content: String,
  ) {
    if (!directory.exists() && !directory.mkdirs()) throw IOException("Could not create practice history storage.")
    val destination = File(directory, name)
    val temporary = File(directory, "$name.tmp")
    try {
      temporary.writeText(content)
      if (!temporary.renameTo(destination)) throw IOException("Could not finish saving practice history.")
    } catch (error: Exception) {
      temporary.delete()
      throw error
    }
  }
}

private fun String.isSafePracticeId(): Boolean = isNotBlank() && all { it.isLetterOrDigit() || it == '_' || it == '-' }
