package com.purelift.app.ui.history

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.purelift.app.AppContainer
import com.purelift.app.ui.components.*
import com.purelift.app.ui.theme.PureLiftColors
import com.purelift.core.domain.UnitConverter
import com.purelift.core.domain.WorkoutToRoutineConverter
import com.purelift.core.model.ExerciseCategory
import com.purelift.core.model.SetType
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
        current.exercises.forEach { ex -> ex.sets.forEach { s -> draftSets[s.id] = s } }
        isEditing = true
        statusMsg = null
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Column(modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).statusBarsPadding()) {
                TopAppBar(
                    title = { Text(if (isEditing) "Edit Workout" else (w?.workout?.title ?: "Workout"), style = MaterialTheme.typography.titleLarge, maxLines = 1) },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                    windowInsets = WindowInsets(0, 0, 0, 0),
                    navigationIcon = {
                        IconButton(onClick = { if (isEditing) isEditing = false else onBack() }) {
                            Icon(if (isEditing) Icons.Default.Close else Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    actions = {
                        if (w != null) {
                            if (isEditing) {
                                Button(
                                    onClick = {
                                        scope.launch {
                                            val now = System.currentTimeMillis()
                                            val updated = w.copy(
                                                workout = w.workout.copy(title = draftTitle.trim().ifBlank { w.workout.title }, notes = draftNotes.trim(), updatedAtEpochMs = now),
                                                exercises = w.exercises.map { ex ->
                                                    ex.copy(sets = ex.sets.map { orig -> (draftSets[orig.id] ?: orig).copy(updatedAtEpochMs = now) })
                                                },
                                            )
                                            container.workoutRepo.saveFullWorkout(updated, recalculatePrs = true)
                                            isEditing = false
                                            statusMsg = "Workout updated & PRs recalculated"
                                        }
                                    },
                                    shape = RoundedCornerShape(999.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = PureLiftColors.Vermilion, contentColor = Color.White),
                                    modifier = Modifier.padding(end = 10.dp).height(34.dp),
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                                ) { Text("Save", fontWeight = FontWeight.Bold) }
                            } else {
                                TextButton(onClick = { enterEditMode() }) {
                                    Text("Edit", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onBackground, fontWeight = FontWeight.Bold)
                                }
                                Box {
                                    IconButton(onClick = { menuOpen = true }) { Icon(Icons.Default.MoreVert, contentDescription = "More") }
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
                                                        .onSuccess { hcId -> container.workoutRepo.setHealthConnectRecordId(w.workout.id, hcId); statusMsg = "Synced to Health Connect" }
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
                                                scope.launch { container.workoutRepo.deleteCompletedWorkout(w.workout.id); onBack() }
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    },
                )
                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
            }
        },
    ) { innerPadding ->
        if (w == null) {
            Box(Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = PureLiftColors.Vermilion) }
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 40.dp),
        ) {
            statusMsg?.let { msg ->
                item {
                    PureLiftCard(containerColor = PureLiftColors.emeraldTint(), borderColor = PureLiftColors.Emerald.copy(alpha = 0.35f), cornerRadius = 12.dp, contentPadding = PaddingValues(12.dp)) {
                        Text(msg, color = PureLiftColors.Emerald, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            if (isEditing) {
                item {
                    PureLiftCard(contentPadding = PaddingValues(14.dp)) {
                        OutlinedTextField(value = draftTitle, onValueChange = { draftTitle = it }, label = { Text("Title") }, singleLine = true, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(value = draftNotes, onValueChange = { draftNotes = it }, label = { Text("Notes") }, minLines = 2, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth())
                    }
                }
            } else {
                item {
                    MonolithHeroCard(cornerRadius = 20.dp, contentPadding = PaddingValues(18.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            MonoStat("TIME", UnitConverter.formatDuration(w.workout.totalDurationSeconds.toInt()))
                            MonoStat("VOLUME", UnitConverter.formatVolume(w.workingVolumeKg, prefs.defaultWeightUnit))
                            MonoStat("SETS", "${w.workingSetsCount}")
                            w.workout.avgHeartRateBpm?.let { MonoStat("AVG HR", "$it") }
                        }
                    }
                }
                if (w.workout.notes.isNotBlank()) {
                    item {
                        PureLiftCard(cornerRadius = 14.dp, contentPadding = PaddingValues(12.dp)) {
                            Text(w.workout.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            WorkoutPhase.entries.forEach { phase ->
                val list = w.exercises.filter { it.workoutExercise.phase == phase }
                if (list.isNotEmpty()) {
                    item { PhaseBadge(phase, modifier = Modifier.padding(top = 6.dp)) }
                    itemsIndexed(list, key = { _, ex -> ex.workoutExercise.id }) { exIdx, ex ->
                        val unit = UnitConverter.effectiveWeightUnit(ex.exercise, prefs, ex.workoutExercise.unitOverride)
                        val isDuration = ex.exercise.category == ExerciseCategory.DURATION
                        PureLiftCard(
                            onClick = if (!isEditing) ({ onOpenExerciseChart(ex.exercise.id) }) else null,
                            cornerRadius = 16.dp,
                            contentPadding = PaddingValues(14.dp),
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${String.format("%02d", exIdx + 1)}  ${ex.exercise.name}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                if (!isEditing) Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                            }
                            Spacer(Modifier.height(8.dp))
                            val setsToShow = if (isEditing) ex.sets.sortedBy { it.setOrder } else ex.sets.filter { it.isCompleted }.sortedBy { it.setOrder }
                            setsToShow.forEachIndexed { idx, originalSet ->
                                if (isEditing) {
                                    val edited = draftSets[originalSet.id] ?: originalSet
                                    var wtTxt by remember(originalSet.id, isEditing) { mutableStateOf(edited.weightKg?.let { UnitConverter.formatWeight(it, unit) }.orEmpty()) }
                                    var rpTxt by remember(originalSet.id, isEditing) { mutableStateOf(edited.reps?.toString().orEmpty()) }
                                    var durTxt by remember(originalSet.id, isEditing) { mutableStateOf(edited.durationSeconds?.toString().orEmpty()) }
                                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("${idx + 1}", style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(24.dp))
                                        if (isDuration) {
                                            OutlinedTextField(value = durTxt, onValueChange = { t -> val c = t.filter(Char::isDigit); durTxt = c; draftSets[originalSet.id] = edited.copy(durationSeconds = c.toIntOrNull()) }, label = { Text("Sec") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                                        } else {
                                            OutlinedTextField(value = wtTxt, onValueChange = { t -> val c = t.filter { ch -> ch.isDigit() || ch == '.' }; wtTxt = c; draftSets[originalSet.id] = edited.copy(weightKg = c.toDoubleOrNull()?.let { UnitConverter.weightToKg(it, unit) }) }, label = { Text(unit.symbol) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                                            OutlinedTextField(value = rpTxt, onValueChange = { t -> val c = t.filter(Char::isDigit); rpTxt = c; draftSets[originalSet.id] = edited.copy(reps = c.toIntOrNull()) }, label = { Text("Reps") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                                        }
                                    }
                                } else {
                                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Box(modifier = Modifier.size(22.dp).clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh), contentAlignment = Alignment.Center) {
                                            Text(if (originalSet.setType == SetType.NORMAL) "${idx + 1}" else originalSet.setType.badge, style = MaterialTheme.typography.labelSmall)
                                        }
                                        val txt = if (isDuration) "${originalSet.durationSeconds ?: 0}s" + if (originalSet.perSide) " L/R" else ""
                                        else "${originalSet.weightKg?.let { UnitConverter.formatWeight(it, unit, true) } ?: "BW"} × ${originalSet.reps ?: 0}"
                                        Text(txt, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                        originalSet.rpe?.let { Text("RPE $it", style = MaterialTheme.typography.labelSmall, color = PureLiftColors.Vermilion) }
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
private fun MonoStat(label: String, value: String) {
    Column {
        Text(value, style = MaterialTheme.typography.titleLarge, color = PureLiftColors.MonolithText)
        Text(label, style = MaterialTheme.typography.labelSmall, color = PureLiftColors.MonolithMuted)
    }
}
