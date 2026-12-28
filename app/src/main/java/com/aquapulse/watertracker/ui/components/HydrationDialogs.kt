package com.aquapulse.watertracker.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.aquapulse.watertracker.data.HydrationCalculator
import com.aquapulse.watertracker.data.model.BodyProfile
import com.aquapulse.watertracker.data.model.DrinkType
import com.aquapulse.watertracker.data.model.HydrationAlarm
import com.aquapulse.watertracker.data.model.VolumeUnit
import com.aquapulse.watertracker.data.model.WeightUnit
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun AddDrinkDialog(
    unit: VolumeUnit,
    onDismiss: () -> Unit,
    onAdd: (amountMl: Int, drinkType: DrinkType, note: String) -> Unit
) {
    var selectedType by remember { mutableStateOf(DrinkType.WATER) }
    var amountSlider by remember { mutableFloatStateOf(250f) }
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add drink") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = HydrationCalculator.formatVolume(amountSlider.roundToInt(), unit),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Slider(
                    value = amountSlider,
                    onValueChange = { amountSlider = (it / 25f).roundToInt() * 25f },
                    valueRange = 50f..1000f
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DrinkType.entries.forEach { type ->
                        FilterChip(
                            selected = selectedType == type,
                            onClick = { selectedType = type },
                            leadingIcon = {
                                Icon(
                                    imageVector = drinkIcon(type),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text(type.displayName) }
                        )
                    }
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Note (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = { onAdd(amountSlider.roundToInt(), selectedType, note.trim()) }) {
                Text("Log")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun LogWeightDialog(
    initialWeightKg: Float,
    weightUnit: WeightUnit,
    waterUnit: VolumeUnit,
    profile: BodyProfile,
    onDismiss: () -> Unit,
    onSave: (weightKg: Float, note: String) -> Unit
) {
    val initialDisplay = if (weightUnit == WeightUnit.KG) {
        initialWeightKg.toDouble()
    } else {
        HydrationCalculator.kgToLb(initialWeightKg)
    }
    var weightText by remember {
        mutableStateOf(String.format(Locale.US, "%.1f", initialDisplay))
    }
    var note by remember { mutableStateOf("") }

    val parsedDisplay = weightText.toDoubleOrNull()
    val parsedKg = parsedDisplay?.let {
        if (weightUnit == WeightUnit.KG) it.toFloat() else HydrationCalculator.lbToKg(it)
    }?.takeIf { it in 30f..250f }

    val previewGoal = parsedKg?.let { kg ->
        HydrationCalculator.calculateScientificHydration(profile.copy(weightKg = kg)).dailyDrinkGoalMl
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Log weight") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = weightText,
                    onValueChange = { input ->
                        if (input.length <= 6 && input.all { it.isDigit() || it == '.' }) {
                            weightText = input
                        }
                    },
                    label = { Text("Weight (${weightUnit.label})") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )

                if (previewGoal != null && profile.autoUpdateGoalFromWeight) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = "Updated water goal · ${HydrationCalculator.formatVolume(previewGoal, waterUnit)}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Note (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = parsedKg != null,
                onClick = { parsedKg?.let { onSave(it, note.trim()) } }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlarmEditorDialog(
    initialAlarm: HydrationAlarm?,
    unit: VolumeUnit,
    onDismiss: () -> Unit,
    onSave: (HydrationAlarm) -> Unit
) {
    val timePickerState = rememberTimePickerState(
        initialHour = initialAlarm?.hour ?: 9,
        initialMinute = initialAlarm?.minute ?: 0,
        is24Hour = false
    )
    var label by remember { mutableStateOf(initialAlarm?.label ?: "Water reminder") }
    var suggestedMl by remember { mutableFloatStateOf((initialAlarm?.suggestedMl ?: 250).toFloat()) }
    var fullScreen by remember { mutableStateOf(initialAlarm?.fullScreenAlarm ?: false) }
    var daysMask by remember { mutableIntStateOf(initialAlarm?.daysMask ?: HydrationAlarm.ALL_DAYS_MASK) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initialAlarm == null) "New alarm" else "Edit alarm") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TimePicker(state = timePickerState)

                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Label") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Suggested: ${HydrationCalculator.formatVolume(suggestedMl.roundToInt(), unit)}",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Slider(
                        value = suggestedMl,
                        onValueChange = { suggestedMl = (it / 25f).roundToInt() * 25f },
                        valueRange = 100f..750f
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    HydrationAlarm.DAY_LABELS.forEachIndexed { idx, letter ->
                        val bit = 1 shl idx
                        val active = (daysMask and bit) != 0
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(
                                    if (active) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surfaceVariant
                                )
                                .clickable {
                                    daysMask = if (active) daysMask and bit.inv() else daysMask or bit
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = letter,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Full-screen alarm", style = MaterialTheme.typography.bodyLarge)
                    Switch(checked = fullScreen, onCheckedChange = { fullScreen = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val safeMask = if (daysMask == 0) HydrationAlarm.ALL_DAYS_MASK else daysMask
                    onSave(
                        HydrationAlarm(
                            id = initialAlarm?.id ?: 0L,
                            hour = timePickerState.hour,
                            minute = timePickerState.minute,
                            label = label.trim().ifBlank { "Water reminder" },
                            suggestedMl = suggestedMl.roundToInt(),
                            enabled = initialAlarm?.enabled ?: true,
                            fullScreenAlarm = fullScreen,
                            daysMask = safeMask,
                            isAutoGenerated = initialAlarm?.isAutoGenerated ?: false
                        )
                    )
                }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SimpleTimePickerDialog(
    title: String,
    initialHour: Int,
    initialMinute: Int,
    onDismiss: () -> Unit,
    onConfirm: (hour: Int, minute: Int) -> Unit
) {
    val state = rememberTimePickerState(
        initialHour = initialHour,
        initialMinute = initialMinute,
        is24Hour = false
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                TimePicker(state = state)
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(state.hour, state.minute) }) {
                Text("Set")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
