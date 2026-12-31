package com.purelift.app.ui.analytics

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
import java.text.SimpleDateFormat
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import java.util.Date
import java.util.Locale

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
    val weeklyVolumeKg = remember(weeklyWorkouts) { weeklyWorkouts.sumOf { it.workingVolumeKg } }
    val weeklySetsTotal = remember(weeklyWorkouts) { weeklyWorkouts.sumOf { it.workingSetsCount } }

    val workoutSetsByDay = remember(workouts) {
        val zone = ZoneId.systemDefault()
        workouts.groupBy { Instant.ofEpochMilli(it.workout.startedAtEpochMs).atZone(zone).toLocalDate() }
            .mapValues { (_, list) -> list.sumOf { it.workingSetsCount } }
    }

    val volumeSeries = remember(workouts, prefs.defaultWeightUnit) {
        val fmt = SimpleDateFormat("MMM d", Locale.getDefault())
        workouts.sortedBy { it.workout.startedAtEpochMs }.takeLast(10).map { w ->
            ChartPoint(
                value = UnitConverter.weightFromKg(w.workingVolumeKg, prefs.defaultWeightUnit).toFloat(),
                label = fmt.format(Date(w.workout.startedAtEpochMs)),
            )
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        PureLiftEditorialHeader(
            kicker = "03 · INSIGHTS",
            title = "Body Heatmap",
            actions = {
                OutlinedButton(
                    onClick = onOpenExercises,
                    shape = RoundedCornerShape(999.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = Modifier.height(34.dp),
                ) {
                    Icon(Icons.AutoMirrored.Filled.ShowChart, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onBackground)
                    Spacer(Modifier.width(4.dp))
                    Text("Charts", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
                }
            },
        )

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 140.dp),
        ) {
            // Iconic Side-by-Side Front & Back Swiss Anatomical Engraving Heatmap
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    DualMuscleHeatmapCanvas(
                        summaries = muscleSummaries,
                        selectedMuscle = selectedMuscle,
                        onSelectMuscle = { selectedMuscle = it },
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("FRONT", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                        Text("BACK", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                    }

                    val chosen = muscleSummaries.firstOrNull { it.muscle == selectedMuscle }
                    if (chosen != null) {
                        PureLiftCard(cornerRadius = 16.dp, contentPadding = PaddingValues(14.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(chosen.muscle.label, style = MaterialTheme.typography.titleMedium)
                                PureLiftPillBadge(
                                    text = "${String.format("%.1f", chosen.effectiveSets)} / ${chosen.targetMin.toInt()}–${chosen.targetMax.toInt()}",
                                    color = if (chosen.status == TargetStatus.UNDER) MaterialTheme.colorScheme.onSurfaceVariant else PureLiftColors.Vermilion,
                                    containerColor = if (chosen.status == TargetStatus.UNDER) MaterialTheme.colorScheme.surfaceContainerHigh else PureLiftColors.vermilionTint(),
                                )
                            }
                            if (chosen.primaryExercises.isNotEmpty()) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    chosen.primaryExercises.take(3).joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    } else {
                        Text(
                            "TAP ANY MUSCLE TO INSPECT 7-DAY LOAD",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            // Crisp Monochrome Swiss 7x4 Consistency Grid (solid ink active vs hollow white outlined rest)
            item {
                val today = LocalDate.now()
                val startOfCurrentWeek = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                val gridStart = startOfCurrentWeek.minusWeeks(3)
                val gridDays = (0 until 28).map { gridStart.plusDays(it.toLong()) }
                val activeCount = gridDays.count { (workoutSetsByDay[it] ?: 0) > 0 }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("CONSISTENCY · 28 DAYS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
                        Text("$activeCount / 28 ACTIVE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onBackground, fontWeight = FontWeight.Bold)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("M", "T", "W", "T", "F", "S", "S").forEach { d ->
                            Text(d, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        gridDays.chunked(7).forEach { week ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                week.forEach { day ->
                                    val setsCount = workoutSetsByDay[day] ?: 0
                                    val isToday = day == today
                                    val isFuture = day.isAfter(today)
                                    val bg = when {
                                        setsCount > 0 -> MaterialTheme.colorScheme.onBackground
                                        isFuture -> Color.Transparent
                                        else -> MaterialTheme.colorScheme.surfaceContainer
                                    }
                                    val borderCol = when {
                                        isToday -> PureLiftColors.Vermilion
                                        isFuture -> MaterialTheme.colorScheme.outlineVariant
                                        else -> MaterialTheme.colorScheme.onBackground.copy(alpha = 0.72f)
                                    }
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(22.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(bg)
                                            .border(if (isToday) 1.6.dp else 1.dp, borderCol, RoundedCornerShape(4.dp)),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Minimalist Volume Progression Spline + Bottom Summary Row
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(Modifier.height(4.dp))
                    val deltaText = if (volumeSeries.size >= 2 && volumeSeries.first().value > 0f) {
                        val pct = ((volumeSeries.last().value - volumeSeries.first().value) / volumeSeries.first().value) * 100f
                        String.format("%+.1f%%", pct)
                    } else "—"
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("VOLUME PROGRESSION", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
                        Text(deltaText, style = MaterialTheme.typography.labelMedium, color = PureLiftColors.Vermilion, fontWeight = FontWeight.Bold)
                    }
                    if (volumeSeries.size >= 2) {
                        InteractiveTrendChart(
                            points = volumeSeries,
                            unitSuffix = prefs.defaultWeightUnit.symbol,
                            accentColor = MaterialTheme.colorScheme.onBackground,
                            chartHeight = 112.dp,
                            showYAxis = false,
                            showFill = false,
                        )
                    } else {
                        Text("Complete 2+ workouts to plot your progression spline.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Total Sets: $weeklySetsTotal", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onBackground)
                        Text("7d Volume: ${UnitConverter.formatVolume(weeklyVolumeKg, prefs.defaultWeightUnit)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onBackground, fontWeight = FontWeight.Bold)
                    }
                    Text("ALL-TIME PRS: ${prs.size}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            // Warm-up & Cool-down Adherence Card
            item {
                PureLiftCard {
                    Text("MOBILITY ADHERENCE · 7D", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(12.dp))
                    AdherenceBarRow("Warm-up", mobilitySummary.warmupCompletionRate, "${mobilitySummary.weeklyWarmupMinutes}m/wk", PureLiftColors.Vermilion)
                    Spacer(Modifier.height(12.dp))
                    AdherenceBarRow("Cool-down", mobilitySummary.cooldownCompletionRate, "${mobilitySummary.weeklyCooldownMinutes}m/wk", MaterialTheme.colorScheme.onBackground)
                }
            }

            item {
                PureLiftSectionHeader(title = "Weekly Sets per Muscle", subtitle = "Main sets only · Tap to edit target")
            }

            items(muscleSummaries, key = { it.muscle.name }) { s ->
                val barColor = when (s.status) {
                    TargetStatus.UNDER -> MaterialTheme.colorScheme.onBackground
                    TargetStatus.IN_TARGET -> PureLiftColors.Vermilion
                    TargetStatus.OVER -> PureLiftColors.Vermilion
                }
                val scaleMax = (s.targetMax * 1.25f).coerceAtLeast(s.effectiveSets).coerceAtLeast(1f)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { editingTarget = MuscleWeeklyTarget(s.muscle, s.targetMin, s.targetMax) },
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(s.muscle.label, style = MaterialTheme.typography.titleSmall)
                        Text(
                            "${String.format("%.1f", s.effectiveSets)} / ${s.targetMin.toInt()}–${s.targetMax.toInt()}",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (s.status == TargetStatus.UNDER) MaterialTheme.colorScheme.onSurfaceVariant else PureLiftColors.Vermilion,
                        )
                    }
                    PureLiftProgressBar(
                        progress = (s.effectiveSets / scaleMax).coerceIn(0f, 1f),
                        color = barColor,
                        minMarkerFraction = s.targetMin / scaleMax,
                        maxMarkerFraction = s.targetMax / scaleMax,
                        height = 5.dp,
                    )
                    Spacer(Modifier.height(8.dp))
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )
                }
            }
        }
    }

    editingTarget?.let { t ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var minSets by remember(t.muscle) { mutableIntStateOf(t.minSetsPerWeek.toInt().coerceAtLeast(1)) }
        var maxSets by remember(t.muscle) { mutableIntStateOf(t.maxSetsPerWeek.toInt().coerceAtLeast(minSets)) }
        ModalBottomSheet(onDismissRequest = { editingTarget = null }, sheetState = sheetState, containerColor = MaterialTheme.colorScheme.background) {
            Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("Weekly Target — ${t.muscle.label}", style = MaterialTheme.typography.headlineSmall)
                TargetStepperRow("Min sets / week", minSets, { minSets = (minSets - 1).coerceAtLeast(1) }, { minSets += 1; if (maxSets < minSets) maxSets = minSets })
                TargetStepperRow("Max sets / week", maxSets, { maxSets = (maxSets - 1).coerceAtLeast(minSets) }, { maxSets = (maxSets + 1).coerceAtMost(40) })
                Button(
                    onClick = {
                        scope.launch { container.analyticsRepo.updateMuscleTarget(MuscleWeeklyTarget(t.muscle, minSets.toFloat(), maxSets.toFloat())) }
                        editingTarget = null
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondaryContainer, contentColor = MaterialTheme.colorScheme.onSecondaryContainer),
                ) { Text("Save Target", fontWeight = FontWeight.Bold) }
            }
        }
    }
}

@Composable
private fun AdherenceBarRow(label: String, rate: Float, minutes: String, color: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.titleSmall)
            Text("${(rate * 100).toInt()}% · $minutes", style = MaterialTheme.typography.labelMedium, color = color)
        }
        PureLiftProgressBar(progress = rate, color = color, height = 5.dp)
    }
}

@Composable
private fun TargetStepperRow(label: String, value: Int, onDec: () -> Unit, onInc: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PureLiftIconCircleButton(Icons.Default.Remove, "Decrease", size = 36.dp, onClick = onDec)
            Text("$value", style = MaterialTheme.typography.titleMedium, modifier = Modifier.width(30.dp), textAlign = TextAlign.Center)
            PureLiftIconCircleButton(Icons.Default.Add, "Increase", size = 36.dp, onClick = onInc)
        }
    }
}
