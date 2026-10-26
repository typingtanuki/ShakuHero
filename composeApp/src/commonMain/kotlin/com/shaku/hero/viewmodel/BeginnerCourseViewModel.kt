package com.shaku.hero.viewmodel

import androidx.lifecycle.ViewModel
import com.shaku.hero.data.BeginnerCourse
import com.shaku.hero.data.BeginnerCourseProgressStorage
import com.shaku.hero.data.BeginnerLesson
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class BeginnerCourseViewModel(
  private val storage: BeginnerCourseProgressStorage,
) : ViewModel() {
  private val _completedLessonIds = MutableStateFlow(storage.loadCompletedLessonIds())
  val completedLessonIds: StateFlow<Set<String>> = _completedLessonIds.asStateFlow()

  fun canComplete(lesson: BeginnerLesson): Boolean = _completedLessonIds.value.containsAll(lesson.prerequisiteIds)

  fun toggleCompletion(lessonId: String) {
    val lesson = BeginnerCourse.lessons.firstOrNull { it.id == lessonId } ?: return
    if (!canComplete(lesson)) return
    val completed = _completedLessonIds.value.toMutableSet()
    if (!completed.add(lessonId)) {
      completed.remove(lessonId)
      var removedLessons: Boolean
      do {
        val invalidLessons = BeginnerCourse.lessons.filter { it.id in completed && !completed.containsAll(it.prerequisiteIds) }
        removedLessons = completed.removeAll(invalidLessons.map { it.id }.toSet())
      } while (removedLessons)
    }
    storage.saveCompletedLessonIds(completed)
    _completedLessonIds.value = completed
  }
}
