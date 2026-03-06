package com.shaku.hero.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.material.Button
import androidx.compose.material.DropdownMenu
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiPitchDatabase
import com.shaku.hero.data.ShakuhachiRegister

/**
 * Reusable dropdown selector component for Shakuhachi length and register selections.
 *
 * @param selectedLength The currently selected shakuhachi length
 * @param onLengthChanged Callback when a new length is selected
 * @param selectedRegister The currently selected register (optional, only used in tuner)
 * @param onRegisterChanged Callback when a new register is selected (optional)
 * @param showRegister Whether to show the register dropdown (default: false)
 */
@Composable
fun ShakuhachiDropdownSelector(
    selectedLength: ShakuhachiLength,
    onLengthChanged: (ShakuhachiLength) -> Unit,
    selectedRegister: ShakuhachiRegister? = null,
    onRegisterChanged: ((ShakuhachiRegister) -> Unit)? = null,
    showRegister: Boolean = false,
) {
    var isLengthDropdownExpanded by remember { mutableStateOf(false) }
    var isRegisterDropdownExpanded by remember { mutableStateOf(false) }

    // Length dropdown selector
    Box {
        Button(
            onClick = { isLengthDropdownExpanded = true },
            colors =
                androidx.compose.material.ButtonDefaults.buttonColors(
                    backgroundColor = MaterialTheme.colors.surface,
                    contentColor = MaterialTheme.colors.onSurface,
                ),
            border = androidx.compose.material.ButtonDefaults.outlinedBorder,
        ) {
            Text(selectedLength.value.toString())
        }

        DropdownMenu(
            expanded = isLengthDropdownExpanded,
            onDismissRequest = { isLengthDropdownExpanded = false },
        ) {
            ShakuhachiPitchDatabase.getAllLengths().forEach { length ->
                DropdownMenuItem(onClick = {
                    isLengthDropdownExpanded = false
                    onLengthChanged(length)
                }) {
                    Text(length.value.toString())
                }
            }
        }
    }

    // Register dropdown selector (optional)
    if (showRegister && selectedRegister != null && onRegisterChanged != null) {
        Box {
            Button(
                onClick = { isRegisterDropdownExpanded = true },
                colors =
                    androidx.compose.material.ButtonDefaults.buttonColors(
                        backgroundColor = MaterialTheme.colors.surface,
                        contentColor = MaterialTheme.colors.onSurface,
                    ),
                border = androidx.compose.material.ButtonDefaults.outlinedBorder,
            ) {
                Text(selectedRegister.label)
            }

            DropdownMenu(
                expanded = isRegisterDropdownExpanded,
                onDismissRequest = { isRegisterDropdownExpanded = false },
            ) {
                ShakuhachiPitchDatabase.getAllRegisters().forEach { register ->
                    DropdownMenuItem(onClick = {
                        isRegisterDropdownExpanded = false
                        onRegisterChanged(register)
                    }) {
                        Text(register.label)
                    }
                }
            }
        }
    }
}
