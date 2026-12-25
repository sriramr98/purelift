package com.purelift.app.ui.history

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.purelift.app.AppContainer
import com.purelift.app.ui.components.*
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
    var menuOpen by remember { mutableStateOf(false) }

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
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background)
                    .statusBarsPadding(),
            ) {
                TopAppBar(
                    title = { Text(if (isEditing) "Edit Workout" else (w?.workout?.title ?: "Workout Detail"), maxLines = 1) },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                    windowInsets = WindowInsets(0, 0, 0, 0),
                    navigationIcon = {
                        if (isEditing) {
                            IconButton(onClick = { isEditing = false }) {
                                Icon(Icons.Default.Close, contentDescription = "Cancel Edit")
                            }
                        } else {
                            IconButton(onClick = onBack) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                            }
                        }
                    },
                    actions = {
                        if (w != null) {
                            if (isEditing) {
                                Button(
                                    onClick = {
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
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.padding(end = 8.dp).height(36.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                                ) { Text("Save", fontWeight = FontWeight.Bold) }
                            } else {
                                FilledTonalButton(
                                    onClick = { enterEditMode() },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.height(36.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Edit", style = MaterialTheme.typography.labelLarge)
                                }
                                Box {
                                    IconButton(onClick = { menuOpen = true }) {
                                        Icon(Icons.Default.MoreVert, contentDescription = "More actions")
                                    }
                                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                        DropdownMenuItem(
                                            text = { Text("Save as Routine") },
                                            leadingIcon = { Icon(Icons.Default.BookmarkAdd, contentDescription = null) },
                                            onClick = {
                                                menuOpen = false
                                                scope.launch {
                                                    val routine = WorkoutToRoutineConverter.convert(
                                                        workout = w,
                                                        catalogForMobility = allExercises,
                                                        autoSuggestMobilityIfMissing = prefs.autoSuggestMobility,
                                                    )
                                                    container.routineRepo.saveRoutine(routine)
                                                    statusMsg = "Saved as Routine: ${routine.routine.name}"
                                                }
                                            },
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Sync to Health Connect") },
                                            leadingIcon = { Icon(Icons.Default.Sync, contentDescription = null) },
                                            onClick = {
                                                menuOpen = false
                                                scope.launch {
                                                    container.healthConnect.writeCompletedWorkout(w)
                                                        .onSuccess { hcId ->
                                                            container.workoutRepo.setHealthConnectRecordId(w.workout.id, hcId)
                                                            statusMsg = "Synced to Health Connect"
                                                        }
                                                        .onFailure { statusMsg = "Health Connect unavailable / permission needed" }
                                                }
                                            },
                                        )
                                        HorizontalDivider()
                                        DropdownMenuItem(
                                            text = { Text("Delete Workout", color = PureLiftColors.DangerRed) },
                                            leadingIcon = { Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = PureLiftColors.DangerRed) },
                                            onClick = {
                                                menuOpen = false
                                                scope.launch {
                                                    container.workoutRepo.deleteCompletedWorkout(w.workout.id)
                                                    onBack()
                                                }
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    },
                )
                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            }
        },
    ) { innerPadding ->
        if (w == null) {
            Box(Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 40.dp),
        ) {
            statusMsg?.let { msg ->
                item {
                    PureLiftCard(
                        containerColor = PureLiftColors.EmeraldDim.copy(alpha = 0.7f),
                        borderColor = PureLiftColors.Emerald.copy(alpha = 0.4f),
                        cornerRadius = 12.dp,
                        contentPadding = PaddingValues(12.dp),
                    ) {
                        Text(msg, color = PureLiftColors.Emerald, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            if (isEditing) {
                item {
                    PureLiftCard(contentPadding = PaddingValues(14.dp)) {
                        OutlinedTextField(
                            value = draftTitle,
                            onValueChange = { draftTitle = it },
                            label = { Text("Workout Title") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = draftNotes,
                            onValueChange = { draftNotes = it },
                            label = { Text("Notes") },
                            minLines = 2,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            } else {
                item {
                    PureLiftCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            StatMini("Duration", UnitConverter.formatDuration(w.workout.totalDurationSeconds.toInt()))
                            StatMini("Volume", UnitConverter.formatVolume(w.workingVolumeKg, prefs.defaultWeightUnit))
                            StatMini("Sets", "${w.workingSetsCount}")
                            w.workout.avgHeartRateBpm?.let { StatMini("Avg HR", "$it bpm") }
                        }
                    }
                }
                if (w.workout.notes.isNotBlank()) {
                    item {
                        PureLiftCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow, cornerRadius = 12.dp, contentPadding = PaddingValues(12.dp)) {
                            Text(w.workout.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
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
                        PureLiftCard(
                            onClick = if (!isEditing) ({ onOpenExerciseChart(ex.exercise.id) }) else null,
                            cornerRadius = 14.dp,
                            contentPadding = PaddingValues(14.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(ex.exercise.name, color = phaseAccent(phase), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                if (!isEditing) {
                                    Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                                }
                            }
                            Spacer(Modifier.height(8.dp))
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
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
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
                                                shape = RoundedCornerShape(10.dp),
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
                                                shape = RoundedCornerShape(10.dp),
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
                                                shape = RoundedCornerShape(10.dp),
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                    }
                                } else {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(24.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                if (originalSet.setType == com.purelift.core.model.SetType.NORMAL) "${idx + 1}" else originalSet.setType.badge,
                                                style = MaterialTheme.typography.labelSmall,
                                            )
                                        }
                                        val label = when {
                                            isDuration -> "${originalSet.durationSeconds ?: 0}s" + if (originalSet.perSide) " (L/R)" else ""
                                            else -> "${originalSet.weightKg?.let { UnitConverter.formatWeight(it, unit, true) } ?: "BW"} × ${originalSet.reps ?: 0}"
                                        }
                                        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                        originalSet.rpe?.let {
                                            Text("RPE $it", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
}

@Composable
private fun StatMini(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
