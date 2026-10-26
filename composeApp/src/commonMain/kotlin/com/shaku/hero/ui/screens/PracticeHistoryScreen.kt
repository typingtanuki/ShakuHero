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
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.material.TopAppBar
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.shaku.hero.data.GoalPeriod
import com.shaku.hero.viewmodel.PracticeHistoryViewModel
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun PracticeHistoryScreen(
  onBack: () -> Unit,
  viewModel: PracticeHistoryViewModel = koinViewModel(),
) {
  val sessions by viewModel.sessions.collectAsState()
  val goal by viewModel.goal.collectAsState()
  val goalProgressMinutes =
    goal?.let { activeGoal ->
      val window = if (activeGoal.period == GoalPeriod.DAILY) 24 * 60 * 60 * 1000L else 7 * 24 * 60 * 60 * 1000L
      sessions.filter { System.currentTimeMillis() - it.completedAtEpochMs in 0..window }.sumOf { it.durationMs } / 60_000
    } ?: 0L
  Column(Modifier.fillMaxSize()) {
    TopAppBar(
      title = { Text("Practice history") },
      navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
    )
    Row(
      Modifier.fillMaxWidth().padding(16.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(goal?.let { "Goal: $goalProgressMinutes/${it.targetMinutes} min ${it.period.name.lowercase()}" } ?: "No practice goal")
      Button(onClick = { viewModel.setGoal(20, GoalPeriod.DAILY) }) { Text("Daily") }
      Button(onClick = { viewModel.setGoal(100, GoalPeriod.WEEKLY) }) { Text("Weekly") }
      Button(onClick = viewModel::dismissGoal) { Text("Dismiss") }
    }
    if (sessions.isEmpty()) {
      Text("No completed practice sessions yet.", Modifier.padding(16.dp), style = MaterialTheme.typography.body1)
    } else {
      LazyColumn {
        items(sessions, key = { it.id }) { session ->
          Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
              Text(session.songTitle, style = MaterialTheme.typography.subtitle1)
              Text(
                "${kotlin.time.Instant.fromEpochMilliseconds(
                  session.completedAtEpochMs,
                )} · ${session.durationMs / 60_000} min · ${session.tempoBpm} BPM",
              )
              Text(if (session.perNoteAccuracy.isEmpty()) "No pitch-match data" else "Pitch-match data available")
            }
            IconButton(onClick = { viewModel.deleteSession(session.id) }) {
              Icon(Icons.Default.Delete, contentDescription = "Delete session")
            }
          }
        }
      }
    }
  }
}
