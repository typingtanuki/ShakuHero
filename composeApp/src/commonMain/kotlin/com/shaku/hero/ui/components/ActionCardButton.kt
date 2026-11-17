package com.shaku.hero.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.Button
import androidx.compose.material.ButtonDefaults
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun ActionCardButton(
  title: String,
  icon: ImageVector,
  onClick: () -> Unit,
  backgroundColor: Color,
  contentColor: Color,
  modifier: Modifier = Modifier,
) {
  Button(
    onClick = onClick,
    modifier = Modifier.heightIn(min = 80.dp).padding(4.dp).then(modifier),
    colors = ButtonDefaults.buttonColors(backgroundColor = backgroundColor, contentColor = contentColor),
  ) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
      Icon(icon, contentDescription = null, modifier = Modifier.size(24.dp))
      Spacer(modifier = Modifier.size(4.dp))
      Text(title, fontSize = 16.sp)
    }
  }
}
