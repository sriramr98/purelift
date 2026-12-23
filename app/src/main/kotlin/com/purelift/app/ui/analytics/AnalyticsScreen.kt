package com.purelift.app.ui.analytics

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.purelift.app.AppContainer
import com.purelift.app.ui.theme.PureLiftColors
import com.purelift.core.domain.MuscleVolumeCalculator
import com.purelift.core.domain.UnitConverter
import com.purelift.core.model.MuscleGroup
import com.purelift.core.model.MuscleWeeklyTarget
import com.purelift.core.model.TargetStatus
import com.purelift.core.model.UserPreferences
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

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

    val workoutDaysSet = remember(workouts) {
        val zone = ZoneId.systemDefault()
        workouts.map { Instant.ofEpochMilli(it.workout.startedAtEpochMs).atZone(zone).toLocalDate() }.toSet()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 110.dp),
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Analytics", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                TextButton(onClick = onOpenExercises) { Text("Exercise Charts") }
            }
        }

        // Weekly Overview KPIs
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                KpiCard("This Week", "${weeklyWorkouts.size} / ${prefs.weeklyWorkoutGoal}", PureLiftColors.ElectricBlue, Modifier.weight(1f))
                KpiCard(
                    "Volume (7d)",
                    UnitConverter.formatVolume(weeklyWorkouts.sumOf { it.workingVolumeKg }, prefs.defaultWeightUnit),
                    PureLiftColors.Emerald,
                    Modifier.weight(1f),
                )
                KpiCard("All-Time PRs", "${prs.size}", PureLiftColors.Amber, Modifier.weight(1f))
            }
        }

        // Warm-up & Cool-down Mobility Analytics Card (separate from lifting PRs/sets)
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Warm-up & Cool-down Adherence", style = MaterialTheme.typography.titleMedium)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text(
                            "${(mobilitySummary.warmupCompletionRate * 100).toInt()}%",
                            style = MaterialTheme.typography.titleLarge,
                            color = PureLiftColors.WarmupOrange,
                        )
                        Text("Warm-up • ${mobilitySummary.weeklyWarmupMinutes}m/wk", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            "${(mobilitySummary.cooldownCompletionRate * 100).toInt()}%",
                            style = MaterialTheme.typography.titleLarge,
                            color = PureLiftColors.CooldownViolet,
                        )
                        Text("Cool-down • ${mobilitySummary.weeklyCooldownMinutes}m/wk", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        // Interactive Anatomical Muscle Heatmap
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Muscle Heatmap (7d)", style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = showFront, onClick = { showFront = true }, label = { Text("Front") })
                        FilterChip(selected = !showFront, onClick = { showFront = false }, label = { Text("Back") })
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    MuscleHeatmapCanvas(
                        isFront = showFront,
                        summaries = muscleSummaries,
                        selectedMuscle = selectedMuscle,
                        onSelectMuscle = { selectedMuscle = it },
                        modifier = Modifier.weight(1f),
                    )
                    Column(modifier = Modifier.width(120.dp), verticalArrangement = Arrangement.Center) {
                        val chosen = muscleSummaries.firstOrNull { it.muscle == selectedMuscle }
                        if (chosen != null) {
                            Text(chosen.muscle.label, fontWeight = FontWeight.Bold, color = PureLiftColors.ElectricBlue)
                            Text("${chosen.effectiveSets} sets", style = MaterialTheme.typography.titleMedium)
                            Text("Target ${chosen.targetMin.toInt()}–${chosen.targetMax.toInt()}/wk", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(6.dp))
                            chosen.primaryExercises.take(3).forEach {
                                Text("• $it", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                            }
                        } else {
                            Text("Tap any muscle region to inspect weekly working sets.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        // 28-day Consistency Grid
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Consistency (Last 28 Days)", style = MaterialTheme.typography.titleMedium)
                val today = LocalDate.now()
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (col in 3 downTo 0) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f)) {
                            for (row in 0..6) {
                                val day = today.minusDays((col * 7 + (6 - row)).toLong())
                                val active = day in workoutDaysSet
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(16.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(if (active) PureLiftColors.Emerald else Color(0xFF1D2430)),
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            Text("Weekly Sets per Muscle (Main Only)", style = MaterialTheme.typography.titleMedium)
            Text("Primary = 1.0 · Secondary = 0.5 · Tap to edit target range", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        items(muscleSummaries, key = { it.muscle.name }) { s ->
            val barColor = when (s.status) {
                TargetStatus.UNDER -> PureLiftColors.ElectricBlue
                TargetStatus.IN_TARGET -> PureLiftColors.Emerald
                TargetStatus.OVER -> PureLiftColors.Amber
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .clickable {
                        editingTarget = MuscleWeeklyTarget(s.muscle, s.targetMin, s.targetMax)
                    }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(s.muscle.label, style = MaterialTheme.typography.titleSmall)
                    Text(
                        "${String.format("%.1f", s.effectiveSets)} / ${s.targetMin.toInt()}–${s.targetMax.toInt()}",
                        style = MaterialTheme.typography.labelMedium,
                        color = barColor,
                    )
                }
                LinearProgressIndicator(
                    progress = { (s.effectiveSets / s.targetMax.coerceAtLeast(1f)).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                    color = barColor,
                    trackColor = Color(0xFF1D2430),
                )
            }
        }
    }

    editingTarget?.let { t ->
        var minStr by remember { mutableStateOf(t.minSetsPerWeek.toInt().toString()) }
        var maxStr by remember { mutableStateOf(t.maxSetsPerWeek.toInt().toString()) }
        AlertDialog(
            onDismissRequest = { editingTarget = null },
            title = { Text("Weekly Target — ${t.muscle.label}") },
            text = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = minStr, onValueChange = { minStr = it.filter(Char::isDigit) }, label = { Text("Min sets") }, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = maxStr, onValueChange = { maxStr = it.filter(Char::isDigit) }, label = { Text("Max sets") }, modifier = Modifier.weight(1f))
                }
            },
            confirmButton = {
                Button(onClick = {
                    val minV = (minStr.toFloatOrNull() ?: 8f).coerceAtLeast(1f)
                    val maxV = (maxStr.toFloatOrNull() ?: 16f).coerceAtLeast(minV)
                    scope.launch { container.analyticsRepo.updateMuscleTarget(MuscleWeeklyTarget(t.muscle, minV, maxV)) }
                    editingTarget = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editingTarget = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun KpiCard(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(12.dp),
    ) {
        Text(value, color = accent, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
