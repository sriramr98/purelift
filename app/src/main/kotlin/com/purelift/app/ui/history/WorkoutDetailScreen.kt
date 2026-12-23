package com.purelift.app.ui.history

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.purelift.app.AppContainer
import com.purelift.app.ui.components.PhaseBadge
import com.purelift.app.ui.components.phaseAccent
import com.purelift.app.ui.theme.PureLiftColors
import com.purelift.core.domain.UnitConverter
import com.purelift.core.domain.WorkoutToRoutineConverter
import com.purelift.core.model.ExerciseCategory
import com.purelift.core.model.UserPreferences
import com.purelift.core.model.WorkoutPhase
import com.purelift.core.model.WorkoutSet
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutDetailScreen(
    container: AppContainer,
    workoutId: String,
    onBack: () -> Unit,
    onOpenExerciseChart: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val workout by container.workoutRepo.observeWorkoutById(workoutId).collectAsState(initial = null)
    val allExercises by container.exerciseRepo.observeAll().collectAsState(initial = emptyList())
    val prefs by container.prefsRepo.preferences.collectAsState(initial = UserPreferences())
    var statusMsg by remember { mutableStateOf<String?>(null) }

    var isEditing by remember { mutableStateOf(false) }
    var draftTitle by remember { mutableStateOf("") }
    var draftNotes by remember { mutableStateOf("") }
    val draftSets = remember { mutableStateMapOf<String, WorkoutSet>() }

    val w = workout

    fun enterEditMode() {
        val current = w ?: return
        draftTitle = current.workout.title
        draftNotes = current.workout.notes
        draftSets.clear()
        current.exercises.forEach { ex ->
            ex.sets.forEach { s -> draftSets[s.id] = s }
        }
        isEditing = true
        statusMsg = null
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(if (isEditing) "Edit Workout" else (w?.workout?.title ?: "Workout Detail")) },
                navigationIcon = {
                    if (isEditing) {
                        IconButton(onClick = { isEditing = false }) {
                            Icon(Icons.Default.Close, contentDescription = "Cancel Edit")
                        }
                    } else {
                        IconButton(onClick = onBack) {
                            Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                        }
                    }
                },
                actions = {
                    if (w != null) {
                        if (isEditing) {
                            IconButton(onClick = {
                                scope.launch {
                                    val now = System.currentTimeMillis()
                                    val updatedExercises = w.exercises.map { ex ->
                                        ex.copy(
                                            sets = ex.sets.map { orig ->
                                                (draftSets[orig.id] ?: orig).copy(updatedAtEpochMs = now)
                                            },
                                        )
                                    }
                                    val updated = w.copy(
                                        workout = w.workout.copy(
                                            title = draftTitle.trim().ifBlank { w.workout.title },
                                            notes = draftNotes.trim(),
                                            updatedAtEpochMs = now,
                                        ),
                                        exercises = updatedExercises,
                                    )
                                    container.workoutRepo.saveFullWorkout(updated, recalculatePrs = true)
                                    isEditing = false
                                    statusMsg = "Workout updated & PRs recalculated"
                                }
                            }) {
                                Icon(Icons.Default.Check, contentDescription = "Save Changes", tint = PureLiftColors.Emerald)
                            }
                        } else {
                            IconButton(onClick = { enterEditMode() }) {
                                Icon(Icons.Default.Edit, contentDescription = "Edit Workout")
                            }
                            IconButton(onClick = {
                                scope.launch {
                                    val routine = WorkoutToRoutineConverter.convert(
                                        workout = w,
                                        catalogForMobility = allExercises,
                                        autoSuggestMobilityIfMissing = prefs.autoSuggestMobility,
                                    )
                                    container.routineRepo.saveRoutine(routine)
                                    statusMsg = "Saved as Routine: ${routine.routine.name}"
                                }
                            }) {
                                Icon(Icons.Default.BookmarkAdd, contentDescription = "Save as Routine")
                            }
                            IconButton(onClick = {
                                scope.launch {
                                    container.healthConnect.writeCompletedWorkout(w)
                                        .onSuccess { hcId ->
                                            container.workoutRepo.setHealthConnectRecordId(w.workout.id, hcId)
                                            statusMsg = "Synced to Health Connect"
                                        }
                                        .onFailure { statusMsg = "Health Connect unavailable / permission needed" }
                                }
                            }) {
                                Icon(Icons.Default.Sync, contentDescription = "Sync to Health Connect")
                            }
                            IconButton(onClick = {
                                scope.launch {
                                    container.workoutRepo.deleteCompletedWorkout(w.workout.id)
                                    onBack()
                                }
                            }) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Delete", tint = PureLiftColors.DangerRed)
                            }
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        if (w == null) {
            Box(Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 32.dp),
        ) {
            statusMsg?.let { msg ->
                item {
                    Text(
                        msg,
                        color = PureLiftColors.Emerald,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(PureLiftColors.EmeraldDim)
                            .padding(10.dp),
                    )
                }
            }

            if (isEditing) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = draftTitle,
                            onValueChange = { draftTitle = it },
                            label = { Text("Workout Title") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = draftNotes,
                            onValueChange = { draftNotes = it },
                            label = { Text("Notes") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            } else {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        StatMini("Duration", UnitConverter.formatDuration(w.workout.totalDurationSeconds.toInt()))
                        StatMini("Volume", UnitConverter.formatVolume(w.workingVolumeKg, prefs.defaultWeightUnit))
                        StatMini("Sets", "${w.workingSetsCount}")
                        w.workout.avgHeartRateBpm?.let { StatMini("Avg HR", "$it bpm") }
                    }
                }
                if (w.workout.notes.isNotBlank()) {
                    item {
                        Text(
                            w.workout.notes,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                .padding(12.dp),
                        )
                    }
                }
            }

            WorkoutPhase.entries.forEach { phase ->
                val list = w.exercises.filter { it.workoutExercise.phase == phase }
                if (list.isNotEmpty()) {
                    item { PhaseBadge(phase, modifier = Modifier.padding(top = 6.dp)) }
                    items(list, key = { it.workoutExercise.id }) { ex ->
                        val unit = UnitConverter.effectiveWeightUnit(ex.exercise, prefs, ex.workoutExercise.unitOverride)
                        val isDuration = ex.exercise.category == ExerciseCategory.DURATION
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                .then(if (!isEditing) Modifier.clickable { onOpenExerciseChart(ex.exercise.id) } else Modifier)
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(ex.exercise.name, color = phaseAccent(phase), fontWeight = FontWeight.SemiBold)
                            val setsToShow = if (isEditing) {
                                ex.sets.sortedBy { it.setOrder }
                            } else {
                                ex.sets.filter { it.isCompleted }.sortedBy { it.setOrder }
                            }
                            setsToShow.forEachIndexed { idx, originalSet ->
                                if (isEditing) {
                                    val edited = draftSets[originalSet.id] ?: originalSet
                                    var weightText by remember(originalSet.id, isEditing) {
                                        mutableStateOf(edited.weightKg?.let { UnitConverter.formatWeight(it, unit) }.orEmpty())
                                    }
                                    var repsText by remember(originalSet.id, isEditing) {
                                        mutableStateOf(edited.reps?.toString().orEmpty())
                                    }
                                    var durText by remember(originalSet.id, isEditing) {
                                        mutableStateOf(edited.durationSeconds?.toString().orEmpty())
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            "${idx + 1} (${originalSet.setType.badge})",
                                            style = MaterialTheme.typography.labelMedium,
                                            modifier = Modifier.width(42.dp),
                                        )
                                        if (isDuration) {
                                            OutlinedTextField(
                                                value = durText,
                                                onValueChange = { txt ->
                                                    val clean = txt.filter(Char::isDigit)
                                                    durText = clean
                                                    draftSets[originalSet.id] = edited.copy(durationSeconds = clean.toIntOrNull())
                                                },
                                                label = { Text("Sec") },
                                                singleLine = true,
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                                modifier = Modifier.weight(1f),
                                            )
                                        } else {
                                            OutlinedTextField(
                                                value = weightText,
                                                onValueChange = { txt ->
                                                    val clean = txt.filter { c -> c.isDigit() || c == '.' }
                                                    weightText = clean
                                                    val wtKg = clean.toDoubleOrNull()?.let { UnitConverter.weightToKg(it, unit) }
                                                    draftSets[originalSet.id] = edited.copy(weightKg = wtKg)
                                                },
                                                label = { Text(unit.symbol) },
                                                singleLine = true,
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                                modifier = Modifier.weight(1f),
                                            )
                                            OutlinedTextField(
                                                value = repsText,
                                                onValueChange = { txt ->
                                                    val clean = txt.filter(Char::isDigit)
                                                    repsText = clean
                                                    draftSets[originalSet.id] = edited.copy(reps = clean.toIntOrNull())
                                                },
                                                label = { Text("Reps") },
                                                singleLine = true,
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                    }
                                } else {
                                    val line = when {
                                        isDuration ->
                                            "${idx + 1}. ${originalSet.durationSeconds ?: 0}s" + if (originalSet.perSide) " (L/R)" else ""
                                        else ->
                                            "${idx + 1} (${originalSet.setType.badge}). ${originalSet.weightKg?.let { UnitConverter.formatWeight(it, unit, true) } ?: "BW"} × ${originalSet.reps ?: 0}" +
                                                (originalSet.rpe?.let { " @ RPE $it" } ?: "")
                                    }
                                    Text(line, style = MaterialTheme.typography.bodySmall)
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
private fun StatMini(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
