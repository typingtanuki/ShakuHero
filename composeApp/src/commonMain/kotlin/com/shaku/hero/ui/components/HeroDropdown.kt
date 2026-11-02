package com.shaku.hero.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.Checkbox
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.ExposedDropdownMenuBox
import androidx.compose.material.ExposedDropdownMenuDefaults
import androidx.compose.material.OutlinedTextField
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * A generic dropdown component using Material's ExposedDropdownMenuBox.
 */
@OptIn(ExperimentalMaterialApi::class)
@Composable
fun <T> HeroDropdown(
  label: String,
  options: List<T>,
  selected: T,
  onSelected: (T) -> Unit,
  modifier: Modifier = Modifier,
  optionToText: (T) -> String = { it.toString() },
) {
  var expanded by remember { mutableStateOf(false) }

  ExposedDropdownMenuBox(
    expanded = expanded,
    onExpandedChange = { expanded = !expanded },
    modifier = modifier,
  ) {
    OutlinedTextField(
      value = optionToText(selected),
      onValueChange = {},
      readOnly = true,
      label = { Text(label) },
      trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
      modifier = Modifier.fillMaxWidth(),
    )
    ExposedDropdownMenu(
      expanded = expanded,
      onDismissRequest = { expanded = false },
    ) {
      options.forEach { option ->
        DropdownMenuItem(
          onClick = {
            onSelected(option)
            expanded = false
          },
        ) {
          Text(text = optionToText(option))
        }
      }
    }
  }
}

/**
 * A variant of [HeroDropdown] that uses a simple label and has a custom content for items.
 * Useful for filters with checkboxes.
 */
@OptIn(ExperimentalMaterialApi::class)
@Composable
fun HeroFilterDropdown(
  label: @Composable () -> Unit,
  expanded: Boolean,
  onExpandedChange: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
  content: @Composable () -> Unit,
) {
  ExposedDropdownMenuBox(
    expanded = expanded,
    onExpandedChange = onExpandedChange,
    modifier = modifier,
  ) {
    label()
    ExposedDropdownMenu(
      expanded = expanded,
      onDismissRequest = { onExpandedChange(false) },
      modifier = Modifier.widthIn(min = 280.dp),
    ) {
      content()
    }
  }
}

@Composable
fun HeroFilterCheckboxItem(
  label: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) {
  DropdownMenuItem(onClick = { onCheckedChange(!checked) }) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Checkbox(checked = checked, onCheckedChange = null)
      Spacer(modifier = Modifier.width(8.dp))
      Text(label)
    }
  }
}
