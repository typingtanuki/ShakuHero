package com.shaku.hero.viewmodel

import com.shaku.hero.data.BeginnerCourse
import com.shaku.hero.data.BeginnerCourseProgressStorage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private class InMemoryCourseProgressStorage : BeginnerCourseProgressStorage {
  private var ids = emptySet<String>()

  override fun loadCompletedLessonIds(): Set<String> = ids

  override fun saveCompletedLessonIds(ids: Set<String>) {
    this.ids = ids
  }
}

class BeginnerCourseViewModelTest {
  @Test
  fun lessonsAreOrderedByPrerequisiteAndCompletionPersists() {
    assertEquals(
      listOf("notes", "transitions", "breathing", "meri", "dai-meri", "first-melody"),
      BeginnerCourse.lessons.map { it.id },
    )
    val storage = InMemoryCourseProgressStorage()
    val viewModel = BeginnerCourseViewModel(storage)
    val notes = BeginnerCourse.lessons[0]
    val transitions = BeginnerCourse.lessons[1]
    val breathing = BeginnerCourse.lessons[2]

    assertTrue(viewModel.canComplete(notes))
    assertFalse(viewModel.canComplete(transitions))
    viewModel.toggleCompletion(transitions.id)
    assertTrue(viewModel.completedLessonIds.value.isEmpty())
    viewModel.toggleCompletion(notes.id)
    viewModel.toggleCompletion(transitions.id)
    viewModel.toggleCompletion(breathing.id)
    assertEquals(setOf(notes.id, transitions.id, breathing.id), storage.loadCompletedLessonIds())

    viewModel.toggleCompletion(notes.id)
    assertTrue(viewModel.completedLessonIds.value.isEmpty())
  }
}
