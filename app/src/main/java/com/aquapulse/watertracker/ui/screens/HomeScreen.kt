package com.aquapulse.watertracker.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.aquapulse.watertracker.data.HydrationCalculator
import com.aquapulse.watertracker.data.model.DrinkType
import com.aquapulse.watertracker.ui.components.AddDrinkDialog
import com.aquapulse.watertracker.ui.components.CompactWeekStrip
import com.aquapulse.watertracker.ui.components.MinimalCard
import com.aquapulse.watertracker.ui.components.NextAlarmPill
import com.aquapulse.watertracker.ui.components.WaterGaugeCard
import com.aquapulse.watertracker.ui.components.WaterLogRow
import com.aquapulse.watertracker.ui.state.HydrationUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(
    state: HydrationUiState,
    onQuickAdd: (amountMl: Int, drinkType: DrinkType, note: String) -> Unit,
    onDeleteLog: (Long) -> Unit,
    onUndoLast: () -> Unit,
    onOpenAlarmsTab: () -> Unit
) {
    var showCustomDialog by remember { mutableStateOf(false) }
    val dateHeader = remember {
        SimpleDateFormat("EEE, MMM d", Locale.US).format(Date())
    }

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
                        text = "Today",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = dateHeader,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (state.lastAddedLogId != null) {
                    TextButton(onClick = onUndoLast) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Undo,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Undo")
                    }
                }
            }
        }

        item {
            WaterGaugeCard(
                totalMl = state.todayTotalMl,
                goalMl = state.dailyGoalMl,
                unit = state.unit,
                streakDays = state.currentStreak
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                state.quickPresetsMl.take(4).forEach { ml ->
                    Surface(
                        onClick = { onQuickAdd(ml, DrinkType.WATER, "") },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "+${HydrationCalculator.formatVolume(ml, state.unit, includeUnit = false)}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
                Surface(
                    onClick = { showCustomDialog = true },
                    modifier = Modifier.size(48.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primary
                ) {
                    Row(
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Custom drink",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        item {
            NextAlarmPill(
                nextAlarm = state.nextAlarm,
                onClick = onOpenAlarmsTab
            )
        }

        item {
            MinimalCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Last 7 days",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val weekSummaries = state.recentSummaries.takeLast(7)
                    val avgMl = if (weekSummaries.isEmpty()) 0 else weekSummaries.sumOf { it.totalMl } / weekSummaries.size
                    Text(
                        text = "Avg ${HydrationCalculator.formatVolume(avgMl, state.unit)}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
                CompactWeekStrip(summaries = state.recentSummaries)
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Log",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "${state.todayLogs.size}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (state.todayLogs.isEmpty()) {
            item {
                Text(
                    text = "No drinks yet today.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            }
        } else {
            itemsIndexed(state.todayLogs, key = { _, item -> item.id }) { idx, log ->
                Column {
                    WaterLogRow(
                        log = log,
                        unit = state.unit,
                        onDelete = { onDeleteLog(log.id) }
                    )
                    if (idx < state.todayLogs.lastIndex) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.65f))
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(8.dp)) }
    }

    if (showCustomDialog) {
        AddDrinkDialog(
            unit = state.unit,
            onDismiss = { showCustomDialog = false },
            onAdd = { amountMl, type, note ->
                showCustomDialog = false
                onQuickAdd(amountMl, type, note)
            }
        )
    }
}
