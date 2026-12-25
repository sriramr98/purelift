package com.purelift.app.ui.history

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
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
    val dateFmt = remember { SimpleDateFormat("EEE, MMM d · HH:mm", Locale.getDefault()) }
    val monthFmt = remember { SimpleDateFormat("MMMM yyyy", Locale.getDefault()) }

    val prCountsByWorkout = remember(prs) {
        prs.groupingBy { it.workoutId }.eachCount()
    }

    val groupedByMonth = remember(workouts) {
        workouts.groupBy { monthFmt.format(Date(it.workout.startedAtEpochMs)) }
    }

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        PureLiftScreenHeader(
            title = "History",
            subtitle = if (workouts.isEmpty()) "Your completed training log" else "${workouts.size} completed sessions",
        )

        if (workouts.isEmpty()) {
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                PureLiftEmptyState(
                    icon = Icons.Default.History,
                    title = "No completed workouts yet",
                    subtitle = "Finish a session on your phone or watch, or import your Hevy workouts.csv from Settings.",
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 120.dp),
            ) {
                groupedByMonth.forEach { (monthLabel, monthWorkouts) ->
                    item(key = "month_$monthLabel") {
                        Spacer(Modifier.height(4.dp))
                        PureLiftSectionHeader(
                            title = monthLabel,
                            trailing = {
                                PureLiftPillBadge(
                                    text = "${monthWorkouts.size}",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                )
                            },
                        )
                    }
                    items(monthWorkouts, key = { it.workout.id }) { w ->
                        val prCount = prCountsByWorkout[w.workout.id] ?: 0
                        val exercisePreview = w.mainExercises.take(3).joinToString(" · ") { it.exercise.name }
                            .ifBlank { w.exercises.take(3).joinToString(" · ") { it.exercise.name } }

                        PureLiftCard(onClick = { onOpenWorkout(w.workout.id) }, contentPadding = PaddingValues(15.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        w.workout.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        dateFmt.format(Date(w.workout.startedAtEpochMs)),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (w.workout.originDevice == OriginDevice.WATCH) {
                                    Icon(
                                        Icons.Default.Watch,
                                        contentDescription = "Logged on Watch",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                                if (prCount > 0) {
                                    PureLiftPillBadge(
                                        text = "$prCount PR",
                                        color = PureLiftColors.Amber,
                                        containerColor = PureLiftColors.AmberDim,
                                        icon = Icons.Default.EmojiEvents,
                                    )
                                }
                            }

                            Spacer(Modifier.height(10.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                MiniStatCol("Time", UnitConverter.formatDuration(w.workout.totalDurationSeconds.toInt()))
                                MiniStatCol("Volume", UnitConverter.formatVolume(w.workingVolumeKg, prefs.defaultWeightUnit))
                                MiniStatCol("Sets", "${w.workingSetsCount}")
                                w.workout.avgHeartRateBpm?.let { hr ->
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Icon(Icons.Default.Favorite, contentDescription = null, tint = PureLiftColors.DangerRed, modifier = Modifier.size(13.dp))
                                        Text("$hr", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }

                            if (exercisePreview.isNotBlank()) {
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    exercisePreview,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            if (w.workout.warmupCompleted || w.workout.cooldownCompleted || w.workout.healthConnectRecordId != null) {
                                Spacer(Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (w.workout.warmupCompleted) {
                                        PureLiftPillBadge("WU ✓", PureLiftColors.WarmupOrange, PureLiftColors.WarmupOrangeDim)
                                    }
                                    if (w.workout.cooldownCompleted) {
                                        PureLiftPillBadge("CD ✓", PureLiftColors.CooldownViolet, PureLiftColors.CooldownVioletDim)
                                    }
                                    if (w.workout.healthConnectRecordId != null) {
                                        PureLiftPillBadge("HC Synced", PureLiftColors.Emerald, PureLiftColors.EmeraldDim)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniStatCol(label: String, value: String) {
    Column {
        Text(value, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
