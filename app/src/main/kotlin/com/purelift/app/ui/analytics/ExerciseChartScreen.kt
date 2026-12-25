package com.purelift.app.ui.analytics

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.purelift.app.AppContainer
import com.purelift.app.ui.components.*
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
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background)
                    .statusBarsPadding(),
            ) {
                TopAppBar(
                    title = { Text(exercise?.name ?: "Exercise Progression", maxLines = 1) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                    windowInsets = WindowInsets(0, 0, 0, 0),
                )
                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            }
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 40.dp),
        ) {
            if (exercise != null) {
                val unit = UnitConverter.effectiveWeightUnit(exercise, prefs)
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PureLiftPillBadge(exercise.primaryMuscle.label, MaterialTheme.colorScheme.onSecondaryContainer, MaterialTheme.colorScheme.secondaryContainer)
                        PureLiftPillBadge(exercise.equipment.label, MaterialTheme.colorScheme.onSurfaceVariant, MaterialTheme.colorScheme.surfaceContainerHigh)
                        PhaseBadge(exercise.defaultPhase)
                    }
                    if (exercise.pinnedNote.isNotBlank()) {
                        Spacer(Modifier.height(10.dp))
                        PureLiftCard(
                            containerColor = PureLiftColors.AmberDim.copy(alpha = 0.6f),
                            borderColor = PureLiftColors.Amber.copy(alpha = 0.35f),
                            cornerRadius = 12.dp,
                            contentPadding = PaddingValues(12.dp),
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.PushPin, contentDescription = null, tint = PureLiftColors.Amber, modifier = Modifier.size(15.dp))
                                Text(exercise.pinnedNote, style = MaterialTheme.typography.bodySmall, color = PureLiftColors.Amber)
                            }
                        }
                    }
                }

                item {
                    PureLiftSegmentedControl(
                        options = listOf("1RM", "Heaviest", "Volume"),
                        selected = metric,
                        label = { it },
                        onSelect = { metric = it },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                item {
                    val chartPoints = series.map { p ->
                        val rawKg = when (metric) {
                            "1RM" -> p.estimated1RmKg
                            "Heaviest" -> p.heaviestWeightKg
                            else -> p.sessionVolumeKg
                        }
                        ChartPoint(
                            value = UnitConverter.weightFromKg(rawKg, unit).toFloat(),
                            label = dateFmt.format(Date(p.timestampEpochMs)),
                        )
                    }
                    PureLiftCard {
                        Text("$metric Trend (${unit.symbol})", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(10.dp))
                        if (chartPoints.isEmpty()) {
                            Text(
                                "Log completed Main sets for this exercise to populate progression charts.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            InteractiveTrendChart(
                                points = chartPoints,
                                unitSuffix = unit.symbol,
                                accentColor = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }

                item {
                    PureLiftSectionHeader(title = "Personal Records")
                }

                if (exPrs.isEmpty()) {
                    item {
                        Text(
                            "No PRs recorded yet for this exercise.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                } else {
                    items(exPrs) { pr ->
                        PureLiftCard(cornerRadius = 12.dp, contentPadding = PaddingValues(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = PureLiftColors.Amber, modifier = Modifier.size(20.dp))
                                    Column {
                                        Text(pr.prType.label, style = MaterialTheme.typography.titleSmall, color = PureLiftColors.Amber)
                                        Text(dateFmt.format(Date(pr.achievedAtEpochMs)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                Text(UnitConverter.formatWeight(pr.value, unit, true), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}
