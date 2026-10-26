package com.shaku.hero.data

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

class JvmBeginnerCourseProgressStorageTest {
  @Test
  fun completionIsKeptAcrossStorageInstances() {
    val directory = Files.createTempDirectory("beginner-course-test").toFile()
    try {
      val file = directory.resolve("progress.json")
      val ids =
        BeginnerCourse.lessons
          .take(2)
          .map { it.id }
          .toSet()
      JvmBeginnerCourseProgressStorage(file).saveCompletedLessonIds(ids)
      assertEquals(ids, JvmBeginnerCourseProgressStorage(file).loadCompletedLessonIds())
    } finally {
      directory.deleteRecursively()
    }
  }
}
