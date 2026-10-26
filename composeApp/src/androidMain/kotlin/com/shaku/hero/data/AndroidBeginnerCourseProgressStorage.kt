package com.shaku.hero.data

import android.content.Context
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException

class AndroidBeginnerCourseProgressStorage(
  context: Context,
) : BeginnerCourseProgressStorage {
  private val file = File(context.filesDir, "beginner-course.json")

  override fun loadCompletedLessonIds(): Set<String> =
    file.takeIf { it.isFile }?.let { runCatching { Json.decodeFromString<Set<String>>(it.readText()) }.getOrNull() }.orEmpty()

  override fun saveCompletedLessonIds(ids: Set<String>) {
    require(ids.all { id -> BeginnerCourse.lessons.any { it.id == id } })
    val temporary = File(file.parentFile, "${file.name}.tmp")
    try {
      temporary.writeText(Json.encodeToString(ids))
      if (!temporary.renameTo(file)) throw IOException("Could not finish saving course progress.")
    } catch (error: Exception) {
      temporary.delete()
      throw error
    }
  }
}
