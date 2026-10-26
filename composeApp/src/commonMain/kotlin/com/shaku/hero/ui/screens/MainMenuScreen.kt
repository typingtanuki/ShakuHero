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
import androidx.compose.material.icons.filled.Star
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
  onNavigateToChallenge: () -> Unit,
  // onNavigateToTranscription: () -> Unit, // Removed - transcription integrated into import
  onNavigateToSettings: () -> Unit,
  onNavigateToPracticeHistory: () -> Unit,
  onNavigateToBeginnerCourse: () -> Unit,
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

    Spacer(modifier = Modifier.height(32.dp))

    val buttonModifier =
      Modifier
        .height(80.dp)
        .padding(4.dp)

    // Row 1: Play Along and Challenge
    Row(
      modifier = Modifier.fillMaxWidth().width(460.dp),
      horizontalArrangement = Arrangement.Center,
    ) {
      // Play Along (Hero) Button
      Button(
        onClick = onNavigateToHero,
        modifier = buttonModifier.weight(1f),
        colors =
          ButtonDefaults.buttonColors(
            backgroundColor = MaterialTheme.colors.secondary,
            contentColor = Color.White,
          ),
      ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Icon(
            imageVector = Icons.Default.MusicNote,
            contentDescription = "Play Along",
            modifier = Modifier.size(24.dp),
          )
          Spacer(modifier = Modifier.size(4.dp))
          Text("Play Along", fontSize = 16.sp)
        }
      }

      // Challenge Button
      Button(
        onClick = onNavigateToChallenge,
        modifier = buttonModifier.weight(1f),
        colors =
          ButtonDefaults.buttonColors(
            backgroundColor = Color(0xFFE91E63), // Pinkish color for challenge
            contentColor = Color.White,
          ),
      ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Icon(
            imageVector = Icons.Default.Star,
            contentDescription = "Challenge",
            modifier = Modifier.size(24.dp),
          )
          Spacer(modifier = Modifier.size(4.dp))
          Text("Challenge", fontSize = 16.sp)
        }
      }
    }

    Spacer(modifier = Modifier.height(8.dp))

    // Row 2: Transcription
    Row(
      modifier = Modifier.fillMaxWidth().width(460.dp),
      horizontalArrangement = Arrangement.Center,
    ) {
      // Transcription button removed - functionality integrated into import
      // Button(
      //   onClick = onNavigateToTranscription,
      //   modifier = buttonModifier.weight(1f),
      //   colors =
      //     ButtonDefaults.buttonColors(
      //       backgroundColor = Color(0xFF3F51B5),
      //       contentColor = Color.White,
      //     ),
      // ) {
      //   Column(horizontalAlignment = Alignment.CenterHorizontally) {
      //     Icon(
      //       imageVector = Icons.Default.Mic,
      //       contentDescription = "Transcribe",
      //       modifier = Modifier.size(24.dp),
      //     )
      //     Spacer(modifier = Modifier.size(4.dp))
      //     Text("Transcribe Recording", fontSize = 16.sp)
      //   }
      // }
    }

    Spacer(modifier = Modifier.height(8.dp))

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Button(onClick = onNavigateToPracticeHistory, modifier = Modifier.padding(4.dp)) {
        Text("Practice history")
      }
      Button(onClick = onNavigateToBeginnerCourse, modifier = Modifier.padding(4.dp)) {
        Text("Beginner course")
      }
    }

    // Row 3: Tuner and Settings
    Row(
      modifier = Modifier.fillMaxWidth().width(460.dp),
      horizontalArrangement = Arrangement.Center,
    ) {
      // Tuner Button
      Button(
        onClick = onNavigateToTuner,
        modifier = buttonModifier.weight(1f),
        colors =
          ButtonDefaults.buttonColors(
            backgroundColor = MaterialTheme.colors.primary,
            contentColor = Color.White,
          ),
      ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Icon(
            imageVector = Icons.Default.Tune,
            contentDescription = "Tuner",
            modifier = Modifier.size(24.dp),
          )
          Spacer(modifier = Modifier.size(4.dp))
          Text("Tuner Mode", fontSize = 16.sp)
        }
      }

      // Settings Button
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
          Icon(
            imageVector = Icons.Default.Settings,
            contentDescription = "Settings",
            modifier = Modifier.size(24.dp),
          )
          Spacer(modifier = Modifier.size(4.dp))
          Text("Settings", fontSize = 16.sp)
        }
      }
    }
  }
}
