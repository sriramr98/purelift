package com.purelift.app.ui.routine

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.purelift.app.AppContainer
import com.purelift.app.ui.components.*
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
    var editingTargetItem by remember { mutableStateOf<RoutineExerciseWithSets?>(null) }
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

    fun moveWithinPhase(phase: WorkoutPhase, item: RoutineExerciseWithSets, delta: Int) {
        val phaseItems = draftExercises.filter { it.routineExercise.phase == phase }.toMutableList()
        val idx = phaseItems.indexOfFirst { it.routineExercise.id == item.routineExercise.id }
        val newIdx = idx + delta
        if (idx < 0 || newIdx !in phaseItems.indices) return
        phaseItems.removeAt(idx)
        phaseItems.add(newIdx, item)
        val others = draftExercises.filter { it.routineExercise.phase != phase }
        draftExercises.clear()
        draftExercises.addAll(others + phaseItems)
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
                    title = { Text(if (routineId == null) "New Routine" else "Edit Routine") },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                    windowInsets = WindowInsets(0, 0, 0, 0),
                    navigationIcon = {
                        IconButton(onClick = onDone) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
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
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.padding(end = 10.dp).height(36.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                        ) { Text("Save", fontWeight = FontWeight.Bold) }
                    },
                )
                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            }
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 80.dp),
        ) {
            item {
                PureLiftCard(contentPadding = PaddingValues(14.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Routine Name (e.g. Push A)") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Optional notes") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            if (folders.isNotEmpty()) {
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            SelectableChipPill("No Folder", folderId == null, { folderId = null })
                        }
                        items(folders) { f ->
                            SelectableChipPill(f.name, folderId == f.id, { folderId = f.id })
                        }
                    }
                }
            }

            item {
                PureLiftCard(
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
                    containerColor = PureLiftColors.WarmupOrangeDim.copy(alpha = 0.55f),
                    borderColor = PureLiftColors.WarmupOrange.copy(alpha = 0.4f),
                    cornerRadius = 14.dp,
                    contentPadding = PaddingValues(14.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = PureLiftColors.WarmupOrange)
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Auto-Suggest Warm-up & Cool-down", style = MaterialTheme.typography.titleSmall, color = PureLiftColors.WarmupOrange)
                            Text(
                                "Generates drills matched to the muscles in your Main phase.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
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
                                TextButton(onClick = { presetPhase = phase }) { Text("Presets") }
                            }
                            TextButton(onClick = { pickerPhase = phase }) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp), tint = phaseAccent(phase))
                                Spacer(Modifier.width(2.dp))
                                Text("Add", color = phaseAccent(phase))
                            }
                        }
                    }
                }

                if (list.isEmpty()) {
                    item(key = "empty_${phase.name}") {
                        Text(
                            "No ${phase.label.lowercase()} exercises added yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }
                }

                items(list, key = { it.routineExercise.id }) { item ->
                    val phaseIdx = list.indexOf(item)
                    val isDur = item.exercise.category == ExerciseCategory.DURATION
                    val targetDesc = if (isDur) {
                        "${item.sets.firstOrNull()?.targetDurationSeconds ?: 30}s hold"
                    } else {
                        val minR = item.sets.firstOrNull()?.targetRepsMin ?: 10
                        val maxR = item.sets.firstOrNull()?.targetRepsMax ?: minR
                        if (minR == maxR) "$minR reps" else "$minR–$maxR reps"
                    }

                    PureLiftCard(cornerRadius = 14.dp, contentPadding = PaddingValues(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    item.exercise.name,
                                    color = phaseAccent(phase),
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    "${item.exercise.primaryMuscle.label} · ${item.exercise.equipment.label}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (phaseIdx > 0) {
                                IconButton(onClick = { moveWithinPhase(phase, item, -1) }, modifier = Modifier.size(30.dp)) {
                                    Icon(Icons.Default.ArrowUpward, contentDescription = "Move up", modifier = Modifier.size(16.dp))
                                }
                            }
                            if (phaseIdx < list.lastIndex) {
                                IconButton(onClick = { moveWithinPhase(phase, item, 1) }, modifier = Modifier.size(30.dp)) {
                                    Icon(Icons.Default.ArrowDownward, contentDescription = "Move down", modifier = Modifier.size(16.dp))
                                }
                            }
                            IconButton(onClick = { draftExercises.remove(item) }, modifier = Modifier.size(30.dp)) {
                                Icon(Icons.Default.Close, contentDescription = "Remove", modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }

                        Spacer(Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            // Inline sets count stepper
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text("Sets", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                SmallStepButton("−") {
                                    if (item.sets.size > 1) {
                                        val idx = draftExercises.indexOfFirst { it.routineExercise.id == item.routineExercise.id }
                                        if (idx >= 0) {
                                            draftExercises[idx] = item.copy(sets = item.sets.dropLast(1))
                                        }
                                    }
                                }
                                Text("${item.sets.size}", style = MaterialTheme.typography.labelLarge, modifier = Modifier.widthIn(min = 20.dp))
                                SmallStepButton("+") {
                                    val idx = draftExercises.indexOfFirst { it.routineExercise.id == item.routineExercise.id }
                                    if (idx >= 0) {
                                        val last = item.sets.lastOrNull()
                                        val nextSets = item.sets + RoutineSet(
                                            UUID.randomUUID().toString(),
                                            item.routineExercise.id,
                                            item.sets.size,
                                            SetType.NORMAL,
                                            targetRepsMin = last?.targetRepsMin,
                                            targetRepsMax = last?.targetRepsMax,
                                            targetDurationSeconds = last?.targetDurationSeconds,
                                            perSide = last?.perSide ?: false,
                                        )
                                        draftExercises[idx] = item.copy(sets = nextSets)
                                    }
                                }
                            }

                            // Tappable target reps/hold pill
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(9.dp))
                                    .clickable { editingTargetItem = item }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Text(targetDesc, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                }
            }
        }
    }

    editingTargetItem?.let { target ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val isDur = target.exercise.category == ExerciseCategory.DURATION
        var repsMin by remember(target.routineExercise.id) { mutableIntStateOf(target.sets.firstOrNull()?.targetRepsMin ?: 8) }
        var repsMax by remember(target.routineExercise.id) { mutableIntStateOf(target.sets.firstOrNull()?.targetRepsMax ?: 12) }
        var duration by remember(target.routineExercise.id) { mutableIntStateOf(target.sets.firstOrNull()?.targetDurationSeconds ?: 30) }

        ModalBottomSheet(
            onDismissRequest = { editingTargetItem = null },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text("Target — ${target.exercise.name}", style = MaterialTheme.typography.titleMedium)
                if (isDur) {
                    InlineTargetStepper("Hold Seconds", duration, step = 5, min = 10, max = 300) { duration = it }
                } else {
                    InlineTargetStepper("Min Reps", repsMin, step = 1, min = 1, max = 50) {
                        repsMin = it
                        if (repsMax < it) repsMax = it
                    }
                    InlineTargetStepper("Max Reps", repsMax, step = 1, min = repsMin, max = 60) { repsMax = it }
                }
                Button(
                    onClick = {
                        val idx = draftExercises.indexOfFirst { it.routineExercise.id == target.routineExercise.id }
                        if (idx >= 0) {
                            val updatedSets = target.sets.map { s ->
                                if (isDur) s.copy(targetDurationSeconds = duration)
                                else s.copy(targetRepsMin = repsMin, targetRepsMax = repsMax)
                            }
                            draftExercises[idx] = target.copy(sets = updatedSets)
                        }
                        editingTargetItem = null
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                ) { Text("Apply Target", fontWeight = FontWeight.SemiBold) }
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

@Composable
private fun SmallStepButton(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun InlineTargetStepper(
    label: String,
    value: Int,
    step: Int,
    min: Int,
    max: Int,
    onChange: (Int) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PureLiftIconCircleButton(Icons.Default.Remove, "Decrease", size = 38.dp, onClick = { onChange((value - step).coerceAtLeast(min)) })
            Text("$value", style = MaterialTheme.typography.titleMedium, modifier = Modifier.widthIn(min = 36.dp))
            PureLiftIconCircleButton(Icons.Default.Add, "Increase", size = 38.dp, onClick = { onChange((value + step).coerceAtMost(max)) })
        }
    }
}
