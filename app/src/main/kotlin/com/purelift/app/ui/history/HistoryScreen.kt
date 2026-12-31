package com.purelift.app.ui.history

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.purelift.app.AppContainer
import com.purelift.app.ui.components.*
import com.purelift.app.ui.theme.PureLiftColors
import com.purelift.core.domain.UnitConverter
import com.purelift.core.model.OriginDevice
import com.purelift.core.model.UserPreferences
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(
    container: AppContainer,
    onOpenWorkout: (String) -> Unit,
) {
    val workouts by container.workoutRepo.observeCompletedWorkouts().collectAsState(initial = emptyList())
    val prs by container.analyticsRepo.observePersonalRecords().collectAsState(initial = emptyList())
    val prefs by container.prefsRepo.preferences.collectAsState(initial = UserPreferences())
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val monthFmt = remember { SimpleDateFormat("MMMM yyyy", Locale.getDefault()) }

    val prCountsByWorkout = remember(prs) {
        prs.groupingBy { it.workoutId }.eachCount()
    }
    val groupedByMonth = remember(workouts) {
        workouts.groupBy { monthFmt.format(Date(it.workout.startedAtEpochMs)).uppercase() }
    }

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        PureLiftEditorialHeader(
            kicker = "02 · TRAINING LOG",
            title = "History",
            trailingMetric = if (workouts.isNotEmpty()) "${workouts.size}" else null,
        )

        if (workouts.isEmpty()) {
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(20.dp),
                contentAlignment = Alignment.Center,
            ) {
                PureLiftEmptyState(
                    icon = Icons.Default.History,
                    title = "No completed workouts yet",
                    subtitle = "Finish a session or import your Hevy workouts.csv from Settings.",
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 140.dp),
            ) {
                groupedByMonth.forEach { (monthLabel, monthWorkouts) ->
                    item(key = "month_$monthLabel") {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            HorizontalDivider(modifier = Modifier.weight(1f), thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                            Text(
                                monthLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                            HorizontalDivider(modifier = Modifier.weight(1f), thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                    items(monthWorkouts, key = { it.workout.id }) { w ->
                        val prCount = prCountsByWorkout[w.workout.id] ?: 0
                        PureLiftCard(onClick = { onOpenWorkout(w.workout.id) }, cornerRadius = 18.dp, contentPadding = PaddingValues(18.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    w.workout.title,
                                    style = MaterialTheme.typography.titleLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                if (w.workout.originDevice == OriginDevice.WATCH) {
                                    Icon(Icons.Default.Watch, contentDescription = "Watch", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(15.dp))
                                }
                                if (prCount > 0) {
                                    PureLiftPillBadge(
                                        text = "$prCount PR",
                                        color = Color.White,
                                        containerColor = PureLiftColors.Vermilion,
                                    )
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "${UnitConverter.formatDuration(w.workout.totalDurationSeconds.toInt()).uppercase()} · ${UnitConverter.formatVolume(w.workingVolumeKg, prefs.defaultWeightUnit).uppercase()} · ${w.workingSetsCount} SETS",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (w.workout.warmupCompleted) {
                                        PureLiftPillBadge("WU ✓", MaterialTheme.colorScheme.onBackground, MaterialTheme.colorScheme.surfaceContainerHigh)
                                    }
                                    if (w.workout.cooldownCompleted) {
                                        PureLiftPillBadge("CD ✓", MaterialTheme.colorScheme.onBackground, MaterialTheme.colorScheme.surfaceContainerHigh)
                                    }
                                    if (w.workout.healthConnectRecordId != null) {
                                        PureLiftPillBadge("HC", PureLiftColors.Emerald, PureLiftColors.emeraldTint())
                                    }
                                }
                                Text(
                                    timeFmt.format(Date(w.workout.startedAtEpochMs)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
