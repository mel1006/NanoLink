package com.example.nanolink.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.example.nanolink.R
import com.example.nanolink.domain.DashboardActions
import com.example.nanolink.domain.SyncSettings
import kotlin.math.roundToInt

@Composable
internal fun LightSettingsCard(settings: SyncSettings, actions: DashboardActions) {
    DashboardCard(R.string.ui_settings) {
        SettingSwitch(
            label = R.string.ui_morning,
            description = R.string.ui_morning_hint,
            checked = settings.morningOnly,
            tag = "morning-filter",
        ) { enabled -> actions.updateSettings { it.copy(morningOnly = enabled) } }
        SettingSlider(
            label = R.string.ui_lead,
            value = settings.leadMinutes,
            bounds = 5..60,
            stepSize = 5,
            unit = R.string.ui_minutes,
            tag = "lead-minutes",
        ) { value -> actions.updateSettings { it.copy(leadMinutes = value) } }
        SettingSlider(
            label = R.string.ui_start_brightness,
            value = settings.startBrightness,
            bounds = 1..20,
            stepSize = 1,
            unit = R.string.ui_brightness_value,
            tag = "start-brightness",
        ) { value -> actions.updateSettings { it.copy(startBrightness = value) } }
        SettingSlider(
            label = R.string.ui_target_brightness,
            value = settings.targetBrightness,
            bounds = 20..100,
            stepSize = 5,
            unit = R.string.ui_brightness_value,
            tag = "target-brightness",
        ) { value -> actions.updateSettings { it.copy(targetBrightness = value) } }
    }
}

@Composable
internal fun SettingSwitch(
    @StringRes label: Int,
    @StringRes description: Int,
    checked: Boolean,
    tag: String,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tag)
            .toggleable(checked, role = Role.Switch, onValueChange = onCheckedChange),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(label), style = MaterialTheme.typography.titleMedium)
            Hint(description)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun SettingSlider(
    @StringRes label: Int,
    value: Int,
    bounds: IntRange,
    stepSize: Int,
    @StringRes unit: Int,
    tag: String,
    onChange: (Int) -> Unit,
) {
    var pending by remember(value) { mutableIntStateOf(value) }
    val title = stringResource(label)
    val formatted = stringResource(unit, pending)
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            Text(
                formatted, style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.background(MaterialTheme.colorScheme.primaryContainer, CircleShape)
                    .padding(horizontal = 10.dp, vertical = 3.dp),
            )
        }
        Slider(
            value = pending.toFloat(),
            onValueChange = { raw ->
                val index = ((raw - bounds.first) / stepSize).roundToInt()
                pending = (bounds.first + index * stepSize).coerceIn(bounds)
            },
            onValueChangeFinished = { if (pending != value) onChange(pending) },
            valueRange = bounds.first.toFloat()..bounds.last.toFloat(),
            steps = (bounds.last - bounds.first) / stepSize - 1,
            modifier = Modifier.testTag(tag).semantics {
                contentDescription = title
                stateDescription = formatted
            },
        )
    }
}
