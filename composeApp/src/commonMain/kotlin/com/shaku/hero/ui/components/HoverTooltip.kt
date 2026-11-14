package com.shaku.hero.ui.components

import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Surface
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup

@Composable
fun HoverTooltip(
  text: String,
  modifier: Modifier = Modifier,
  content: @Composable () -> Unit,
) {
  val interactionSource = remember { MutableInteractionSource() }
  val isHovered by interactionSource.collectIsHoveredAsState()

  Box(modifier = modifier.hoverable(interactionSource)) {
    content()
    if (isHovered) {
      Popup(
        alignment = Alignment.BottomCenter,
        offset = IntOffset(0, 8),
      ) {
        Surface(
          elevation = 4.dp,
          shape = MaterialTheme.shapes.small,
          color = MaterialTheme.colors.surface,
        ) {
          Text(
            text = text,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            style = MaterialTheme.typography.caption,
            color = MaterialTheme.colors.onSurface,
          )
        }
      }
    }
  }
}
