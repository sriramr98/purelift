package com.purelift.app.ui.history

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.purelift.app.AppContainer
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
    val dateFmt = remember { SimpleDateFormat("EEE, MMM d • HH:mm", Locale.getDefault()) }

    val prCountsByWorkout = remember(prs) {
        prs.groupingBy { it.workoutId }.eachCount()
    }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(12.dp))
        Text("History", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("${workouts.size} completed workouts", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(12.dp))

        if (workouts.isEmpty()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    "No completed workouts yet.\nFinish a session or import Hevy CSV in Settings.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 110.dp),
            ) {
                items(workouts, key = { it.workout.id }) { w ->
                    val prCount = prCountsByWorkout[w.workout.id] ?: 0
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .clickable { onOpenWorkout(w.workout.id) }
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(w.workout.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            if (w.workout.originDevice == OriginDevice.WATCH) {
                                Icon(Icons.Default.Watch, contentDescription = "Watch", tint = PureLiftColors.ElectricBlue, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                            }
                            if (prCount > 0) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(PureLiftColors.AmberDim)
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = PureLiftColors.Amber, modifier = Modifier.size(12.dp))
                                    Spacer(Modifier.width(2.dp))
                                    Text("$prCount PR", style = MaterialTheme.typography.labelSmall, color = PureLiftColors.Amber)
                                }
                            }
                        }
                        Text(
                            dateFmt.format(Date(w.workout.startedAtEpochMs)),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(UnitConverter.formatDuration(w.workout.totalDurationSeconds.toInt()), style = MaterialTheme.typography.labelMedium)
                            Text(UnitConverter.formatVolume(w.workingVolumeKg, prefs.defaultWeightUnit), style = MaterialTheme.typography.labelMedium)
                            Text("${w.workingSetsCount} sets", style = MaterialTheme.typography.labelMedium)
                            w.workout.avgHeartRateBpm?.let { hr ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Favorite, contentDescription = null, tint = PureLiftColors.DangerRed, modifier = Modifier.size(12.dp))
                                    Spacer(Modifier.width(2.dp))
                                    Text("$hr", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (w.workout.warmupCompleted) {
                                Text("Warm-up ✓", style = MaterialTheme.typography.labelSmall, color = PureLiftColors.WarmupOrange)
                            }
                            if (w.workout.cooldownCompleted) {
                                Text("Cool-down ✓", style = MaterialTheme.typography.labelSmall, color = PureLiftColors.CooldownViolet)
                            }
                            if (w.workout.healthConnectRecordId != null) {
                                Text("HC Synced", style = MaterialTheme.typography.labelSmall, color = PureLiftColors.Emerald)
                            }
                        }
                    }
                }
            }
        }
    }
}
