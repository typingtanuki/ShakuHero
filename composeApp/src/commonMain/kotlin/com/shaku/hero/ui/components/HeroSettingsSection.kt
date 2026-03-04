package com.shaku.hero.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.Button
import androidx.compose.material.ButtonDefaults
import androidx.compose.material.DropdownMenu
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.Icon
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Surface
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiRegister

/**
 * Hero mode settings section - now at the top of the screen
 */
@Composable
fun HeroSettingsSection(
    selectedLength: ShakuhachiLength,
    bpm: Int,
    onLengthChanged: (ShakuhachiLength) -> Unit,
    onRegisterChanged: (ShakuhachiRegister) -> Unit,
    onBpmChanged: (Int) -> Unit,
) {
    Surface(
        elevation = 2.dp,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text("Settings", style = MaterialTheme.typography.subtitle2.copy(fontWeight = FontWeight.Bold))

            Spacer(modifier = Modifier.height(8.dp))

            // Shakuhachi length selector using reusable component
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Length:", modifier = Modifier.width(80.dp))
                Spacer(modifier = Modifier.width(8.dp))

                ShakuhachiDropdownSelector(
                    selectedLength = selectedLength,
                    onLengthChanged = onLengthChanged,
                    showRegister = false,
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // BPM selector
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Tempo (BPM):", modifier = Modifier.width(80.dp))
                Spacer(modifier = Modifier.width(8.dp))

                var expanded by remember { mutableStateOf(false) }
                val bpmOptions = listOf(40, 50, 60, 72, 80, 90, 100, 120)

                androidx.compose.foundation.layout.Box {
                    Button(
                        onClick = { expanded = true },
                        colors =
                            ButtonDefaults.buttonColors(
                                backgroundColor = MaterialTheme.colors.surface,
                                contentColor = MaterialTheme.colors.onSurface,
                            ),
                        border = ButtonDefaults.outlinedBorder,
                    ) {
                        Text(bpm.toString())
                        Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                    }

                    DropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false },
                    ) {
                        bpmOptions.forEach { option ->
                            DropdownMenuItem(onClick = {
                                onBpmChanged(option)
                                expanded = false
                            }) {
                                Text(option.toString())
                            }
                        }
                    }
                }
            }
        }
    }
}
