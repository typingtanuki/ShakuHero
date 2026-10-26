package com.shaku.hero.data

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException

class JvmBeginnerCourseProgressStorage(
  private val file: File = File(System.getProperty("user.home"), ".shaku-hero/beginner-course.json"),
) : BeginnerCourseProgressStorage {
  override fun loadCompletedLessonIds(): Set<String> =
    file.takeIf { it.isFile }?.let { runCatching { Json.decodeFromString<Set<String>>(it.readText()) }.getOrNull() }.orEmpty()

  override fun saveCompletedLessonIds(ids: Set<String>) {
    require(ids.all { id -> BeginnerCourse.lessons.any { it.id == id } })
    if (!file.parentFile.exists() && !file.parentFile.mkdirs()) throw IOException("Could not create course progress storage.")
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
