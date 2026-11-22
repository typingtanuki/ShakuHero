package com.shaku.hero.ui.screens

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput

internal val LocalAnnotationTrialTouch = staticCompositionLocalOf<(() -> Unit)?> { null }

@Composable
internal fun Modifier.reviewTrialTouches(): Modifier {
  val callback = LocalAnnotationTrialTouch.current ?: return this
  val currentCallback by rememberUpdatedState(callback)
  return pointerInput(Unit) {
    awaitEachGesture {
      awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
      currentCallback()
    }
  }
}
