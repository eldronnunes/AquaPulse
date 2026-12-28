package com.aquapulse.watertracker.alarm

import android.app.KeyguardManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AlarmOff
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aquapulse.watertracker.data.HydrationCalculator
import com.aquapulse.watertracker.data.model.DrinkType
import com.aquapulse.watertracker.data.repository.HydrationRepository
import com.aquapulse.watertracker.ui.theme.AquaPulseTheme

class AlarmAlertActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        configureLockScreen()

        val repo = HydrationRepository.getInstance(this)
        val settings = repo.getReminderSettings()
        val label = intent.getStringExtra(AlarmScheduler.EXTRA_ALARM_LABEL) ?: "Time to Drink Water"
        val suggestedMl = intent.getIntExtra(AlarmScheduler.EXTRA_SUGGESTED_ML, settings.defaultQuickMl)
        val notificationId = intent.getIntExtra(
            NotificationActionReceiver.EXTRA_NOTIFICATION_ID,
            AlarmNotificationHelper.NOTIFICATION_ID_ALARM
        )
        val unit = repo.getUnit()
        val formattedVolume = HydrationCalculator.formatVolume(suggestedMl, unit)

        AlarmSoundPlayer.start(
            context = this,
            soundEnabled = settings.soundEnabled,
            vibrationEnabled = settings.vibrationEnabled
        )

        setContent {
            AquaPulseTheme(darkTheme = true) {
                AlarmAlertScreen(
                    label = label,
                    formattedVolume = formattedVolume,
                    onDrank = {
                        AlarmSoundPlayer.stop()
                        AlarmNotificationHelper.cancelNotification(this, notificationId)
                        repo.logWater(
                            amountMl = suggestedMl,
                            drinkType = DrinkType.WATER,
                            note = "From alarm"
                        )
                        DataChangeNotifier.notifyChanged()
                        finish()
                    },
                    onSnooze = {
                        AlarmSoundPlayer.stop()
                        AlarmNotificationHelper.cancelNotification(this, notificationId)
                        AlarmScheduler.scheduleSnooze(
                            context = this,
                            minutes = 10,
                            label = label,
                            suggestedMl = suggestedMl,
                            fullScreen = true
                        )
                        finish()
                    },
                    onDismiss = {
                        AlarmSoundPlayer.stop()
                        AlarmNotificationHelper.cancelNotification(this, notificationId)
                        finish()
                    }
                )
            }
        }
    }

    private fun configureLockScreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            val km = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
            km.requestDismissKeyguard(this, null)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
            )
        }
    }

    override fun onDestroy() {
        AlarmSoundPlayer.stop()
        super.onDestroy()
    }
}

@Composable
private fun AlarmAlertScreen(
    label: String,
    formattedVolume: String,
    onDrank: () -> Unit,
    onSnooze: () -> Unit,
    onDismiss: () -> Unit
) {
    val transition = rememberInfiniteTransition(label = "alarm_pulse")
    val outerScale by transition.animateFloat(
        initialValue = 0.9f,
        targetValue = 1.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "outer_scale"
    )
    val innerScale by transition.animateFloat(
        initialValue = 0.95f,
        targetValue = 1.1f,
        animationSpec = infiniteRepeatable(
            animation = tween(800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "inner_scale"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF031926), Color(0xFF004E7C), Color(0xFF0077B6))
                )
            )
            .systemBarsPadding()
            .padding(28.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(modifier = Modifier.height(24.dp))
                Text(
                    text = "AQUAPULSE ALARM",
                    style = MaterialTheme.typography.labelLarge,
                    letterSpacing = 2.5.sp,
                    color = Color(0xFF90E0EF)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Suggested intake: $formattedVolume",
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color(0xFFCAF0F8)
                )
            }

            Box(contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .size(220.dp)
                        .scale(outerScale)
                        .background(Color(0x2848CAE4), CircleShape)
                )
                Box(
                    modifier = Modifier
                        .size(164.dp)
                        .scale(innerScale)
                        .background(Color(0x4500B4D8), CircleShape)
                )
                Box(
                    modifier = Modifier
                        .size(112.dp)
                        .background(Color.White, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WaterDrop,
                        contentDescription = null,
                        tint = Color(0xFF0077B6),
                        modifier = Modifier.size(62.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = onDrank,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF06D6A0),
                        contentColor = Color(0xFF05202A)
                    )
                ) {
                    Icon(Icons.Rounded.WaterDrop, contentDescription = null)
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(
                        text = "I Drank $formattedVolume",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onSnooze,
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x88CAF0F8))
                    ) {
                        Icon(Icons.Rounded.Snooze, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Snooze 10m")
                    }

                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFFFCCD5)),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x88FFCCD5))
                    ) {
                        Icon(Icons.Rounded.AlarmOff, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Dismiss")
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}
