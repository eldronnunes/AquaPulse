package com.aquapulse.watertracker.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.BubbleChart
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ElectricBolt
import androidx.compose.material.icons.rounded.EmojiNature
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aquapulse.watertracker.alarm.NextAlarmInfo
import com.aquapulse.watertracker.data.HydrationCalculator
import com.aquapulse.watertracker.data.model.DailySummary
import com.aquapulse.watertracker.data.model.DrinkType
import com.aquapulse.watertracker.data.model.VolumeUnit
import com.aquapulse.watertracker.data.model.WaterLog
import com.aquapulse.watertracker.data.model.WeightLog
import com.aquapulse.watertracker.data.model.WeightUnit
import com.aquapulse.watertracker.ui.theme.MintSuccess
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

fun drinkIcon(type: DrinkType): ImageVector {
    return when (type) {
        DrinkType.WATER -> Icons.Rounded.WaterDrop
        DrinkType.SPARKLING -> Icons.Rounded.BubbleChart
        DrinkType.HERBAL_TEA -> Icons.Rounded.LocalCafe
        DrinkType.ELECTROLYTE -> Icons.Rounded.ElectricBolt
        DrinkType.INFUSED -> Icons.Rounded.EmojiNature
    }
}

/**
 * Calm, flat container with subtle 1dp hairline border instead of heavy shadows.
 */
@Composable
fun MinimalCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            content = content
        )
    }
}

