package com.purelift.app.ui.routine

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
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
import com.purelift.app.ui.components.ExercisePickerSheet
import com.purelift.app.ui.components.MobilityPresetPickerDialog
import com.purelift.app.ui.components.PhaseBadge
import com.purelift.app.ui.components.phaseAccent
import com.purelift.app.ui.theme.PureLiftColors
import com.purelift.core.domain.SmartMobilityRecommender
import com.purelift.core.model.*
import kotlinx.coroutines.launch
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoutineEditorScreen(
    container: AppContainer,
    routineId: String?,
    onDone: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val allExercises by container.exerciseRepo.observeAll().collectAsState(initial = emptyList())
    val folders by container.routineRepo.observeFolders().collectAsState(initial = emptyList())
    val presets by container.routineRepo.observeMobilityPresets().collectAsState(initial = emptyList())

    val id = remember(routineId) { routineId ?: UUID.randomUUID().toString() }
    var name by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var folderId by remember { mutableStateOf<String?>(null) }
    var isFavorite by remember { mutableStateOf(false) }
    val draftExercises = remember { mutableStateListOf<RoutineExerciseWithSets>() }
    var pickerPhase by remember { mutableStateOf<WorkoutPhase?>(null) }
    var presetPhase by remember { mutableStateOf<WorkoutPhase?>(null) }
    var loaded by remember { mutableStateOf(false) }

    LaunchedEffect(routineId) {
        if (routineId != null && !loaded) {
            container.routineRepo.getRoutine(routineId)?.let { existing ->
                name = existing.routine.name
                notes = existing.routine.notes
                folderId = existing.routine.folderId
                isFavorite = existing.routine.isFavorite
                draftExercises.clear()
                draftExercises.addAll(existing.exercises)
            }
            loaded = true
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(if (routineId == null) "New Routine" else "Edit Routine") },
                navigationIcon = {
                    IconButton(onClick = onDone) { Icon(Icons.Default.ArrowBack, contentDescription = "Back") }
                },
                actions = {
                    if (routineId != null) {
                        IconButton(onClick = {
                            scope.launch {
                                container.routineRepo.deleteRoutine(routineId)
                                onDone()
                            }
                        }) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "Delete", tint = PureLiftColors.DangerRed)
                        }
                    }
                    Button(
                        onClick = {
                            scope.launch {
                                val normalized = WorkoutPhase.entries.flatMap { phase ->
                                    draftExercises.filter { it.routineExercise.phase == phase }.mapIndexed { idx, re ->
                                        re.copy(routineExercise = re.routineExercise.copy(routineId = id, sortOrder = idx))
                                    }
                                }
                                container.routineRepo.saveRoutine(
                                    RoutineWithDetails(
                                        routine = Routine(
                                            id = id,
                                            folderId = folderId,
                                            name = name.trim().ifBlank { "Untitled Routine" },
                                            notes = notes.trim(),
                                            isFavorite = isFavorite,
                                            updatedAtEpochMs = System.currentTimeMillis(),
                                        ),
                                        exercises = normalized,
                                    ),
                                )
                                onDone()
                            }
                        },
                        modifier = Modifier.padding(end = 8.dp),
                    ) { Text("Save") }
                },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 80.dp),
        ) {
            item {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Routine Name (e.g. Push A)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (folders.isNotEmpty()) {
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            FilterChip(selected = folderId == null, onClick = { folderId = null }, label = { Text("No Folder") })
                        }
                        items(folders) { f ->
                            FilterChip(selected = folderId == f.id, onClick = { folderId = f.id }, label = { Text(f.name) })
                        }
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            val mains = draftExercises.filter { it.routineExercise.phase == WorkoutPhase.MAIN }.map { it.exercise }
                            val rec = SmartMobilityRecommender.recommend(mains, allExercises, seed = (System.currentTimeMillis() % 9999).toInt())
                            draftExercises.removeAll { it.routineExercise.phase != WorkoutPhase.MAIN }
                            rec.warmups.forEachIndexed { idx, d ->
                                val reId = UUID.randomUUID().toString()
                                draftExercises.add(
                                    RoutineExerciseWithSets(
                                        RoutineExercise(reId, id, d.exercise.id, WorkoutPhase.WARMUP, idx, restSeconds = 20),
                                        d.exercise,
                                        List(d.sets) { sIdx ->
                                            RoutineSet(UUID.randomUUID().toString(), reId, sIdx, SetType.NORMAL, targetRepsMin = d.reps, targetRepsMax = d.reps, targetDurationSeconds = d.durationSeconds, perSide = d.perSide)
                                        },
                                    ),
                                )
                            }
                            rec.cooldowns.forEachIndexed { idx, d ->
                                val reId = UUID.randomUUID().toString()
                                draftExercises.add(
                                    RoutineExerciseWithSets(
                                        RoutineExercise(reId, id, d.exercise.id, WorkoutPhase.COOLDOWN, idx, restSeconds = 15),
                                        d.exercise,
                                        List(d.sets) { sIdx ->
                                            RoutineSet(UUID.randomUUID().toString(), reId, sIdx, SetType.NORMAL, targetRepsMin = d.reps, targetRepsMax = d.reps, targetDurationSeconds = d.durationSeconds, perSide = d.perSide)
                                        },
                                    ),
                                )
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = PureLiftColors.WarmupOrangeDim, contentColor = PureLiftColors.WarmupOrange),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Auto-Suggest WU/CD", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            WorkoutPhase.entries.forEach { phase ->
                val list = draftExercises.filter { it.routineExercise.phase == phase }
                item(key = "hdr_${phase.name}") {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        PhaseBadge(phase)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (phase != WorkoutPhase.MAIN) {
                                TextButton(onClick = { presetPhase = phase }) { Text("Preset") }
                            }
                            TextButton(onClick = { pickerPhase = phase }) { Text("+ Add") }
                        }
                    }
                }
                items(list, key = { it.routineExercise.id }) { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.exercise.name, color = phaseAccent(phase), fontWeight = FontWeight.SemiBold)
                            val targetDesc = if (item.exercise.category == ExerciseCategory.DURATION) {
                                "${item.sets.size} × ${item.sets.firstOrNull()?.targetDurationSeconds ?: 30}s"
                            } else {
                                "${item.sets.size} × ${item.sets.firstOrNull()?.targetRepsMin ?: 10} reps"
                            }
                            Text(targetDesc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = {
                            val idx = draftExercises.indexOfFirst { it.routineExercise.id == item.routineExercise.id }
                            if (idx >= 0) {
                                val nextSets = item.sets + RoutineSet(
                                    UUID.randomUUID().toString(), item.routineExercise.id, item.sets.size,
                                    SetType.NORMAL,
                                    targetRepsMin = item.sets.lastOrNull()?.targetRepsMin,
                                    targetRepsMax = item.sets.lastOrNull()?.targetRepsMax,
                                    targetDurationSeconds = item.sets.lastOrNull()?.targetDurationSeconds,
                                    perSide = item.sets.lastOrNull()?.perSide ?: false,
                                )
                                draftExercises[idx] = item.copy(sets = nextSets)
                            }
                        }) { Icon(Icons.Default.AddCircleOutline, contentDescription = "Add set") }
                        IconButton(onClick = { draftExercises.remove(item) }) {
                            Icon(Icons.Default.Close, contentDescription = "Remove")
                        }
                    }
                }
            }
        }
    }

    pickerPhase?.let { phase ->
        ExercisePickerSheet(
            exercises = allExercises,
            initialPhaseFilter = phase,
            onSelect = { ex ->
                val reId = UUID.randomUUID().toString()
                val isDur = ex.category == ExerciseCategory.DURATION
                val setCount = if (phase == WorkoutPhase.MAIN) 3 else 2
                draftExercises.add(
                    RoutineExerciseWithSets(
                        RoutineExercise(reId, id, ex.id, phase, draftExercises.size, restSeconds = if (phase == WorkoutPhase.MAIN) ex.defaultRestSeconds else 20),
                        ex,
                        List(setCount) { sIdx ->
                            RoutineSet(
                                id = UUID.randomUUID().toString(),
                                routineExerciseId = reId,
                                setOrder = sIdx,
                                setType = SetType.NORMAL,
                                targetRepsMin = if (isDur) null else if (phase == WorkoutPhase.MAIN) 8 else 12,
                                targetRepsMax = if (isDur) null else if (phase == WorkoutPhase.MAIN) 12 else 15,
                                targetDurationSeconds = if (isDur) (if (phase == WorkoutPhase.COOLDOWN) 45 else 30) else null,
                                perSide = ex.sideMode == SideMode.PER_SIDE,
                            )
                        },
                    ),
                )
                pickerPhase = null
            },
            onDismiss = { pickerPhase = null },
        )
    }

    presetPhase?.let { phase ->
        MobilityPresetPickerDialog(
            presets = presets,
            phase = phase,
            onSelect = { preset ->
                draftExercises.removeAll { it.routineExercise.phase == phase }
                preset.items.forEachIndexed { idx, pItem ->
                    val reId = UUID.randomUUID().toString()
                    draftExercises.add(
                        RoutineExerciseWithSets(
                            RoutineExercise(reId, id, pItem.exercise.id, phase, idx, restSeconds = 20),
                            pItem.exercise,
                            List(pItem.item.defaultSets) { sIdx ->
                                RoutineSet(
                                    UUID.randomUUID().toString(), reId, sIdx, SetType.NORMAL,
                                    targetRepsMin = pItem.item.defaultReps,
                                    targetRepsMax = pItem.item.defaultReps,
                                    targetDurationSeconds = pItem.item.defaultDurationSeconds,
                                    perSide = pItem.item.perSide,
                                )
                            },
                        ),
                    )
                }
                presetPhase = null
            },
            onDismiss = { presetPhase = null },
        )
    }
}
