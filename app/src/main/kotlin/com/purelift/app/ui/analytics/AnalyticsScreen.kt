package com.purelift.app.ui.analytics

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.purelift.app.AppContainer
import com.purelift.app.ui.components.*
import com.purelift.app.ui.theme.PureLiftColors
import com.purelift.core.domain.MuscleVolumeCalculator
import com.purelift.core.domain.UnitConverter
import com.purelift.core.model.MuscleGroup
import com.purelift.core.model.MuscleWeeklyTarget
import com.purelift.core.model.TargetStatus
import com.purelift.core.model.UserPreferences
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnalyticsScreen(
    container: AppContainer,
    onOpenExerciseChart: (String) -> Unit,
    onOpenExercises: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val workouts by container.workoutRepo.observeCompletedWorkouts().collectAsState(initial = emptyList())
    val targets by container.analyticsRepo.observeMuscleTargets().collectAsState(initial = emptyList())
    val prs by container.analyticsRepo.observePersonalRecords().collectAsState(initial = emptyList())
    val prefs by container.prefsRepo.preferences.collectAsState(initial = UserPreferences())

    var showFront by remember { mutableStateOf(true) }
    var selectedMuscle by remember { mutableStateOf<MuscleGroup?>(null) }
    var editingTarget by remember { mutableStateOf<MuscleWeeklyTarget?>(null) }

    val nowMs = System.currentTimeMillis()
    val weekAgoMs = nowMs - 7L * 24 * 60 * 60 * 1000
    val weeklyWorkouts = remember(workouts) { workouts.filter { it.workout.startedAtEpochMs >= weekAgoMs } }
    val muscleSummaries = remember(weeklyWorkouts, targets) {
        MuscleVolumeCalculator.calculateWeeklyMuscleVolume(weeklyWorkouts, targets)
    }
    val mobilitySummary = remember(workouts) {
        MuscleVolumeCalculator.calculateMobilityAnalytics(workouts, nowMs)
    }

    val workoutSetsByDay = remember(workouts) {
        val zone = ZoneId.systemDefault()
        workouts.groupBy { Instant.ofEpochMilli(it.workout.startedAtEpochMs).atZone(zone).toLocalDate() }
            .mapValues { (_, list) -> list.sumOf { it.workingSetsCount } }
    }

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        PureLiftScreenHeader(
            title = "Analytics",
            subtitle = "Rolling 7-day load & consistency",
            actions = {
                FilledTonalButton(
                    onClick = onOpenExercises,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = Modifier.height(38.dp),
                ) {
                    Icon(Icons.AutoMirrored.Filled.ShowChart, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Charts", style = MaterialTheme.typography.labelLarge)
                }
            },
        )

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 120.dp),
        ) {
            // Weekly Overview KPIs
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiCard("This Week", "${weeklyWorkouts.size}/${prefs.weeklyWorkoutGoal}", MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                    KpiCard(
                        "7d Volume",
                        UnitConverter.formatVolume(weeklyWorkouts.sumOf { it.workingVolumeKg }, prefs.defaultWeightUnit),
                        PureLiftColors.Emerald,
                        Modifier.weight(1f),
                    )
                    KpiCard("All PRs", "${prs.size}", PureLiftColors.Amber, Modifier.weight(1f))
                }
            }

            // Warm-up & Cool-down Adherence Rings
            item {
                PureLiftCard {
                    Text("Warm-up & Cool-down Adherence", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        AdherenceRing(
                            label = "Warm-up",
                            sublabel = "${mobilitySummary.weeklyWarmupMinutes}m / wk",
                            percent = mobilitySummary.warmupCompletionRate,
                            accent = PureLiftColors.WarmupOrange,
                        )
                        AdherenceRing(
                            label = "Cool-down",
                            sublabel = "${mobilitySummary.weeklyCooldownMinutes}m / wk",
                            percent = mobilitySummary.cooldownCompletionRate,
                            accent = PureLiftColors.CooldownViolet,
                        )
                    }
                }
            }

            // Interactive Sculpted Muscle Heatmap Card
            item {
                PureLiftCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Muscle Heatmap", style = MaterialTheme.typography.titleMedium)
                            Text("Past 7 days · Tap to inspect", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        PureLiftSegmentedControl(
                            options = listOf(true, false),
                            selected = showFront,
                            label = { if (it) "Front" else "Back" },
                            onSelect = { showFront = it },
                            modifier = Modifier.width(136.dp),
                            height = 34.dp,
                        )
                    }

                    Spacer(Modifier.height(12.dp))

                    MuscleHeatmapCanvas(
                        isFront = showFront,
                        summaries = muscleSummaries,
                        selectedMuscle = selectedMuscle,
                        onSelectMuscle = { selectedMuscle = it },
                    )

                    Spacer(Modifier.height(10.dp))

                    // Heat scale legend
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LegendSwatch(MaterialTheme.colorScheme.surfaceContainerHighest, "0")
                        Spacer(Modifier.width(14.dp))
                        LegendSwatch(PureLiftColors.ElectricBlue, "Building")
                        Spacer(Modifier.width(14.dp))
                        LegendSwatch(PureLiftColors.Emerald, "In Zone")
                        Spacer(Modifier.width(14.dp))
                        LegendSwatch(PureLiftColors.Amber, "High")
                    }

                    val chosen = muscleSummaries.firstOrNull { it.muscle == selectedMuscle }
                    if (chosen != null) {
                        Spacer(Modifier.height(12.dp))
                        val statusColor = when (chosen.status) {
                            TargetStatus.UNDER -> MaterialTheme.colorScheme.primary
                            TargetStatus.IN_TARGET -> PureLiftColors.Emerald
                            TargetStatus.OVER -> PureLiftColors.Amber
                        }
                        val statusBg = when (chosen.status) {
                            TargetStatus.UNDER -> PureLiftColors.ElectricBlueDim
                            TargetStatus.IN_TARGET -> PureLiftColors.EmeraldDim
                            TargetStatus.OVER -> PureLiftColors.AmberDim
                        }
                        val statusLabel = when (chosen.status) {
                            TargetStatus.UNDER -> "Under"
                            TargetStatus.IN_TARGET -> "In Zone"
                            TargetStatus.OVER -> "High"
                        }
                        PureLiftCard(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            cornerRadius = 12.dp,
                            contentPadding = PaddingValues(12.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(chosen.muscle.label, style = MaterialTheme.typography.titleSmall)
                                PureLiftPillBadge(statusLabel, statusColor, statusBg)
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "${String.format("%.1f", chosen.effectiveSets)} effective sets  ·  Target ${chosen.targetMin.toInt()}–${chosen.targetMax.toInt()}/wk",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (chosen.primaryExercises.isNotEmpty()) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    chosen.primaryExercises.take(3).joinToString(" · "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            // Fixed 7x4 Calendar Consistency Heatmap (Monday -> Sunday)
            item {
                val today = LocalDate.now()
                val startOfCurrentWeek = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                val gridStart = startOfCurrentWeek.minusWeeks(3)
                val gridDays = (0 until 28).map { gridStart.plusDays(it.toLong()) }
                val activeCount = gridDays.count { (workoutSetsByDay[it] ?: 0) > 0 }

                PureLiftCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Consistency · Last 4 Weeks", style = MaterialTheme.typography.titleMedium)
                        PureLiftPillBadge(
                            "$activeCount days",
                            if (activeCount > 0) PureLiftColors.Emerald else MaterialTheme.colorScheme.onSurfaceVariant,
                            if (activeCount > 0) PureLiftColors.EmeraldDim else MaterialTheme.colorScheme.surfaceContainerHigh,
                        )
                    }
                    Spacer(Modifier.height(12.dp))

                    // Weekday headers
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listOf("M", "T", "W", "T", "F", "S", "S").forEach { d ->
                            Text(
                                d,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))

                    // 4 rows x 7 square day cells
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        gridDays.chunked(7).forEach { week ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                week.forEach { day ->
                                    val setsCount = workoutSetsByDay[day] ?: 0
                                    val isFuture = day.isAfter(today)
                                    val isToday = day == today
                                    val cellBg = when {
                                        isFuture -> MaterialTheme.colorScheme.surfaceContainerLow
                                        setsCount >= 16 -> PureLiftColors.Emerald
                                        setsCount > 0 -> PureLiftColors.Emerald.copy(alpha = 0.55f)
                                        else -> MaterialTheme.colorScheme.surfaceContainerHigh
                                    }
                                    val cellText = when {
                                        setsCount >= 16 -> Color.Black
                                        setsCount > 0 -> Color.White
                                        isFuture -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(1f)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(cellBg)
                                            .then(
                                                if (isToday) Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(8.dp))
                                                else Modifier,
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = "${day.dayOfMonth}",
                                            fontSize = 11.sp,
                                            fontWeight = if (isToday || setsCount > 0) FontWeight.Bold else FontWeight.Medium,
                                            color = cellText,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Spacer(Modifier.height(4.dp))
                PureLiftSectionHeader(
                    title = "Weekly Sets per Muscle",
                    subtitle = "Main sets only · Primary = 1.0, Secondary = 0.5 · Tap to edit",
                )
            }

            items(muscleSummaries, key = { it.muscle.name }) { s ->
                val barColor = when (s.status) {
                    TargetStatus.UNDER -> MaterialTheme.colorScheme.primary
                    TargetStatus.IN_TARGET -> PureLiftColors.Emerald
                    TargetStatus.OVER -> PureLiftColors.Amber
                }
                val statusLabel = when (s.status) {
                    TargetStatus.UNDER -> "Under"
                    TargetStatus.IN_TARGET -> "In Zone"
                    TargetStatus.OVER -> "High"
                }
                val scaleMax = (s.targetMax * 1.25f).coerceAtLeast(s.effectiveSets).coerceAtLeast(1f)

                PureLiftCard(
                    onClick = { editingTarget = MuscleWeeklyTarget(s.muscle, s.targetMin, s.targetMax) },
                    cornerRadius = 12.dp,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(s.muscle.label, style = MaterialTheme.typography.titleSmall)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                "${String.format("%.1f", s.effectiveSets)} / ${s.targetMin.toInt()}–${s.targetMax.toInt()}",
                                style = MaterialTheme.typography.labelMedium,
                                color = barColor,
                            )
                            Text(
                                statusLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    PureLiftProgressBar(
                        progress = (s.effectiveSets / scaleMax).coerceIn(0f, 1f),
                        color = barColor,
                        minMarkerFraction = s.targetMin / scaleMax,
                        maxMarkerFraction = s.targetMax / scaleMax,
                        height = 7.dp,
                    )
                }
            }
        }
    }

    editingTarget?.let { t ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var minSets by remember(t.muscle) { mutableIntStateOf(t.minSetsPerWeek.toInt().coerceAtLeast(1)) }
        var maxSets by remember(t.muscle) { mutableIntStateOf(t.maxSetsPerWeek.toInt().coerceAtLeast(minSets)) }
        ModalBottomSheet(
            onDismissRequest = { editingTarget = null },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text("Weekly Target — ${t.muscle.label}", style = MaterialTheme.typography.titleLarge)
                TargetStepperRow("Minimum sets / week", minSets, onDecrement = {
                    minSets = (minSets - 1).coerceAtLeast(1)
                }, onIncrement = {
                    minSets += 1
                    if (maxSets < minSets) maxSets = minSets
                })
                TargetStepperRow("Maximum sets / week", maxSets, onDecrement = {
                    maxSets = (maxSets - 1).coerceAtLeast(minSets)
                }, onIncrement = {
                    maxSets = (maxSets + 1).coerceAtMost(40)
                })
                Button(
                    onClick = {
                        scope.launch {
                            container.analyticsRepo.updateMuscleTarget(
                                MuscleWeeklyTarget(t.muscle, minSets.toFloat(), maxSets.toFloat()),
                            )
                        }
                        editingTarget = null
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                ) { Text("Save Target", fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}

@Composable
private fun TargetStepperRow(
    label: String,
    value: Int,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            PureLiftIconCircleButton(Icons.Default.Remove, "Decrease", onClick = onDecrement, size = 38.dp)
            Text(
                "$value",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.width(32.dp),
                textAlign = TextAlign.Center,
            )
            PureLiftIconCircleButton(Icons.Default.Add, "Increase", onClick = onIncrement, size = 38.dp)
        }
    }
}

@Composable
private fun KpiCard(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    PureLiftCard(
        modifier = modifier,
        cornerRadius = 14.dp,
        contentPadding = PaddingValues(12.dp),
    ) {
        Text(
            value,
            color = accent,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
private fun AdherenceRing(label: String, sublabel: String, percent: Float, accent: Color) {
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(modifier = Modifier.size(84.dp), contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.fillMaxSize().padding(4.dp)) {
                val stroke = 8.dp.toPx()
                drawArc(track, -90f, 360f, false, style = Stroke(stroke, cap = StrokeCap.Round))
                if (percent > 0f) {
                    drawArc(accent, -90f, 360f * percent.coerceIn(0f, 1f), false, style = Stroke(stroke, cap = StrokeCap.Round))
                }
            }
            Text(
                "${(percent * 100).toInt()}%",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = accent,
            )
        }
        Text(label, style = MaterialTheme.typography.labelLarge)
        Text(sublabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun LegendSwatch(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(color))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
