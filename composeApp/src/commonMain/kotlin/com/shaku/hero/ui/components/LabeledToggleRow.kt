package com.shaku.hero.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.Checkbox
import androidx.compose.material.Switch
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

@Composable
fun LabeledCheckboxRow(
  label: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
) {
  LabeledToggleRow(
    label = label,
    checked = checked,
    onCheckedChange = onCheckedChange,
    enabled = enabled,
    role = Role.Checkbox,
    labelFirst = false,
    modifier = modifier,
  ) {
    Checkbox(checked = checked, onCheckedChange = null, enabled = enabled)
  }
}

@Composable
fun LabeledSwitchRow(
  label: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
) {
  LabeledToggleRow(
    label = label,
    checked = checked,
    onCheckedChange = onCheckedChange,
    enabled = enabled,
    role = Role.Switch,
    labelFirst = true,
    modifier = modifier,
  ) {
    Switch(checked = checked, onCheckedChange = null, enabled = enabled)
  }
}

@Composable
private fun LabeledToggleRow(
  label: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  enabled: Boolean,
  role: Role,
  labelFirst: Boolean,
  modifier: Modifier,
  control: @Composable () -> Unit,
) {
  Row(
    modifier =
      modifier.toggleable(
        value = checked,
        enabled = enabled,
        role = role,
        onValueChange = onCheckedChange,
      ),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    if (labelFirst) {
      Text(label, modifier = Modifier.weight(1f))
      control()
    } else {
      control()
      Text(label)
    }
  }
}
