package com.shaku.hero.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.Button
import androidx.compose.material.ButtonDefaults
import androidx.compose.material.Icon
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
  Column(
    modifier =
      Modifier
        .fillMaxSize()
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

    val buttonModifier =
      Modifier
        .height(80.dp)
        .padding(4.dp)
    Row(
      modifier = Modifier.fillMaxWidth().width(460.dp),
      horizontalArrangement = Arrangement.Center,
    ) {
      Button(
        onClick = onNavigateToPlay,
        modifier = buttonModifier.weight(1f),
        colors =
          ButtonDefaults.buttonColors(
            backgroundColor = MaterialTheme.colors.secondary,
            contentColor = Color.White,
          ),
      ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Icon(Icons.Default.MusicNote, contentDescription = "Play", modifier = Modifier.size(24.dp))
          Spacer(modifier = Modifier.size(4.dp))
          Text("Play", fontSize = 16.sp)
        }
      }
      Button(
        onClick = onNavigateToTools,
        modifier = buttonModifier.weight(1f),
        colors =
          ButtonDefaults.buttonColors(
            backgroundColor = MaterialTheme.colors.primary,
            contentColor = Color.White,
          ),
      ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Icon(Icons.Default.Tune, contentDescription = "Tools", modifier = Modifier.size(24.dp))
          Spacer(modifier = Modifier.size(4.dp))
          Text("Tools", fontSize = 16.sp)
        }
      }
      Button(
        onClick = onNavigateToSettings,
        modifier = buttonModifier.weight(1f),
        colors =
          ButtonDefaults.buttonColors(
            backgroundColor = MaterialTheme.colors.surface,
            contentColor = MaterialTheme.colors.onSurface,
          ),
      ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Icon(Icons.Default.Settings, contentDescription = "Settings", modifier = Modifier.size(24.dp))
          Spacer(modifier = Modifier.size(4.dp))
          Text("Settings", fontSize = 16.sp)
        }
      }
    }
  }
}
