package com.purelift.app.ui.workout

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.purelift.app.AppContainer
import com.purelift.app.ui.theme.PureLiftColors
import com.purelift.core.model.RoutineFolder
import com.purelift.core.model.RoutineWithDetails
import com.purelift.core.model.UserPreferences
import com.purelift.core.model.WorkoutPhase
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutHubScreen(
    container: AppContainer,
    onOpenActiveWorkout: () -> Unit,
    onEditRoutine: (String?) -> Unit,
    onOpenExercises: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val folders by container.routineRepo.observeFolders().collectAsState(initial = emptyList())
    val routines by container.routineRepo.observeRoutines().collectAsState(initial = emptyList())
    val mobilityPresets by container.routineRepo.observeMobilityPresets().collectAsState(initial = emptyList())
    val exercises by container.exerciseRepo.observeAll().collectAsState(initial = emptyList())
    val prefs by container.prefsRepo.preferences.collectAsState(initial = UserPreferences())
    val connectedWatch by container.wearSync.connectedWatchName.collectAsState()

    var showNewFolderDialog by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var showPresetsSheet by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text("PureLift", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(
                    connectedWatch?.let { "Watch Ultra connected: $it" } ?: "Offline-first • S25 Ultra",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (connectedWatch != null) PureLiftColors.Emerald else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButton(onClick = { showPresetsSheet = true }) {
                    Icon(Icons.Default.SelfImprovement, contentDescription = "Mobility Presets", tint = PureLiftColors.WarmupOrange)
                }
                IconButton(onClick = onOpenExercises) {
                    Icon(Icons.Default.MenuBook, contentDescription = "Exercise Library")
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        Button(
            onClick = {
                scope.launch {
                    container.workoutRepo.startEmptyWorkout()
                    onOpenActiveWorkout()
                }
            },
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(14.dp),
        ) {
            Icon(Icons.Default.Add, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Start Empty Workout", fontWeight = FontWeight.Bold)
        }

        Spacer(Modifier.height(18.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("Routines", style = MaterialTheme.typography.titleLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { showNewFolderDialog = true },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Icon(Icons.Default.CreateNewFolder, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Folder")
                }
                FilledTonalButton(
                    onClick = { onEditRoutine(null) },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Routine")
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 110.dp),
        ) {
            val unfiled = routines.filter { it.routine.folderId == null }
            if (unfiled.isNotEmpty()) {
                items(unfiled, key = { it.routine.id }) { rw ->
                    RoutineCard(
                        routine = rw,
                        onStart = {
                            scope.launch {
                                container.workoutRepo.startWorkoutFromRoutine(
                                    rw,
                                    autoSuggestMobility = prefs.autoSuggestMobility,
                                    catalog = exercises,
                                )
                                onOpenActiveWorkout()
                            }
                        },
                        onEdit = { onEditRoutine(rw.routine.id) },
                        onToggleFavorite = {
                            scope.launch { container.routineRepo.setRoutineFavorite(rw.routine.id, !rw.routine.isFavorite) }
                        },
                    )
                }
            }

            folders.forEach { folder ->
                val folderRoutines = routines.filter { it.routine.folderId == folder.id }
                item(key = "folder_${folder.id}") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .clickable {
                                scope.launch { container.routineRepo.setFolderCollapsed(folder.id, !folder.isCollapsed) }
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            if (folder.isCollapsed) Icons.Default.Folder else Icons.Default.FolderOpen,
                            contentDescription = null,
                            tint = PureLiftColors.ElectricBlue,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(folder.name, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Text("${folderRoutines.size}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Icon(
                            if (folder.isCollapsed) Icons.Default.ExpandMore else Icons.Default.ExpandLess,
                            contentDescription = null,
                        )
                    }
                }
                if (!folder.isCollapsed) {
                    items(folderRoutines, key = { it.routine.id }) { rw ->
                        RoutineCard(
                            routine = rw,
                            onStart = {
                                scope.launch {
                                    container.workoutRepo.startWorkoutFromRoutine(
                                        rw,
                                        autoSuggestMobility = prefs.autoSuggestMobility,
                                        catalog = exercises,
                                    )
                                    onOpenActiveWorkout()
                                }
                            },
                            onEdit = { onEditRoutine(rw.routine.id) },
                            onToggleFavorite = {
                                scope.launch { container.routineRepo.setRoutineFavorite(rw.routine.id, !rw.routine.isFavorite) }
                            },
                        )
                    }
                }
            }

            if (routines.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Default.FitnessCenter, contentDescription = null, tint = PureLiftColors.ElectricBlue, modifier = Modifier.size(36.dp))
                        Text("No routines yet", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Create a routine with Warm-up → Main → Cool-down phases, or import your Hevy CSV from Settings.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }

    if (showNewFolderDialog) {
        AlertDialog(
            onDismissRequest = { showNewFolderDialog = false },
            title = { Text("New Routine Folder") },
            text = {
                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it },
                    label = { Text("Folder name (e.g. PPL, Upper/Lower)") },
                    singleLine = true,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val name = newFolderName.trim()
                        if (name.isNotEmpty()) {
                            scope.launch {
                                container.routineRepo.saveFolder(
                                    RoutineFolder(UUID.randomUUID().toString(), name, folders.size),
                                )
                            }
                        }
                        newFolderName = ""
                        showNewFolderDialog = false
                    },
                ) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showNewFolderDialog = false }) { Text("Cancel") } },
        )
    }

    if (showPresetsSheet) {
        ModalBottomSheet(onDismissRequest = { showPresetsSheet = false }) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Mobility Presets", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Attach these reusable Warm-up & Cool-down packs inside any Routine or live workout.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                mobilityPresets.forEach { preset ->
                    val accent = if (preset.preset.phase == WorkoutPhase.WARMUP) PureLiftColors.WarmupOrange else PureLiftColors.CooldownViolet
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .padding(14.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(preset.preset.name, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            Text(preset.preset.phase.label, color = accent, style = MaterialTheme.typography.labelMedium)
                        }
                        Text(
                            preset.items.joinToString(" · ") { it.exercise.name },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                        )
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun RoutineCard(
    routine: RoutineWithDetails,
    onStart: () -> Unit,
    onEdit: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    val dateFmt = remember { SimpleDateFormat("MMM d", Locale.getDefault()) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable { onEdit() }
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(routine.routine.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            IconButton(onClick = onToggleFavorite, modifier = Modifier.size(32.dp)) {
                Icon(
                    if (routine.routine.isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                    contentDescription = "Favorite",
                    tint = if (routine.routine.isFavorite) PureLiftColors.Amber else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Text(
            "${routine.warmupExercises.size} Warm-up · ${routine.mainExercises.size} Main · ${routine.cooldownExercises.size} Cool-down",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                routine.routine.lastPerformedEpochMs?.let { "Last: ${dateFmt.format(Date(it))}" } ?: "Not performed yet",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = onStart,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                shape = RoundedCornerShape(10.dp),
            ) {
                Text("Start", fontWeight = FontWeight.Bold)
            }
        }
    }
}
