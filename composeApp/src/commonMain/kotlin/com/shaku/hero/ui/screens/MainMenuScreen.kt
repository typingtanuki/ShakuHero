package com.shaku.hero.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
  onNavigateToTuner: () -> Unit,
  onNavigateToHero: () -> Unit,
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
    // App Logo
    Image(
      bitmap = imageResource(Res.drawable.logo),
      contentDescription = "App Logo",
      modifier = Modifier.size(120.dp),
      colorFilter = ColorFilter.tint(MaterialTheme.colors.onSurface),
      filterQuality = FilterQuality.High,
    )

    Spacer(modifier = Modifier.height(24.dp))

    // App Title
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

    // Subtitle
    Text(
      text = "Shakuhachi Training App",
      style =
        MaterialTheme.typography.subtitle1.copy(
          fontSize = 18.sp,
          color = MaterialTheme.colors.onSurface.copy(alpha = 0.7f),
        ),
    )

    Spacer(modifier = Modifier.height(5.dp))

    // Tuner Button
    Button(
      onClick = onNavigateToTuner,
      modifier =
        Modifier
          .height(64.dp)
          .padding(horizontal = 16.dp),
      colors =
        ButtonDefaults.buttonColors(
          backgroundColor = MaterialTheme.colors.primary,
          contentColor = Color.White,
        ),
    ) {
      Icon(
        imageVector = Icons.Default.Tune,
        contentDescription = "Tuner",
        modifier = Modifier.size(24.dp),
      )
      Spacer(modifier = Modifier.size(8.dp))
      Text("Tuner Mode", fontSize = 18.sp)
    }

    Spacer(modifier = Modifier.height(5.dp))

    // Hero Button
    Button(
      onClick = onNavigateToHero,
      modifier =
        Modifier
          .height(64.dp)
          .padding(horizontal = 16.dp),
      colors =
        ButtonDefaults.buttonColors(
          backgroundColor = MaterialTheme.colors.secondary,
          contentColor = Color.White,
        ),
    ) {
      Icon(
        imageVector = Icons.Default.MusicNote,
        contentDescription = "Hero",
        modifier = Modifier.size(24.dp),
      )
      Spacer(modifier = Modifier.size(8.dp))
      Text("Hero Mode", fontSize = 18.sp)
    }

    Spacer(modifier = Modifier.height(5.dp))

    // Settings Button
    Button(
      onClick = onNavigateToSettings,
      modifier =
        Modifier
          .height(64.dp)
          .padding(horizontal = 16.dp),
      colors =
        ButtonDefaults.buttonColors(
          backgroundColor = MaterialTheme.colors.surface,
          contentColor = MaterialTheme.colors.onSurface,
        ),
    ) {
      Icon(
        imageVector = Icons.Default.Settings,
        contentDescription = "Settings",
        modifier = Modifier.size(24.dp),
      )
      Spacer(modifier = Modifier.size(8.dp))
      Text("Settings", fontSize = 18.sp)
    }
  }
}
