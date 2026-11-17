package com.shaku.hero.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

@Composable
fun CountdownOverlay(seconds: Int) {
  Box(
    modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = seconds.toString(),
      style =
        MaterialTheme.typography.h1.copy(
          color = Color.White,
          fontSize = 120.sp,
          fontWeight = FontWeight.Bold,
        ),
    )
  }
}
