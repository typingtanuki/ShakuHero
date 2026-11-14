package com.shaku.hero.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.Button
import androidx.compose.material.Checkbox
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.material.TopAppBar
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.shaku.hero.data.BeginnerCourse
import com.shaku.hero.data.BeginnerLesson
import com.shaku.hero.ui.components.HoverTooltip
import com.shaku.hero.viewmodel.BeginnerCourseViewModel
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun BeginnerCourseScreen(
  onBack: () -> Unit,
  onPracticeLesson: (BeginnerLesson) -> Unit,
  viewModel: BeginnerCourseViewModel = koinViewModel(),
) {
  val completed by viewModel.completedLessonIds.collectAsState()
  Column(Modifier.fillMaxSize()) {
    TopAppBar(
      title = { Text("Beginner course") },
      navigationIcon = {
        HoverTooltip("Back to main menu") {
          IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
          }
        }
      },
    )
    Text(
      "Work through lessons in order. Pitch feedback is a practice aid and does not certify playing technique.",
      Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
      style = MaterialTheme.typography.body2,
    )
    LazyColumn {
      items(BeginnerCourse.lessons, key = { it.id }) { lesson ->
        val available = completed.containsAll(lesson.prerequisiteIds)
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(lesson.title, style = MaterialTheme.typography.h6)
          Text("Objective: ${lesson.objective}")
          Text(lesson.instructions)
          Row(verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = { onPracticeLesson(lesson) }, enabled = available) { Text("Practice passage") }
            Checkbox(
              checked = lesson.id in completed,
              onCheckedChange = { viewModel.toggleCompletion(lesson.id) },
              enabled = available,
            )
            Text("Completed")
          }
          if (!available) Text("Complete the prerequisite lesson first.", color = MaterialTheme.colors.onSurface.copy(alpha = 0.6f))
        }
      }
    }
  }
}
