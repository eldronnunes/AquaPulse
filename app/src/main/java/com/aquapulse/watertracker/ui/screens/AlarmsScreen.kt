package com.aquapulse.watertracker.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.aquapulse.watertracker.data.HydrationCalculator
import com.aquapulse.watertracker.data.model.HydrationAlarm
import com.aquapulse.watertracker.data.model.ReminderSettings
import com.aquapulse.watertracker.ui.components.AlarmEditorDialog
import com.aquapulse.watertracker.ui.components.MinimalCard
import com.aquapulse.watertracker.ui.components.SimpleTimePickerDialog
import com.aquapulse.watertracker.ui.state.HydrationUiState
import com.aquapulse.watertracker.ui.theme.AmberWarning

@Composable
fun AlarmsScreen(
    state: HydrationUiState,
    onUpdateSettings: (ReminderSettings, Boolean) -> Unit,
    onRegenerateAutoAlarms: () -> Unit,
    onSaveAlarm: (HydrationAlarm) -> Unit,
    onToggleAlarm: (HydrationAlarm, Boolean) -> Unit,
    onDeleteAlarm: (HydrationAlarm) -> Unit,
    onTestNotification: () -> Unit,
    onTestFullAlarm: () -> Unit
) {
    val context = LocalContext.current
    var editingAlarm by remember { mutableStateOf<HydrationAlarm?>(null) }
    var showNewAlarmDialog by remember { mutableStateOf(false) }
    var showStartTimePicker by remember { mutableStateOf(false) }
    var showEndTimePicker by remember { mutableStateOf(false) }

    var hasNotifPermission by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else true
        )
    }

    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted
    }

    val settings = state.reminderSettings

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Alarms",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "${state.alarms.count { it.enabled }} active across the day",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Button(
                    onClick = { showNewAlarmDialog = true },
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add")
                }
            }
        }

        if (!hasNotifPermission) {
            item {
                MinimalPermissionBanner(
                    text = "Allow notifications so alarms can alert you.",
                    actionLabel = "Allow",
                    onAction = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                )
            }
        }

        if (!state.canScheduleExactAlarms && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            item {
                MinimalPermissionBanner(
                    text = "Enable exact alarms for precise reminders.",
                    actionLabel = "Open",
                    onAction = {
                        runCatching {
                            context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM))
                        }
                    }
                )
            }
        }

        item {
            MinimalCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Auto daily schedule",
                            style = MaterialTheme.typography.titleMedium
                        )
                        val autoAlarms = state.alarms.filter { it.isAutoGenerated }
                        val customEnabled = state.alarms.filter { !it.isAutoGenerated && it.enabled }
                        val avgCup = if (autoAlarms.isNotEmpty()) autoAlarms.sumOf { it.suggestedMl } / autoAlarms.size else 0
                        Text(
                            text = if (settings.autoScheduleEnabled) {
                                buildString {
                                    if (customEnabled.isNotEmpty()) {
                                        append("${autoAlarms.size} auto + ${customEnabled.size} custom")
                                    } else {
                                        append("${autoAlarms.size} reminders · ~${HydrationCalculator.formatVolume(avgCup, state.unit)} each")
                                    }
                                    append(" · ${HydrationCalculator.formatVolume(state.dailyGoalMl, state.unit)}")
                                }
                            } else {
                                "Automatically add alarms to reach your daily goal"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.autoScheduleEnabled,
                        onCheckedChange = {
                            onUpdateSettings(settings.copy(autoScheduleEnabled = it), true)
                        }
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MinimalTimeChip(
                        label = "Wake",
                        time = HydrationCalculator.formatTime(settings.startHour, settings.startMinute),
                        onClick = { showStartTimePicker = true },
                        modifier = Modifier.weight(1f)
                    )
                    MinimalTimeChip(
                        label = "Sleep",
                        time = HydrationCalculator.formatTime(settings.endHour, settings.endMinute),
                        onClick = { showEndTimePicker = true },
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.65f))

                MinimalSwitchRow(
                    title = "Sound",
                    checked = settings.soundEnabled,
                    onCheckedChange = { onUpdateSettings(settings.copy(soundEnabled = it), false) }
                )
                MinimalSwitchRow(
                    title = "Vibration",
                    checked = settings.vibrationEnabled,
                    onCheckedChange = { onUpdateSettings(settings.copy(vibrationEnabled = it), false) }
                )
                MinimalSwitchRow(
                    title = "Smart skip (last 30m)",
                    checked = settings.smartSkipEnabled,
                    onCheckedChange = { onUpdateSettings(settings.copy(smartSkipEnabled = it), false) }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = onTestNotification) { Text("Test alert") }
                        TextButton(onClick = onTestFullAlarm) { Text("Test alarm") }
                    }
                    if (settings.autoScheduleEnabled) {
                        TextButton(onClick = onRegenerateAutoAlarms) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Rebuild")
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "Schedule",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (state.alarms.isEmpty()) {
            item {
                Text(
                    text = "No alarms scheduled. Turn on Auto daily schedule or tap Add.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            }
        } else {
            itemsIndexed(state.alarms, key = { _, item -> item.id }) { idx, alarm ->
                Column {
                    MinimalAlarmRow(
                        alarm = alarm,
                        unitLabel = HydrationCalculator.formatVolume(alarm.suggestedMl, state.unit),
                        onToggle = { onToggleAlarm(alarm, it) },
                        onClick = { editingAlarm = alarm },
                        onDelete = { onDeleteAlarm(alarm) }
                    )
                    if (idx < state.alarms.lastIndex) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.65f))
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(8.dp)) }
    }

    if (showNewAlarmDialog) {
        AlarmEditorDialog(
            initialAlarm = null,
            unit = state.unit,
            onDismiss = { showNewAlarmDialog = false },
            onSave = {
                showNewAlarmDialog = false
                onSaveAlarm(it)
            }
        )
    }

    editingAlarm?.let { target ->
        AlarmEditorDialog(
            initialAlarm = target,
            unit = state.unit,
            onDismiss = { editingAlarm = null },
            onSave = {
                editingAlarm = null
                onSaveAlarm(it)
            }
        )
    }

    if (showStartTimePicker) {
        SimpleTimePickerDialog(
            title = "Wake time",
            initialHour = settings.startHour,
            initialMinute = settings.startMinute,
            onDismiss = { showStartTimePicker = false },
            onConfirm = { h, m ->
                showStartTimePicker = false
                onUpdateSettings(settings.copy(startHour = h, startMinute = m), true)
            }
        )
    }

    if (showEndTimePicker) {
        SimpleTimePickerDialog(
            title = "Sleep time",
            initialHour = settings.endHour,
            initialMinute = settings.endMinute,
            onDismiss = { showEndTimePicker = false },
            onConfirm = { h, m ->
                showEndTimePicker = false
                onUpdateSettings(settings.copy(endHour = h, endMinute = m), true)
            }
        )
    }
}

@Composable
private fun MinimalAlarmRow(
    alarm: HydrationAlarm,
    unitLabel: String,
    onToggle: (Boolean) -> Unit,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = HydrationCalculator.formatTime(alarm.hour, alarm.minute),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = if (alarm.enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (alarm.isAutoGenerated) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = "Auto",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            Text(
                text = "${alarm.label} · $unitLabel",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
        if (!alarm.isAutoGenerated) {
            IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Remove alarm",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
        Switch(checked = alarm.enabled, onCheckedChange = onToggle)
    }
}

@Composable
private fun MinimalTimeChip(
    label: String,
    time: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = time,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun MinimalSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun MinimalPermissionBanner(
    text: String,
    actionLabel: String,
    onAction: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = AmberWarning.copy(alpha = 0.12f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onAction) {
                Text(actionLabel)
            }
        }
    }
}
