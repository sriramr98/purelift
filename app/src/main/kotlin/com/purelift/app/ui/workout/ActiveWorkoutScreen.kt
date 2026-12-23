package com.purelift.app.ui.workout

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.purelift.app.AppContainer
import com.purelift.app.ui.components.*
import com.purelift.app.ui.theme.PureLiftColors
import com.purelift.core.domain.*
import com.purelift.core.model.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActiveWorkoutScreen(
    container: AppContainer,
    onExit: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val workout by container.workoutRepo.observeActiveWorkout().collectAsState(initial = null)
    val allExercises by container.exerciseRepo.observeAll().collectAsState(initial = emptyList())
    val mobilityPresets by container.routineRepo.observeMobilityPresets().collectAsState(initial = emptyList())
    val prefs by container.prefsRepo.preferences.collectAsState(initial = UserPreferences())
    val restTimer by container.restTimer.state.collectAsState()
    val liveHr by container.wearSync.liveHeartRate.collectAsState()
    val liveKcal by container.wearSync.liveCalories.collectAsState()
    val personalRecords by container.analyticsRepo.observePersonalRecords().collectAsState(initial = emptyList())

    var elapsedSeconds by remember { mutableIntStateOf(0) }
    val collapsedPhases = remember { mutableStateMapOf<WorkoutPhase, Boolean>() }
    val previousSetsMap = remember { mutableStateMapOf<String, List<WorkoutSet>>() }

    var pickerPhase by remember { mutableStateOf<WorkoutPhase?>(null) }
    var presetPickerPhase by remember { mutableStateOf<WorkoutPhase?>(null) }
    var plateCalcTarget by remember { mutableStateOf<Pair<Double, WeightUnit>?>(null) }
    var warmupGenTarget by remember { mutableStateOf<WorkoutExerciseWithSets?>(null) }
    var holdTimerTarget by remember { mutableStateOf<Pair<WorkoutExerciseWithSets, WorkoutSet>?>(null) }
    var noteEditExercise by remember { mutableStateOf<Exercise?>(null) }
    var restPickerTarget by remember { mutableStateOf<WorkoutExercise?>(null) }
    var swapTarget by remember { mutableStateOf<WorkoutExerciseWithSets?>(null) }
    var prBannerText by remember { mutableStateOf<String?>(null) }
    var showDiscardConfirm by remember { mutableStateOf(false) }

    var finishedSummary by remember { mutableStateOf<Triple<WorkoutWithDetails, List<WorkoutPrHit>, Boolean>?>(null) }
    var updateRoutineChecked by remember { mutableStateOf(true) }
    var hcSyncStatus by remember { mutableStateOf<String?>(null) }

    val w = workout

    LaunchedEffect(w?.workout?.id, w?.workout?.startedAtEpochMs) {
        val startMs = w?.workout?.startedAtEpochMs ?: return@LaunchedEffect
        while (true) {
            elapsedSeconds = ((System.currentTimeMillis() - startMs) / 1000L).toInt().coerceAtLeast(0)
            delay(1000L)
        }
    }

    LaunchedEffect(w?.exercises?.map { it.exercise.id }) {
        w?.exercises?.forEach { ex ->
            if (ex.exercise.id !in previousSetsMap) {
                previousSetsMap[ex.exercise.id] = container.workoutRepo.getLastCompletedSets(ex.exercise.id)
            }
        }
    }

    LaunchedEffect(prBannerText) {
        if (prBannerText != null) {
            delay(3500L)
            prBannerText = null
        }
    }

    if (w == null && finishedSummary == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("No active workout", style = MaterialTheme.typography.titleMedium)
                Button(onClick = onExit) { Text("Back to Hub") }
            }
        }
        return
    }

    val prBestMap = remember(personalRecords) {
        personalRecords.associate { (it.exerciseId to it.prType) to it.value }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            if (w != null) {
                Column(modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLowest).statusBarsPadding()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = onExit) {
                            Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Minimize")
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(w.workout.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(UnitConverter.formatDuration(elapsedSeconds), style = MaterialTheme.typography.labelMedium, color = PureLiftColors.ElectricBlue)
                                Text(UnitConverter.formatVolume(w.workingVolumeKg, prefs.defaultWeightUnit), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                liveHr?.let {
                                    Text("♥ $it", style = MaterialTheme.typography.labelMedium, color = PureLiftColors.DangerRed)
                                }
                            }
                        }
                        TextButton(onClick = { showDiscardConfirm = true }) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "Discard", tint = PureLiftColors.DangerRed)
                        }
                        Button(
                            onClick = {
                                scope.launch {
                                    val (done, hits) = container.workoutRepo.finishWorkout(w.workout.id)
                                    container.restTimer.skip()
                                    val drifted = done.workout.routineId?.let { rId ->
                                        container.routineRepo.getRoutine(rId)?.let { routine ->
                                            WorkoutToRoutineConverter.hasDriftedFromRoutine(done, routine)
                                        }
                                    } ?: false
                                    updateRoutineChecked = drifted
                                    finishedSummary = Triple(done, hits, drifted)
                                    if (prefs.healthConnectAutoSync) {
                                        container.healthConnect.writeCompletedWorkout(done)
                                            .onSuccess { hcId ->
                                                container.workoutRepo.setHealthConnectRecordId(done.workout.id, hcId)
                                                hcSyncStatus = "Synced to Health Connect"
                                            }
                                            .onFailure {
                                                hcSyncStatus = "Health Connect not connected yet"
                                            }
                                    }
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        ) {
                            Text("Finish", fontWeight = FontWeight.Bold)
                        }
                    }

                    // Live PR Banner
                    prBannerText?.let { banner ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(PureLiftColors.AmberDim)
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = PureLiftColors.Amber, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(banner, color = PureLiftColors.Amber, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        },
        bottomBar = {
            if (restTimer.isRunning) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(PureLiftColors.AmberDim)
                        .navigationBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Default.Timer, contentDescription = null, tint = PureLiftColors.Amber)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "${restTimer.label} ${UnitConverter.formatDuration(restTimer.remainingSeconds)}",
                        color = PureLiftColors.Amber,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { container.restTimer.adjust(-15) }) { Text("-15s", color = PureLiftColors.Amber) }
                    TextButton(onClick = { container.restTimer.adjust(15) }) { Text("+15s", color = PureLiftColors.Amber) }
                    Button(
                        onClick = { container.restTimer.skip() },
                        colors = ButtonDefaults.buttonColors(containerColor = PureLiftColors.Amber, contentColor = Color.Black),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    ) { Text("Skip", fontWeight = FontWeight.Bold) }
                }
            }
        },
    ) { innerPadding ->
        if (w != null) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(innerPadding).padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(top = 10.dp, bottom = 120.dp),
            ) {
                WorkoutPhase.entries.forEach { phase ->
                    val phaseExercises = w.exercises
                        .filter { it.workoutExercise.phase == phase }
                        .sortedBy { it.workoutExercise.sortOrder }
                    val isCollapsed = collapsedPhases[phase] == true

                    item(key = "phase_header_${phase.name}") {
                        PhaseSectionHeader(
                            phase = phase,
                            exerciseCount = phaseExercises.size,
                            completedSets = phaseExercises.sumOf { ex -> ex.sets.count { it.isCompleted } },
                            totalSets = phaseExercises.sumOf { it.sets.size },
                            isCollapsed = isCollapsed,
                            onToggleCollapse = { collapsedPhases[phase] = !isCollapsed },
                            onAddExercise = { pickerPhase = phase },
                            onAutoSuggest = if (phase != WorkoutPhase.MAIN) {
                                {
                                    scope.launch {
                                        val rec = SmartMobilityRecommender.recommend(
                                            mainExercises = w.mainExercises.map { it.exercise },
                                            catalog = allExercises,
                                            seed = (System.currentTimeMillis() % 10000).toInt(),
                                        )
                                        val drills = if (phase == WorkoutPhase.WARMUP) rec.warmups else rec.cooldowns
                                        container.workoutRepo.replacePhaseDrills(w.workout.id, phase, drills)
                                    }
                                }
                            } else null,
                            onAttachPreset = if (phase != WorkoutPhase.MAIN) {
                                { presetPickerPhase = phase }
                            } else null,
                            onSkipPhase = if (phase != WorkoutPhase.MAIN) {
                                {
                                    scope.launch {
                                        val updated = if (phase == WorkoutPhase.WARMUP) {
                                            w.workout.copy(warmupSkipped = true)
                                        } else {
                                            w.workout.copy(cooldownSkipped = true)
                                        }
                                        container.workoutRepo.upsertWorkoutHeader(updated)
                                        collapsedPhases[phase] = true
                                    }
                                }
                            } else null,
                        )
                    }

                    if (!isCollapsed) {
                        if (phaseExercises.isEmpty()) {
                            item(key = "empty_${phase.name}") {
                                Text(
                                    if (phase == WorkoutPhase.MAIN) "Tap + Add to log strength exercises."
                                    else "Tap Suggest to auto-pick ${phase.label.lowercase()} drills for today's muscles, or attach a preset.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        } else {
                            items(phaseExercises, key = { it.workoutExercise.id }) { exWithSets ->
                                val effectiveUnit = UnitConverter.effectiveWeightUnit(exWithSets.exercise, prefs, exWithSets.workoutExercise.unitOverride)
                                ActiveExerciseCard(
                                    exWithSets = exWithSets,
                                    unit = effectiveUnit,
                                    effortMetric = prefs.effortMetric,
                                    previousSets = previousSetsMap[exWithSets.exercise.id].orEmpty(),
                                    onSetUpdated = { updatedSet ->
                                        scope.launch { container.workoutRepo.upsertWorkoutSet(updatedSet) }
                                    },
                                    onSetChecked = { set, newChecked ->
                                        scope.launch {
                                            val updated = set.copy(
                                                isCompleted = newChecked,
                                                completedAtEpochMs = if (newChecked) System.currentTimeMillis() else null,
                                            )
                                            container.workoutRepo.upsertWorkoutSet(updated)
                                            if (newChecked) {
                                                // Live PR detection strictly for Main working sets
                                                if (exWithSets.workoutExercise.phase == WorkoutPhase.MAIN && set.setType != SetType.WARMUP) {
                                                    val wt = updated.weightKg ?: 0.0
                                                    val rp = updated.reps ?: 0
                                                    val prev1Rm = prBestMap[exWithSets.exercise.id to PrType.ESTIMATED_1RM]
                                                    val cur1Rm = PrCalculator.epley1Rm(wt, rp)
                                                    if (wt > 0 && rp > 0 && (prev1Rm == null || cur1Rm > prev1Rm + 1e-6)) {
                                                        prBannerText = "PR! ${exWithSets.exercise.name}: Est. 1RM ${UnitConverter.formatWeight(cur1Rm, effectiveUnit, true)}"
                                                    }
                                                }
                                                if (prefs.autoStartRestTimer) {
                                                    val restSec = exWithSets.workoutExercise.restSeconds ?: prefs.defaultRestSeconds
                                                    if (restSec > 0) {
                                                        container.restTimer.start(restSec, exWithSets.exercise.name)
                                                    }
                                                }
                                            }
                                        }
                                    },
                                    onAddSet = {
                                        scope.launch {
                                            val last = exWithSets.sets.lastOrNull()
                                            val isDur = exWithSets.exercise.category == ExerciseCategory.DURATION
                                            container.workoutRepo.upsertWorkoutSet(
                                                WorkoutSet(
                                                    id = UUID.randomUUID().toString(),
                                                    workoutExerciseId = exWithSets.workoutExercise.id,
                                                    setOrder = exWithSets.sets.size,
                                                    setType = SetType.NORMAL,
                                                    weightKg = last?.weightKg,
                                                    reps = last?.reps ?: if (isDur) null else 10,
                                                    durationSeconds = last?.durationSeconds ?: if (isDur) 30 else null,
                                                    perSide = last?.perSide ?: (exWithSets.exercise.sideMode == SideMode.PER_SIDE),
                                                    updatedAtEpochMs = System.currentTimeMillis(),
                                                ),
                                            )
                                        }
                                    },
                                    onDeleteSet = { set ->
                                        scope.launch { container.workoutRepo.deleteWorkoutSet(set.id) }
                                    },
                                    onStartHoldTimer = { set -> holdTimerTarget = exWithSets to set },
                                    onOpenPlateCalc = {
                                        val firstW = exWithSets.sets.firstOrNull { it.weightKg != null }?.weightKg ?: 0.0
                                        plateCalcTarget = firstW to effectiveUnit
                                    },
                                    onOpenWarmupGen = { warmupGenTarget = exWithSets },
                                    onEditPinnedNote = { noteEditExercise = exWithSets.exercise },
                                    onToggleUnit = {
                                        scope.launch {
                                            val next = if (effectiveUnit == WeightUnit.KG) WeightUnit.LB else WeightUnit.KG
                                            container.workoutRepo.upsertWorkoutExercise(
                                                exWithSets.workoutExercise.copy(unitOverride = next),
                                            )
                                        }
                                    },
                                    onToggleSuperset = {
                                        scope.launch {
                                            val nextGroup = if (exWithSets.workoutExercise.supersetGroupId == null) 1 else null
                                            container.workoutRepo.upsertWorkoutExercise(
                                                exWithSets.workoutExercise.copy(supersetGroupId = nextGroup),
                                            )
                                        }
                                    },
                                    onOpenRestPicker = { restPickerTarget = exWithSets.workoutExercise },
                                    onSwapExercise = { swapTarget = exWithSets },
                                    onRemoveExercise = {
                                        scope.launch { container.workoutRepo.deleteWorkoutExercise(exWithSets.workoutExercise.id) }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Dialogs & Sheets
    pickerPhase?.let { phase ->
        ExercisePickerSheet(
            exercises = allExercises,
            initialPhaseFilter = phase,
            onSelect = { ex ->
                scope.launch {
                    w?.let {
                        container.workoutRepo.addExerciseToWorkout(it.workout.id, ex, phase, if (phase == WorkoutPhase.MAIN) 3 else 2)
                    }
                }
                pickerPhase = null
            },
            onDismiss = { pickerPhase = null },
        )
    }

    swapTarget?.let { target ->
        ExercisePickerSheet(
            exercises = allExercises,
            initialPhaseFilter = target.workoutExercise.phase,
            onSelect = { newEx ->
                scope.launch {
                    container.workoutRepo.upsertWorkoutExercise(
                        target.workoutExercise.copy(exerciseId = newEx.id),
                    )
                }
                swapTarget = null
            },
            onDismiss = { swapTarget = null },
        )
    }

    presetPickerPhase?.let { phase ->
        MobilityPresetPickerDialog(
            presets = mobilityPresets,
            phase = phase,
            onSelect = { preset ->
                scope.launch { w?.let { container.workoutRepo.applyMobilityPresetToWorkout(it.workout.id, preset) } }
                presetPickerPhase = null
            },
            onDismiss = { presetPickerPhase = null },
        )
    }

    plateCalcTarget?.let { (wtKg, unit) ->
        PlateCalculatorDialog(
            initialWeightKg = wtKg,
            unit = unit,
            prefs = prefs,
            onDismiss = { plateCalcTarget = null },
        )
    }

    warmupGenTarget?.let { exWithSets ->
        val unit = UnitConverter.effectiveWeightUnit(exWithSets.exercise, prefs, exWithSets.workoutExercise.unitOverride)
        val workingKg = exWithSets.sets.firstOrNull { it.setType == SetType.NORMAL && (it.weightKg ?: 0.0) > 0 }?.weightKg ?: 60.0
        WarmupGeneratorDialog(
            exerciseName = exWithSets.exercise.name,
            initialWorkingWeightKg = workingKg,
            unit = unit,
            prefs = prefs,
            onInsertSets = { generated ->
                scope.launch {
                    val now = System.currentTimeMillis()
                    val shifted = exWithSets.sets.map { it.copy(setOrder = it.setOrder + generated.size) }
                    val newSets = generated.mapIndexed { idx, g ->
                        WorkoutSet(
                            id = UUID.randomUUID().toString(),
                            workoutExerciseId = exWithSets.workoutExercise.id,
                            setOrder = idx,
                            setType = SetType.WARMUP,
                            weightKg = g.weightKg,
                            reps = g.reps,
                            updatedAtEpochMs = now,
                        )
                    }
                    container.workoutRepo.upsertWorkoutSets(newSets + shifted)
                }
                warmupGenTarget = null
            },
            onDismiss = { warmupGenTarget = null },
        )
    }

    holdTimerTarget?.let { (exWithSets, set) ->
        HoldTimerDialog(
            exerciseName = exWithSets.exercise.name,
            durationSeconds = set.durationSeconds ?: 30,
            perSide = set.perSide,
            phase = exWithSets.workoutExercise.phase,
            onComplete = { actualSec ->
                scope.launch {
                    container.workoutRepo.upsertWorkoutSet(
                        set.copy(
                            durationSeconds = actualSec,
                            isCompleted = true,
                            completedAtEpochMs = System.currentTimeMillis(),
                        ),
                    )
                }
                holdTimerTarget = null
            },
            onDismiss = { holdTimerTarget = null },
        )
    }

    noteEditExercise?.let { ex ->
        var noteText by remember { mutableStateOf(ex.pinnedNote) }
        AlertDialog(
            onDismissRequest = { noteEditExercise = null },
            title = { Text("Pinned Note — ${ex.name}") },
            text = {
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text("Carries over every session (e.g. seat #4, pin #6)") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(onClick = {
                    scope.launch { container.exerciseRepo.setPinnedNote(ex.id, noteText.trim()) }
                    noteEditExercise = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { noteEditExercise = null }) { Text("Cancel") } },
        )
    }

    restPickerTarget?.let { we ->
        AlertDialog(
            onDismissRequest = { restPickerTarget = null },
            title = { Text("Rest Timer Duration") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0, 30, 45, 60, 90, 120, 150, 180, 240).forEach { sec ->
                        TextButton(
                            onClick = {
                                scope.launch { container.workoutRepo.upsertWorkoutExercise(we.copy(restSeconds = sec)) }
                                restPickerTarget = null
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(if (sec == 0) "Off" else UnitConverter.formatDuration(sec))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { restPickerTarget = null }) { Text("Close") } },
        )
    }

    if (showDiscardConfirm && w != null) {
        AlertDialog(
            onDismissRequest = { showDiscardConfirm = false },
            title = { Text("Discard workout?") },
            text = { Text("All sets logged in this session will be deleted permanently.") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = PureLiftColors.DangerRed),
                    onClick = {
                        scope.launch {
                            container.restTimer.skip()
                            container.workoutRepo.discardWorkout(w.workout.id)
                            showDiscardConfirm = false
                            onExit()
                        }
                    },
                ) { Text("Discard") }
            },
            dismissButton = { TextButton(onClick = { showDiscardConfirm = false }) { Text("Cancel") } },
        )
    }

    finishedSummary?.let { (done, hits, drifted) ->
        AlertDialog(
            onDismissRequest = { },
            title = { Text("Workout Complete!") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(done.workout.title, style = MaterialTheme.typography.titleMedium)
                    Text("Duration: ${UnitConverter.formatDuration(done.workout.totalDurationSeconds.toInt())}")
                    Text("Working Volume: ${UnitConverter.formatVolume(done.workingVolumeKg, prefs.defaultWeightUnit)}")
                    Text("Working Sets: ${done.workingSetsCount}")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            if (done.workout.warmupCompleted) "Warm-up ✓" else "Warm-up —",
                            color = if (done.workout.warmupCompleted) PureLiftColors.WarmupOrange else MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelMedium,
                        )
                        Text(
                            if (done.workout.cooldownCompleted) "Cool-down ✓" else "Cool-down —",
                            color = if (done.workout.cooldownCompleted) PureLiftColors.CooldownViolet else MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                    if (liveKcal != null || done.workout.avgHeartRateBpm != null) {
                        Text(
                            "Watch Ultra: ${done.workout.avgHeartRateBpm?.let { "Avg $it bpm" } ?: ""} ${liveKcal?.let { "• ${it.toInt()} kcal" } ?: ""}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    if (hits.isNotEmpty()) {
                        Text("${hits.size} Personal Record(s)!", color = PureLiftColors.Amber, fontWeight = FontWeight.Bold)
                        hits.take(4).forEach { hit ->
                            Text("• ${hit.exerciseName} (${hit.prType.label})", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    hcSyncStatus?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = PureLiftColors.Emerald)
                    }
                    if (drifted && done.workout.routineId != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable { updateRoutineChecked = !updateRoutineChecked },
                        ) {
                            Checkbox(checked = updateRoutineChecked, onCheckedChange = { updateRoutineChecked = it })
                            Text("Update Routine with today's changes", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            if (drifted && updateRoutineChecked && done.workout.routineId != null) {
                                container.routineRepo.updateRoutineFromWorkout(done.workout.routineId!!, done)
                            }
                            finishedSummary = null
                            onExit()
                        }
                    },
                ) { Text("Done") }
            },
        )
    }
}

@Composable
private fun PhaseSectionHeader(
    phase: WorkoutPhase,
    exerciseCount: Int,
    completedSets: Int,
    totalSets: Int,
    isCollapsed: Boolean,
    onToggleCollapse: () -> Unit,
    onAddExercise: () -> Unit,
    onAutoSuggest: (() -> Unit)?,
    onAttachPreset: (() -> Unit)?,
    onSkipPhase: (() -> Unit)?,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(phaseContainer(phase).copy(alpha = 0.65f))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().clickable { onToggleCollapse() },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PhaseBadge(phase)
            Spacer(Modifier.width(8.dp))
            Text(
                "$exerciseCount items • $completedSets/$totalSets done",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Icon(
                if (isCollapsed) Icons.Default.ExpandMore else Icons.Default.ExpandLess,
                contentDescription = null,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            onAutoSuggest?.let {
                AssistChip(
                    onClick = it,
                    label = { Text("Suggest", style = MaterialTheme.typography.labelSmall) },
                    leadingIcon = { Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(14.dp)) },
                )
            }
            onAttachPreset?.let {
                AssistChip(
                    onClick = it,
                    label = { Text("Preset", style = MaterialTheme.typography.labelSmall) },
                )
            }
            AssistChip(
                onClick = onAddExercise,
                label = { Text("+ Add", style = MaterialTheme.typography.labelSmall) },
            )
            onSkipPhase?.let {
                AssistChip(
                    onClick = it,
                    label = { Text("Skip", style = MaterialTheme.typography.labelSmall) },
                )
            }
        }
    }
}

@Composable
private fun ActiveExerciseCard(
    exWithSets: WorkoutExerciseWithSets,
    unit: WeightUnit,
    effortMetric: EffortMetric,
    previousSets: List<WorkoutSet>,
    onSetUpdated: (WorkoutSet) -> Unit,
    onSetChecked: (WorkoutSet, Boolean) -> Unit,
    onAddSet: () -> Unit,
    onDeleteSet: (WorkoutSet) -> Unit,
    onStartHoldTimer: (WorkoutSet) -> Unit,
    onOpenPlateCalc: () -> Unit,
    onOpenWarmupGen: () -> Unit,
    onEditPinnedNote: () -> Unit,
    onToggleUnit: () -> Unit,
    onToggleSuperset: () -> Unit,
    onOpenRestPicker: () -> Unit,
    onSwapExercise: () -> Unit,
    onRemoveExercise: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val supersetColor = exWithSets.workoutExercise.supersetGroupId?.let {
        PureLiftColors.SupersetPalette[(it - 1).mod(PureLiftColors.SupersetPalette.size)]
    }
    val isDuration = exWithSets.exercise.category == ExerciseCategory.DURATION

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer),
    ) {
        if (supersetColor != null) {
            Box(modifier = Modifier.width(4.dp).height(IntrinsicSize.Max).background(supersetColor))
        }
        Column(modifier = Modifier.weight(1f).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        exWithSets.exercise.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = phaseAccent(exWithSets.workoutExercise.phase),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (exWithSets.exercise.pinnedNote.isNotBlank()) {
                        Text(
                            "📌 ${exWithSets.exercise.pinnedNote}",
                            style = MaterialTheme.typography.bodySmall,
                            color = PureLiftColors.Amber,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Box {
                    IconButton(onClick = { menuExpanded = true }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.MoreVert, contentDescription = "Exercise options")
                    }
                    DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                        if (exWithSets.workoutExercise.phase == WorkoutPhase.MAIN) {
                            DropdownMenuItem(text = { Text("Plate Calculator") }, onClick = { menuExpanded = false; onOpenPlateCalc() })
                            DropdownMenuItem(text = { Text("Warm-up Ramp Generator") }, onClick = { menuExpanded = false; onOpenWarmupGen() })
                        }
                        DropdownMenuItem(text = { Text("Pinned Note") }, onClick = { menuExpanded = false; onEditPinnedNote() })
                        DropdownMenuItem(text = { Text("Switch Unit (${if (unit == WeightUnit.KG) "lb" else "kg"})") }, onClick = { menuExpanded = false; onToggleUnit() })
                        DropdownMenuItem(text = { Text(if (supersetColor == null) "Mark Superset" else "Remove Superset") }, onClick = { menuExpanded = false; onToggleSuperset() })
                        DropdownMenuItem(text = { Text("Rest Timer (${exWithSets.workoutExercise.restSeconds ?: 90}s)") }, onClick = { menuExpanded = false; onOpenRestPicker() })
                        DropdownMenuItem(text = { Text("Swap Exercise") }, onClick = { menuExpanded = false; onSwapExercise() })
                        DropdownMenuItem(
                            text = { Text("Remove", color = PureLiftColors.DangerRed) },
                            onClick = { menuExpanded = false; onRemoveExercise() },
                        )
                    }
                }
            }

            // Table header
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("SET", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(34.dp))
                Text("PREV", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                if (isDuration) {
                    Text("HOLD", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(78.dp), textAlign = TextAlign.Center)
                } else {
                    Text(unit.symbol.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(64.dp), textAlign = TextAlign.Center)
                    Text("REPS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(56.dp), textAlign = TextAlign.Center)
                }
                if (effortMetric != EffortMetric.NONE && exWithSets.workoutExercise.phase == WorkoutPhase.MAIN) {
                    Text(effortMetric.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(40.dp), textAlign = TextAlign.Center)
                }
                Box(modifier = Modifier.width(40.dp))
            }

            exWithSets.sets.sortedBy { it.setOrder }.forEachIndexed { idx, set ->
                val prev = previousSets.getOrNull(idx)
                val rowBg = if (set.isCompleted) PureLiftColors.EmeraldDim.copy(alpha = 0.55f) else Color.Transparent
                var weightText by remember(set.id, set.weightKg, unit) {
                    mutableStateOf(set.weightKg?.let { UnitConverter.formatWeight(it, unit) }.orEmpty())
                }
                var repsText by remember(set.id, set.reps) {
                    mutableStateOf(set.reps?.toString().orEmpty())
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(rowBg)
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Set type badge (tap cycles N -> W -> D -> F)
                    val badgeText = if (set.setType == SetType.NORMAL) "${idx + 1}" else set.setType.badge
                    val badgeColor = when (set.setType) {
                        SetType.WARMUP -> PureLiftColors.WarmupOrange
                        SetType.DROP -> PureLiftColors.CooldownViolet
                        SetType.FAILURE -> PureLiftColors.DangerRed
                        SetType.NORMAL -> MaterialTheme.colorScheme.onSurface
                    }
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .clickable {
                                val nextType = SetType.entries[(set.setType.ordinal + 1) % SetType.entries.size]
                                onSetUpdated(set.copy(setType = nextType))
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(badgeText, color = badgeColor, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                    }
                    Spacer(Modifier.width(6.dp))

                    // Previous session ghost value
                    val prevLabel = when {
                        prev != null && isDuration -> "${prev.durationSeconds ?: 0}s"
                        prev != null && prev.weightKg != null -> "${UnitConverter.formatWeight(prev.weightKg!!, unit)}×${prev.reps ?: 0}"
                        set.targetRepsMin != null -> "${set.targetRepsMin}-${set.targetRepsMax ?: set.targetRepsMin}r"
                        set.perSide -> "L/R"
                        else -> "—"
                    }
                    Text(
                        prevLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                    )

                    if (isDuration) {
                        FilledTonalButton(
                            onClick = { onStartHoldTimer(set) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.width(78.dp).height(34.dp),
                        ) {
                            Text(
                                "${set.durationSeconds ?: 30}s" + if (set.perSide) " L/R" else "",
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    } else {
                        CompactNumberInput(
                            value = weightText,
                            onValueChange = { txt ->
                                weightText = txt
                                val v = txt.toDoubleOrNull()
                                onSetUpdated(set.copy(weightKg = v?.let { UnitConverter.weightToKg(it, unit) }))
                            },
                            placeholder = "0",
                            modifier = Modifier.width(60.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        CompactNumberInput(
                            value = repsText,
                            onValueChange = { txt ->
                                repsText = txt
                                onSetUpdated(set.copy(reps = txt.toIntOrNull()))
                            },
                            placeholder = "0",
                            modifier = Modifier.width(52.dp),
                        )
                    }

                    if (effortMetric != EffortMetric.NONE && exWithSets.workoutExercise.phase == WorkoutPhase.MAIN) {
                        Spacer(Modifier.width(4.dp))
                        val effortLabel = if (effortMetric == EffortMetric.RPE) {
                            set.rpe?.let { if (it % 1f == 0f) it.toInt().toString() else it.toString() } ?: "—"
                        } else {
                            set.rir?.toString() ?: "—"
                        }
                        Box(
                            modifier = Modifier
                                .width(36.dp)
                                .height(32.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .clickable {
                                    if (effortMetric == EffortMetric.RPE) {
                                        val next = when {
                                            set.rpe == null -> 7f
                                            set.rpe!! >= 10f -> null
                                            else -> set.rpe!! + 0.5f
                                        }
                                        onSetUpdated(set.copy(rpe = next))
                                    } else {
                                        val next = when {
                                            set.rir == null -> 3
                                            set.rir!! <= 0 -> null
                                            else -> set.rir!! - 1
                                        }
                                        onSetUpdated(set.copy(rir = next))
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(effortLabel, style = MaterialTheme.typography.labelSmall)
                        }
                    }

                    Spacer(Modifier.width(4.dp))
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (set.isCompleted) PureLiftColors.Emerald else MaterialTheme.colorScheme.surfaceContainerHigh)
                            .clickable {
                                if (!set.isCompleted && set.weightKg == null && prev?.weightKg != null) {
                                    onSetUpdated(set.copy(weightKg = prev.weightKg, reps = set.reps ?: prev.reps))
                                }
                                onSetChecked(set, !set.isCompleted)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Default.Check,
                            contentDescription = "Complete set",
                            tint = if (set.isCompleted) Color.Black else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = onAddSet, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add Set")
                }
                if (exWithSets.sets.size > 1) {
                    TextButton(
                        onClick = { onDeleteSet(exWithSets.sets.last()) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    ) {
                        Text("Remove Last", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactNumberInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .height(32.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (value.isEmpty()) {
            Text(placeholder, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        BasicTextField(
            value = value,
            onValueChange = { onValueChange(it.filter { c -> c.isDigit() || c == '.' }) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            textStyle = TextStyle(
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                fontFeatureSettings = "tnum",
            ),
            cursorBrush = SolidColor(PureLiftColors.ElectricBlue),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
