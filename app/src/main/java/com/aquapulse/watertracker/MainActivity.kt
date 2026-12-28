package com.aquapulse.watertracker

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.MonitorWeight
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aquapulse.watertracker.ui.screens.AlarmsScreen
import com.aquapulse.watertracker.ui.screens.HomeScreen
import com.aquapulse.watertracker.ui.screens.SettingsScreen
import com.aquapulse.watertracker.ui.screens.WeightScreen
import com.aquapulse.watertracker.ui.state.HydrationViewModel
import com.aquapulse.watertracker.ui.theme.AquaPulseTheme

private enum class AppTab(val label: String, val icon: ImageVector) {
    TODAY("Today", Icons.Rounded.WaterDrop),
    WEIGHT("Weight", Icons.Rounded.MonitorWeight),
    ALARMS("Alarms", Icons.Rounded.Alarm),
    SETTINGS("Settings", Icons.Rounded.Settings)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AquaPulseRoot()
        }
    }
}

@Composable
private fun AquaPulseRoot(vm: HydrationViewModel = viewModel()) {
    val state by vm.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    val darkTheme = when (state.darkModePref) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }

    LaunchedEffect(Unit) {
        vm.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    AquaPulseTheme(darkTheme = darkTheme) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                androidx.compose.foundation.layout.Column {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp
                    ) {
                        AppTab.entries.forEachIndexed { index, tab ->
                            NavigationBarItem(
                                selected = selectedTab == index,
                                onClick = {
                                    selectedTab = index
                                    vm.refreshAll()
                                },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                )
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                when (AppTab.entries[selectedTab]) {
                    AppTab.TODAY -> HomeScreen(
                        state = state,
                        onQuickAdd = vm::addWater,
                        onDeleteLog = vm::deleteLog,
                        onUndoLast = vm::undoLastAdded,
                        onOpenAlarmsTab = { selectedTab = AppTab.ALARMS.ordinal }
                    )
                    AppTab.WEIGHT -> WeightScreen(
                        state = state,
                        onLogWeight = vm::logWeight,
                        onDeleteWeight = vm::deleteWeightLog
                    )
                    AppTab.ALARMS -> AlarmsScreen(
                        state = state,
                        onUpdateSettings = vm::updateReminderSettings,
                        onRegenerateAutoAlarms = vm::regenerateTodayAlarms,
                        onSaveAlarm = vm::addOrUpdateAlarm,
                        onToggleAlarm = vm::toggleAlarm,
                        onDeleteAlarm = vm::deleteAlarm,
                        onTestNotification = vm::triggerTestNotification,
                        onTestFullAlarm = vm::triggerTestFullAlarm
                    )
                    AppTab.SETTINGS -> SettingsScreen(
                        state = state,
                        onUpdateProfile = vm::updateBodyProfile,
                        onUpdateGoal = vm::updateDailyGoal,
                        onUpdateUnit = vm::updateUnit,
                        onUpdateWeightUnit = vm::updateWeightUnit,
                        onUpdateDarkModePref = vm::updateDarkModePref,
                        onClearToday = vm::clearTodayLogs,
                        onClearAll = vm::clearAllLogs
                    )
                }
            }
        }
    }
}
