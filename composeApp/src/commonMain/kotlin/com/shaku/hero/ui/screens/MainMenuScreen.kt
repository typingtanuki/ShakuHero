package com.shaku.hero.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shaku.hero.ui.components.ActionCardButton
import org.jetbrains.compose.resources.imageResource
import shaku_hero.composeapp.generated.resources.Res
import shaku_hero.composeapp.generated.resources.logo

/**
 * Main menu screen
 */
@Composable
fun mainMenuScreen(
  onNavigateToPlay: () -> Unit,
  onNavigateToTools: () -> Unit,
  onNavigateToSettings: () -> Unit,
) {
  val actions =
    listOf(
      MainMenuAction(
        "Play",
        Icons.Default.MusicNote,
        onNavigateToPlay,
        MaterialTheme.colors.secondary,
        MaterialTheme.colors.onSecondary,
      ),
      MainMenuAction(
        "Tools",
        Icons.Default.Tune,
        onNavigateToTools,
        MaterialTheme.colors.primary,
        MaterialTheme.colors.onPrimary,
      ),
      MainMenuAction(
        "Settings",
        Icons.Default.Settings,
        onNavigateToSettings,
        MaterialTheme.colors.surface,
        MaterialTheme.colors.onSurface,
      ),
    )
  Column(
    modifier =
      Modifier
        .fillMaxSize()
        .verticalScroll(rememberScrollState())
        .padding(32.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Image(
      bitmap = imageResource(Res.drawable.logo),
      contentDescription = "App Logo",
      modifier = Modifier.size(120.dp),
      colorFilter = ColorFilter.tint(MaterialTheme.colors.onSurface),
      filterQuality = FilterQuality.High,
    )
    Spacer(modifier = Modifier.height(24.dp))
    Text(
      text = "ShakuHero",
      style =
        MaterialTheme.typography.h3.copy(
          fontWeight = FontWeight.Bold,
          fontSize = 36.sp,
          color = MaterialTheme.colors.primary,
        ),
    )
    Spacer(modifier = Modifier.height(16.dp))
    Text(
      text = "Shakuhachi Training App",
      style =
        MaterialTheme.typography.subtitle1.copy(
          fontSize = 18.sp,
          color = MaterialTheme.colors.onSurface.copy(alpha = 0.7f),
        ),
    )
    Spacer(modifier = Modifier.height(32.dp))
    BoxWithConstraints(
      modifier = Modifier.fillMaxWidth(),
      contentAlignment = Alignment.Center,
    ) {
      if (maxWidth < 560.dp) {
        Column(
          modifier = Modifier.fillMaxWidth().widthIn(max = 460.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          actions.forEach { action ->
            ActionCardButton(
              title = action.title,
              icon = action.icon,
              onClick = action.onClick,
              backgroundColor = action.backgroundColor,
              contentColor = action.contentColor,
              modifier = Modifier.fillMaxWidth(),
            )
          }
        }
      } else {
        Row(
          modifier = Modifier.fillMaxWidth().widthIn(max = 460.dp),
          horizontalArrangement = Arrangement.Center,
        ) {
          actions.forEach { action ->
            ActionCardButton(
              title = action.title,
              icon = action.icon,
              onClick = action.onClick,
              backgroundColor = action.backgroundColor,
              contentColor = action.contentColor,
              modifier = Modifier.weight(1f),
            )
          }
        }
      }
    }
  }
}

private data class MainMenuAction(
  val title: String,
  val icon: ImageVector,
  val onClick: () -> Unit,
  val backgroundColor: Color,
  val contentColor: Color,
)
