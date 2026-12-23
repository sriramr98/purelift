package com.purelift.app.ui.analytics

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.purelift.app.AppContainer
import com.purelift.app.ui.theme.PureLiftColors
import com.purelift.core.domain.PrCalculator
import com.purelift.core.domain.UnitConverter
import com.purelift.core.model.UserPreferences
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExerciseChartScreen(
    container: AppContainer,
    exerciseId: String,
    onBack: () -> Unit,
) {
    val workouts by container.workoutRepo.observeCompletedWorkouts().collectAsState(initial = emptyList())
    val allExercises by container.exerciseRepo.observeAll().collectAsState(initial = emptyList())
    val prs by container.analyticsRepo.observePersonalRecords().collectAsState(initial = emptyList())
    val prefs by container.prefsRepo.preferences.collectAsState(initial = UserPreferences())
    val exercise = allExercises.firstOrNull { it.id == exerciseId }
    val series = remember(workouts, exerciseId) { PrCalculator.buildExerciseProgressSeries(exerciseId, workouts) }
    val exPrs = remember(prs, exerciseId) { prs.filter { it.exerciseId == exerciseId } }
    val dateFmt = remember { SimpleDateFormat("MMM d", Locale.getDefault()) }

    var metric by remember { mutableStateOf("1RM") }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(exercise?.name ?: "Exercise Progression") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = "Back") } },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 32.dp),
        ) {
            if (exercise != null) {
                val unit = UnitConverter.effectiveWeightUnit(exercise, prefs)
                item {
                    Text(
                        "${exercise.primaryMuscle.label} • ${exercise.equipment.label}" +
                            if (exercise.pinnedNote.isNotBlank()) "\n📌 ${exercise.pinnedNote}" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("1RM", "Heaviest", "Volume").forEach { m ->
                            FilterChip(selected = metric == m, onClick = { metric = m }, label = { Text(m) })
                        }
                    }
                }
                item {
                    val values = series.map { p ->
                        val rawKg = when (metric) {
                            "1RM" -> p.estimated1RmKg
                            "Heaviest" -> p.heaviestWeightKg
                            else -> p.sessionVolumeKg
                        }
                        UnitConverter.weightFromKg(rawKg, unit).toFloat()
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("$metric Trend (${unit.symbol})", style = MaterialTheme.typography.titleMedium)
                        if (values.isEmpty()) {
                            Text("Log completed Main sets for this exercise to populate progression charts.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            TrendLineChart(values = values, modifier = Modifier.fillMaxWidth().height(190.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(dateFmt.format(Date(series.first().timestampEpochMs)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    "Latest: ${String.format("%.1f", values.last())} ${unit.symbol}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = PureLiftColors.ElectricBlue,
                                )
                                Text(dateFmt.format(Date(series.last().timestampEpochMs)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }

                item { Text("Personal Records", style = MaterialTheme.typography.titleMedium) }
                if (exPrs.isEmpty()) {
                    item { Text("No PRs recorded yet.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
                } else {
                    items(exPrs) { pr ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text(pr.prType.label, fontWeight = FontWeight.SemiBold, color = PureLiftColors.Amber)
                                Text(dateFmt.format(Date(pr.achievedAtEpochMs)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(UnitConverter.formatWeight(pr.value, unit, true), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TrendLineChart(values: List<Float>, modifier: Modifier = Modifier) {
    val lineColor = PureLiftColors.ElectricBlue
    Canvas(modifier = modifier) {
        if (values.isEmpty()) return@Canvas
        val minV = (values.minOrNull() ?: 0f) * 0.92f
        val maxV = maxOf((values.maxOrNull() ?: 1f) * 1.05f, minV + 1f)
        val stepX = if (values.size == 1) size.width else size.width / (values.size - 1)

        val path = Path()
        values.forEachIndexed { idx, v ->
            val x = if (values.size == 1) size.width / 2f else idx * stepX
            val y = size.height - ((v - minV) / (maxV - minV)) * size.height
            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
            drawCircle(color = lineColor, radius = 5f, center = Offset(x, y))
        }
        if (values.size > 1) {
            drawPath(path = path, color = lineColor, style = Stroke(width = 4f, cap = StrokeCap.Round))
        }
    }
}