@Composable
fun WaterGaugeCard(
    totalMl: Int,
    goalMl: Int,
    unit: VolumeUnit,
    streakDays: Int,
    modifier: Modifier = Modifier
) {
    val rawProgress = if (goalMl <= 0) 0f else (totalMl.toFloat() / goalMl.toFloat())
    val clampedProgress = rawProgress.coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = clampedProgress,
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = "water_progress"
    )
    val waveTransition = rememberInfiniteTransition(label = "wave_anim")
    val wavePhase by waveTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase"
    )

    val percent = (rawProgress * 100f).roundToInt()
    val goalMet = totalMl >= goalMl && goalMl > 0
    val remainingMl = (goalMl - totalMl).coerceAtLeast(0)

    val primaryColor = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val activeAccent = if (goalMet) MintSuccess else primaryColor

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier.size(204.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(204.dp)) {
                val strokeWidth = 8.dp.toPx()
                val diameter = size.minDimension - strokeWidth
                val topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f)
                val arcSize = Size(diameter, diameter)

                // Hairline outer track
                drawArc(
                    color = trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )

                // Inner calm liquid circle
                val innerRadius = (diameter / 2f) - 14.dp.toPx()
                val center = Offset(size.width / 2f, size.height / 2f)
                val circlePath = Path().apply {
                    addOval(
                        androidx.compose.ui.geometry.Rect(
                            left = center.x - innerRadius,
                            top = center.y - innerRadius,
                            right = center.x + innerRadius,
                            bottom = center.y + innerRadius
                        )
                    )
                }

                drawCircle(
                    color = trackColor.copy(alpha = 0.38f),
                    radius = innerRadius,
                    center = center
                )

                clipPath(circlePath) {
                    val waterTop = center.y + innerRadius - (innerRadius * 2f * animatedProgress)
                    val amp = if (animatedProgress in 0.03f..0.97f) 5.dp.toPx() else 1.5.dp.toPx()
                    val left = center.x - innerRadius
                    val right = center.x + innerRadius
                    val bottom = center.y + innerRadius + 6.dp.toPx()

                    val wavePath = Path().apply {
                        moveTo(left, bottom)
                        lineTo(left, waterTop)
                        val steps = 36
                        for (i in 0..steps) {
                            val x = left + (right - left) * (i / steps.toFloat())
                            val y = waterTop + sin(wavePhase + (i / steps.toFloat()) * 2f * PI).toFloat() * amp
                            lineTo(x, y)
                        }
                        lineTo(right, bottom)
                        close()
                    }
                    drawPath(
                        path = wavePath,
                        color = activeAccent.copy(alpha = 0.22f)
                    )
                }

                if (animatedProgress > 0f) {
                    drawArc(
                        color = activeAccent,
                        startAngle = -90f,
                        sweepAngle = animatedProgress * 360f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = HydrationCalculator.formatVolume(totalMl, unit, includeUnit = false),
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontSize = 38.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "of ${HydrationCalculator.formatVolume(goalMl, unit)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = buildString {
                if (goalMet) {
                    append("Goal reached")
                } else {
                    append("$percent% · ${HydrationCalculator.formatVolume(remainingMl, unit)} left")
                }
                if (streakDays > 0) {
                    append(" · ${streakDays}d streak")
                }
            },
            style = MaterialTheme.typography.bodyMedium,
            color = if (goalMet) MintSuccess else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun NextAlarmPill(
    nextAlarm: NextAlarmInfo?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val now = System.currentTimeMillis()
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.Alarm,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = if (nextAlarm != null) {
                    val cal = Calendar.getInstance().apply { timeInMillis = nextAlarm.triggerMillis }
                    val timeText = HydrationCalculator.formatTime(
                        cal.get(Calendar.HOUR_OF_DAY),
                        cal.get(Calendar.MINUTE)
                    )
                    "Next · $timeText · ${nextAlarm.label}"
                } else {
                    "No active alarms"
                },
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
                maxLines = 1
            )
            if (nextAlarm != null) {
                Text(
                    text = HydrationCalculator.formatMinutesRemaining(nextAlarm.triggerMillis, now),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun CompactWeekStrip(
    summaries: List<DailySummary>,
    modifier: Modifier = Modifier
) {
    if (summaries.isEmpty()) return
    val lastSeven = summaries.takeLast(7)
    val maxVal = (lastSeven.maxOfOrNull { maxOf(it.totalMl, it.goalMl) } ?: 2500).coerceAtLeast(1000)
    val primary = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.surfaceVariant
    val inputFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val dayFmt = SimpleDateFormat("EEEEE", Locale.US) // Single letter weekday

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom
    ) {
        lastSeven.forEachIndexed { idx, s ->
            val ratio = (s.totalMl.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f)
            val isToday = idx == lastSeven.lastIndex
            val letter = runCatching {
                dayFmt.format(inputFmt.parse(s.dateKey) ?: Date())
            }.getOrDefault("·")

            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Canvas(
                    modifier = Modifier
                        .width(14.dp)
                        .height(42.dp)
                ) {
                    drawRoundRect(
                        color = track,
                        topLeft = Offset.Zero,
                        size = size,
                        cornerRadius = CornerRadius(7.dp.toPx(), 7.dp.toPx())
                    )
                    if (ratio > 0f) {
                        val barH = (size.height * ratio).coerceAtLeast(6.dp.toPx())
                        drawRoundRect(
                            color = when {
                                s.goalMet -> MintSuccess
                                isToday -> primary
                                else -> primary.copy(alpha = 0.45f)
                            },
                            topLeft = Offset(0f, size.height - barH),
                            size = Size(size.width, barH),
                            cornerRadius = CornerRadius(7.dp.toPx(), 7.dp.toPx())
                        )
                    }
                }
                Text(
                    text = letter,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                    color = if (isToday) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun WaterLogRow(
    log: WaterLog,
    unit: VolumeUnit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val timeText = SimpleDateFormat("h:mm a", Locale.US).format(Date(log.timestampMillis))
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = drinkIcon(log.drinkType),
            contentDescription = null,
            tint = Color(log.drinkType.colorHex),
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = HydrationCalculator.formatVolume(log.amountMl, unit),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = buildString {
                append(log.drinkType.displayName)
                if (log.note.isNotBlank()) append(" · ${log.note}")
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
            maxLines = 1
        )
        Text(
            text = timeText,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        IconButton(
            onClick = onDelete,
            modifier = Modifier.size(32.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Remove",
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                modifier = Modifier.size(15.dp)
            )
        }
    }
}

@Composable
fun WeightTrendChart(
    logs: List<WeightLog>,
    weightUnit: WeightUnit,
    modifier: Modifier = Modifier
) {
    // Oldest -> newest for plotting left to right
    val ordered = logs.take(20).reversed()
    if (ordered.isEmpty()) return

    val values = ordered.map {
        if (weightUnit == WeightUnit.KG) it.weightKg.toDouble()
        else HydrationCalculator.kgToLb(it.weightKg)
    }
    val minRaw = values.minOrNull() ?: 60.0
    val maxRaw = values.maxOrNull() ?: 80.0
    val padding = ((maxRaw - minRaw) * 0.25).coerceAtLeast(1.0)
    val minVal = minRaw - padding
    val maxVal = maxRaw + padding
    val span = (maxVal - minVal).coerceAtLeast(1.0)

    val lineColor = MaterialTheme.colorScheme.primary
    val guideColor = MaterialTheme.colorScheme.outline
    val surfaceColor = MaterialTheme.colorScheme.surface

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
        ) {
            val topPad = 12.dp.toPx()
            val bottomPad = 12.dp.toPx()
            val chartH = size.height - topPad - bottomPad

            // Faint horizontal guide lines
            listOf(0f, 0.5f, 1f).forEach { frac ->
                val y = topPad + chartH * frac
                drawLine(
                    color = guideColor,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = if (frac == 0.5f) PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f) else null
                )
            }

            if (values.size == 1) {
                val pt = Offset(size.width / 2f, topPad + chartH / 2f)
                drawCircle(color = lineColor, radius = 5.dp.toPx(), center = pt)
                return@Canvas
            }

            val stepX = size.width / (values.size - 1)
            val points = values.mapIndexed { idx, v ->
                val x = idx * stepX
                val y = topPad + chartH * (1f - ((v - minVal) / span).toFloat())
                Offset(x, y)
            }

            val linePath = Path().apply {
                moveTo(points.first().x, points.first().y)
                for (i in 1 until points.size) {
                    val prev = points[i - 1]
                    val curr = points[i]
                    val cx = (prev.x + curr.x) / 2f
                    cubicTo(cx, prev.y, cx, curr.y, curr.x, curr.y)
                }
            }

            val fillPath = Path().apply {
                addPath(linePath)
                lineTo(points.last().x, size.height)
                lineTo(points.first().x, size.height)
                close()
            }

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(lineColor.copy(alpha = 0.16f), Color.Transparent),
                    startY = topPad,
                    endY = size.height
                )
            )
            drawPath(
                path = linePath,
                color = lineColor,
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            points.forEachIndexed { idx, pt ->
                val isLast = idx == points.lastIndex
                drawCircle(
                    color = surfaceColor,
                    radius = if (isLast) 5.5.dp.toPx() else 3.5.dp.toPx(),
                    center = pt
                )
                drawCircle(
                    color = lineColor,
                    radius = if (isLast) 4.dp.toPx() else 2.2.dp.toPx(),
                    center = pt
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Min ${String.format(Locale.US, "%.1f", minRaw)} ${weightUnit.label}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Max ${String.format(Locale.US, "%.1f", maxRaw)} ${weightUnit.label}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
