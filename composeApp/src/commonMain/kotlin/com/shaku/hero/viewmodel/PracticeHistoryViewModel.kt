package com.shaku.hero.viewmodel

import androidx.lifecycle.ViewModel
import com.shaku.hero.data.GoalPeriod
import com.shaku.hero.data.PracticeGoal
import com.shaku.hero.data.PracticeHistoryStorage
import com.shaku.hero.data.PracticeSession
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class PracticeHistoryViewModel(
  private val storage: PracticeHistoryStorage,
) : ViewModel() {
  private val _sessions = MutableStateFlow(storage.loadSessions())
  val sessions: StateFlow<List<PracticeSession>> = _sessions.asStateFlow()
  private val _goal = MutableStateFlow(storage.loadGoal())
  val goal: StateFlow<PracticeGoal?> = _goal.asStateFlow()

  fun setGoal(
    minutes: Int,
    period: GoalPeriod,
  ) {
    val next = PracticeGoal(minutes, period)
    storage.saveGoal(next)
    _goal.value = next
  }

  fun dismissGoal() {
    storage.saveGoal(null)
    _goal.value = null
  }

  fun deleteSession(id: String) {
    storage.deleteSession(id)
    _sessions.value = storage.loadSessions()
  }
}
