package com.purelift.app.ui.workout

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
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
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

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

    var headerMenuOpen by remember { mutableStateOf(false) }
    var showEditTitleSheet by remember { mutableStateOf(false) }
    var pickerPhase by remember { mutableStateOf<WorkoutPhase?>(null) }
    var presetPickerPhase by remember { mutableStateOf<WorkoutPhase?>(null) }
    var plateCalcTarget by remember { mutableStateOf<Pair<Double, WeightUnit>?>(null) }
    var warmupGenTarget by remember { mutableStateOf<WorkoutExerciseWithSets?>(null) }
    var holdTimerTarget by remember { mutableStateOf<Pair<WorkoutExerciseWithSets, WorkoutSet>?>(null) }
    var noteEditExercise by remember { mutableStateOf<Exercise?>(null) }
    var restPickerTarget by remember { mutableStateOf<WorkoutExercise?>(null) }
    var swapTarget by remember { mutableStateOf<WorkoutExerciseWithSets?>(null) }
    var prBannerText by remember { mutableStateOf<String?>(null) }
    var showDiscardSheet by remember { mutableStateOf(false) }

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
        Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("No active workout", style = MaterialTheme.typography.titleMedium)
                Button(onClick = onExit, shape = RoundedCornerShape(12.dp)) { Text("Back to Workout Hub") }
            }
        }
        return
    }

    val prBestMap = remember(personalRecords) {
        personalRecords.associate { (it.exerciseId to it.prType) to it.value }
    }

    // Calculate flat index of each phase header for smooth jump navigation
    val phaseItemIndices = remember(w, collapsedPhases.toMap()) {
        val map = mutableMapOf<WorkoutPhase, Int>()
        var cursor = 0
        if (w != null) {
            WorkoutPhase.entries.forEach { phase ->
                map[phase] = cursor
                cursor += 1 // header item
                if (collapsedPhases[phase] != true) {
                    val count = w.exercises.count { it.workoutExercise.phase == phase }
                    cursor += if (count == 0) 1 else count
                }
            }
        }
        map
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            if (w != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                        .statusBarsPadding(),
                ) {
                    // Row 1: Minimize | Tappable Title | Overflow | Finish
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        PureLiftIconCircleButton(
                            icon = Icons.Default.KeyboardArrowDown,
                            contentDescription = "Minimize",
                            size = 38.dp,
                            onClick = onExit,
                        )
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { showEditTitleSheet = true }
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = w.workout.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            Icon(
                                Icons.Default.Edit,
                                contentDescription = "Edit title",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                        Box {
                            PureLiftIconCircleButton(
                                icon = Icons.Default.MoreVert,
                                contentDescription = "Workout options",
                                size = 38.dp,
                                onClick = { headerMenuOpen = true },
                            )
                            DropdownMenu(expanded = headerMenuOpen, onDismissRequest = { headerMenuOpen = false }) {
                                DropdownMenuItem(
                                    text = { Text("Edit Title & Notes") },
                                    leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                                    onClick = { headerMenuOpen = false; showEditTitleSheet = true },
                                )
                                DropdownMenuItem(
                                    text = { Text("Auto-Suggest Mobility") },
                                    leadingIcon = { Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = PureLiftColors.WarmupOrange) },
                                    onClick = {
                                        headerMenuOpen = false
                                        scope.launch {
                                            val rec = SmartMobilityRecommender.recommend(
                                                mainExercises = w.mainExercises.map { it.exercise },
                                                catalog = allExercises,
                                                seed = (System.currentTimeMillis() % 10000).toInt(),
                                            )
                                            container.workoutRepo.replacePhaseDrills(w.workout.id, WorkoutPhase.WARMUP, rec.warmups)
                                            container.workoutRepo.replacePhaseDrills(w.workout.id, WorkoutPhase.COOLDOWN, rec.cooldowns)
                                        }
                                    },
                                )
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text("Discard Workout", color = PureLiftColors.DangerRed) },
                                    leadingIcon = { Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = PureLiftColors.DangerRed) },
                                    onClick = { headerMenuOpen = false; showDiscardSheet = true },
                                )
                            }
                        }
                        Button(
                            onClick = {
                                scope.launch {
                                    triggerLightHaptic(context)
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
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = PureLiftColors.Emerald,
                                contentColor = Color.Black,
                            ),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                            modifier = Modifier.height(38.dp),
                        ) {
                            Text("Finish", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        }
                    }

                    // Row 2: Live Telemetry Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .padding(bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        TelemetryStat("DURATION", UnitConverter.formatDuration(elapsedSeconds), MaterialTheme.colorScheme.primary)
                        TelemetryStat("VOLUME", UnitConverter.formatVolume(w.workingVolumeKg, prefs.defaultWeightUnit), MaterialTheme.colorScheme.onSurface)
                        TelemetryStat("SETS", "${w.workingSetsCount}", MaterialTheme.colorScheme.onSurface)
                        Spacer(Modifier.weight(1f))
                        liveHr?.let { hr ->
                            PureLiftPillBadge(
                                text = "$hr bpm",
                                color = PureLiftColors.DangerRed,
                                containerColor = PureLiftColors.DangerRedDim,
                                icon = Icons.Default.Favorite,
                            )
                        }
                    }

                    // Row 3: Interactive Phase Jump Strip
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                            .padding(bottom = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        WorkoutPhase.entries.forEach { phase ->
                            val phaseExs = w.exercises.filter { it.workoutExercise.phase == phase }
                            val doneCount = phaseExs.sumOf { ex -> ex.sets.count { it.isCompleted } }
                            val totalCount = phaseExs.sumOf { it.sets.size }
                            val isSkipped = (phase == WorkoutPhase.WARMUP && w.workout.warmupSkipped) ||
                                (phase == WorkoutPhase.COOLDOWN && w.workout.cooldownSkipped)
                            val accent = phaseAccent(phase)
                            val allDone = totalCount > 0 && doneCount == totalCount

                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (allDone) PureLiftColors.EmeraldDim else phaseContainer(phase).copy(alpha = 0.55f))
                                    .border(
                                        1.dp,
                                        if (allDone) PureLiftColors.Emerald.copy(alpha = 0.5f) else accent.copy(alpha = 0.3f),
                                        RoundedCornerShape(10.dp),
                                    )
                                    .clickable {
                                        collapsedPhases[phase] = false
                                        val idx = phaseItemIndices[phase] ?: 0
                                        scope.launch { listState.animateScrollToItem(idx) }
                                    }
                                    .padding(horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(if (allDone) PureLiftColors.Emerald else accent),
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = if (isSkipped && totalCount == 0) "${phase.shortLabel} · Skip"
                                    else if (totalCount == 0) phase.shortLabel
                                    else "${phase.shortLabel} $doneCount/$totalCount",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (allDone) PureLiftColors.Emerald else accent,
                                    maxLines = 1,
                                )
                            }
                        }
                    }

                    // Live PR Banner
                    AnimatedVisibility(visible = prBannerText != null) {
                        prBannerText?.let { banner ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(PureLiftColors.AmberDim)
                                    .padding(horizontal = 16.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = PureLiftColors.Amber, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(banner, color = PureLiftColors.Amber, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }

                    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
                }
            }
        },
        bottomBar = {
            if (restTimer.isRunning) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                        .navigationBarsPadding(),
                ) {
                    val total = restTimer.totalSeconds.coerceAtLeast(1).toFloat()
                    PureLiftProgressBar(
                        progress = (restTimer.remainingSeconds / total).coerceIn(0f, 1f),
                        color = PureLiftColors.Amber,
                        trackColor = PureLiftColors.AmberDim,
                        height = 4.dp,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Default.Timer, contentDescription = null, tint = PureLiftColors.Amber, modifier = Modifier.size(22.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                UnitConverter.formatDuration(restTimer.remainingSeconds),
                                color = PureLiftColors.Amber,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                            )
                            Text(
                                restTimer.label,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        RestDockButton("−15s") { container.restTimer.adjust(-15) }
                        RestDockButton("+15s") { container.restTimer.adjust(15) }
                        Button(
                            onClick = { container.restTimer.skip() },
                            colors = ButtonDefaults.buttonColors(containerColor = PureLiftColors.Amber, contentColor = Color.Black),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                            modifier = Modifier.height(38.dp),
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Text("Skip", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        if (w != null) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(top = 12.dp, bottom = 120.dp),
            ) {
                WorkoutPhase.entries.forEach { phase ->
                    val phaseExercises = w.exercises
                        .filter { it.workoutExercise.phase == phase }
                        .sortedBy { it.workoutExercise.sortOrder }
                    val isCollapsed = collapsedPhases[phase] == true

                    item(key = "phase_header_${phase.name}") {
                        PhaseSectionHeader(
                            phase = phase,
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
                                PureLiftCard(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                    cornerRadius = 14.dp,
                                    contentPadding = PaddingValues(14.dp),
                                ) {
                                    if (phase == WorkoutPhase.MAIN) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(
                                                "Add strength exercises to start logging.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.weight(1f),
                                            )
                                            Spacer(Modifier.width(10.dp))
                                            FilledTonalButton(
                                                onClick = { pickerPhase = WorkoutPhase.MAIN },
                                                shape = RoundedCornerShape(10.dp),
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                                modifier = Modifier.height(36.dp),
                                            ) {
                                                Text("+ Add")
                                            }
                                        }
                                    } else {
                                        Text(
                                            "Auto-pick ${phase.label.lowercase()} drills tailored to today's muscles, or attach a saved preset.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Spacer(Modifier.height(10.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            FilledTonalButton(
                                                onClick = {
                                                    scope.launch {
                                                        val rec = SmartMobilityRecommender.recommend(
                                                            mainExercises = w.mainExercises.map { it.exercise },
                                                            catalog = allExercises,
                                                            seed = (System.currentTimeMillis() % 10000).toInt(),
                                                        )
                                                        val drills = if (phase == WorkoutPhase.WARMUP) rec.warmups else rec.cooldowns
                                                        container.workoutRepo.replacePhaseDrills(w.workout.id, phase, drills)
                                                    }
                                                },
                                                modifier = Modifier.weight(1f).height(38.dp),
                                                shape = RoundedCornerShape(10.dp),
                                                colors = ButtonDefaults.filledTonalButtonColors(
                                                    containerColor = phaseContainer(phase),
                                                    contentColor = phaseAccent(phase),
                                                ),
                                            ) {
                                                Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("Suggest", style = MaterialTheme.typography.labelLarge)
                                            }
                                            OutlinedButton(
                                                onClick = { presetPickerPhase = phase },
                                                modifier = Modifier.weight(1f).height(38.dp),
                                                shape = RoundedCornerShape(10.dp),
                                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                            ) {
                                                Text("Presets", color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelLarge)
                                            }
                                        }
                                    }
                                }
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
                                        triggerLightHaptic(context)
                                        scope.launch {
                                            val updated = set.copy(
                                                isCompleted = newChecked,
                                                completedAtEpochMs = if (newChecked) System.currentTimeMillis() else null,
                                            )
                                            container.workoutRepo.upsertWorkoutSet(updated)
                                            if (newChecked) {
                                                if (exWithSets.workoutExercise.phase == WorkoutPhase.MAIN && set.setType != SetType.WARMUP) {
                                                    val wt = updated.weightKg ?: 0.0
                                                    val rp = updated.reps ?: 0
                                                    val prev1Rm = prBestMap[exWithSets.exercise.id to PrType.ESTIMATED_1RM]
                                                    val cur1Rm = PrCalculator.epley1Rm(wt, rp)
                                                    if (wt > 0 && rp > 0 && (prev1Rm == null || cur1Rm > prev1Rm + 1e-6)) {
                                                        pulseHaptic(context, strong = true)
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

    // Bottom Sheets
    if (showEditTitleSheet && w != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var titleDraft by remember(w.workout.id, showEditTitleSheet) { mutableStateOf(w.workout.title) }
        var notesDraft by remember(w.workout.id, showEditTitleSheet) { mutableStateOf(w.workout.notes) }
        ModalBottomSheet(
            onDismissRequest = { showEditTitleSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Workout Details", style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(
                    value = titleDraft,
                    onValueChange = { titleDraft = it },
                    label = { Text("Workout Title") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = notesDraft,
                    onValueChange = { notesDraft = it },
                    label = { Text("Session Notes") },
                    minLines = 2,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = {
                        scope.launch {
                            container.workoutRepo.upsertWorkoutHeader(
                                w.workout.copy(
                                    title = titleDraft.trim().ifBlank { w.workout.title },
                                    notes = notesDraft.trim(),
                                ),
                            )
                        }
                        showEditTitleSheet = false
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                ) { Text("Save Details", fontWeight = FontWeight.SemiBold) }
            }
        }
    }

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
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var noteText by remember(ex.id) { mutableStateOf(ex.pinnedNote) }
        ModalBottomSheet(
            onDismissRequest = { noteEditExercise = null },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Pinned Note", style = MaterialTheme.typography.titleLarge)
                Text(ex.name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text("Seat setting, cues, grip width…") },
                    minLines = 3,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = {
                        scope.launch { container.exerciseRepo.setPinnedNote(ex.id, noteText.trim()) }
                        noteEditExercise = null
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                ) { Text("Save Pinned Note", fontWeight = FontWeight.SemiBold) }
            }
        }
    }

    restPickerTarget?.let { we ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val presets = listOf(0, 30, 45, 60, 90, 120, 150, 180, 240)
        ModalBottomSheet(
            onDismissRequest = { restPickerTarget = null },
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
                Text("Rest Timer Duration", style = MaterialTheme.typography.titleLarge)
                presets.chunked(3).forEach { row ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { sec ->
                            val selected = (we.restSeconds ?: prefs.defaultRestSeconds) == sec
                            val shape = RoundedCornerShape(12.dp)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clip(shape)
                                    .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer)
                                    .border(
                                        1.dp,
                                        if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                        shape,
                                    )
                                    .clickable {
                                        scope.launch { container.workoutRepo.upsertWorkoutExercise(we.copy(restSeconds = sec)) }
                                        restPickerTarget = null
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    if (sec == 0) "Off" else UnitConverter.formatDuration(sec),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDiscardSheet && w != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showDiscardSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Discard this workout?", style = MaterialTheme.typography.titleLarge)
                Text(
                    "All sets logged during this session will be deleted permanently.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = {
                        scope.launch {
                            container.restTimer.skip()
                            container.workoutRepo.discardWorkout(w.workout.id)
                            showDiscardSheet = false
                            onExit()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PureLiftColors.DangerRed, contentColor = Color.White),
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                ) { Text("Discard Workout", fontWeight = FontWeight.Bold) }
                OutlinedButton(
                    onClick = { showDiscardSheet = false },
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                ) { Text("Keep Training", color = MaterialTheme.colorScheme.onSurface) }
            }
        }
    }

    finishedSummary?.let { (done, hits, drifted) ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { },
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
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .clip(CircleShape)
                        .background(PureLiftColors.EmeraldDim),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = PureLiftColors.Emerald, modifier = Modifier.size(32.dp))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Workout Complete!", style = MaterialTheme.typography.headlineSmall)
                    Text(done.workout.title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                // 2x2 Summary Metrics Grid
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SummaryMetricTile("Duration", UnitConverter.formatDuration(done.workout.totalDurationSeconds.toInt()), MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                    SummaryMetricTile("Volume", UnitConverter.formatVolume(done.workingVolumeKg, prefs.defaultWeightUnit), PureLiftColors.Emerald, Modifier.weight(1f))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SummaryMetricTile("Working Sets", "${done.workingSetsCount}", MaterialTheme.colorScheme.onSurface, Modifier.weight(1f))
                    SummaryMetricTile(
                        "PRs Hit",
                        "${hits.size}",
                        if (hits.isNotEmpty()) PureLiftColors.Amber else MaterialTheme.colorScheme.onSurfaceVariant,
                        Modifier.weight(1f),
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PureLiftPillBadge(
                        if (done.workout.warmupCompleted) "Warm-up ✓" else "Warm-up —",
                        if (done.workout.warmupCompleted) PureLiftColors.WarmupOrange else MaterialTheme.colorScheme.onSurfaceVariant,
                        if (done.workout.warmupCompleted) PureLiftColors.WarmupOrangeDim else MaterialTheme.colorScheme.surfaceContainerHigh,
                    )
                    PureLiftPillBadge(
                        if (done.workout.cooldownCompleted) "Cool-down ✓" else "Cool-down —",
                        if (done.workout.cooldownCompleted) PureLiftColors.CooldownViolet else MaterialTheme.colorScheme.onSurfaceVariant,
                        if (done.workout.cooldownCompleted) PureLiftColors.CooldownVioletDim else MaterialTheme.colorScheme.surfaceContainerHigh,
                    )
                    if (done.workout.avgHeartRateBpm != null || liveKcal != null) {
                        PureLiftPillBadge(
                            listOfNotNull(
                                done.workout.avgHeartRateBpm?.let { "♥ $it" },
                                liveKcal?.let { "${it.toInt()} kcal" },
                            ).joinToString(" · "),
                            PureLiftColors.DangerRed,
                            PureLiftColors.DangerRedDim,
                        )
                    }
                }

                if (hits.isNotEmpty()) {
                    PureLiftCard(
                        containerColor = PureLiftColors.AmberDim.copy(alpha = 0.65f),
                        borderColor = PureLiftColors.Amber.copy(alpha = 0.45f),
                        cornerRadius = 12.dp,
                        contentPadding = PaddingValues(12.dp),
                    ) {
                        hits.take(4).forEach { hit ->
                            Text(
                                "🏆 ${hit.exerciseName} · ${hit.prType.label}",
                                style = MaterialTheme.typography.labelMedium,
                                color = PureLiftColors.Amber,
                            )
                        }
                    }
                }

                hcSyncStatus?.let {
                    PureLiftPillBadge(it, PureLiftColors.Emerald, PureLiftColors.EmeraldDim)
                }

                if (drifted && done.workout.routineId != null) {
                    PureLiftCard(
                        onClick = { updateRoutineChecked = !updateRoutineChecked },
                        cornerRadius = 12.dp,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("Update routine with today's changes", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            Switch(checked = updateRoutineChecked, onCheckedChange = { updateRoutineChecked = it })
                        }
                    }
                }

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
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(12.dp),
                ) { Text("Done", fontWeight = FontWeight.Bold) }
            }
        }
    }
}

@Composable
private fun TelemetryStat(label: String, value: String, valueColor: Color) {
    Column {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 10.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            value,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = valueColor,
        )
    }
}

@Composable
private fun SummaryMetricTile(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    PureLiftCard(
        modifier = modifier,
        cornerRadius = 12.dp,
        contentPadding = PaddingValues(12.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(2.dp))
        Text(value, style = MaterialTheme.typography.titleLarge, color = accent, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun RestDockButton(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .height(38.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun PhaseSectionHeader(
    phase: WorkoutPhase,
    completedSets: Int,
    totalSets: Int,
    isCollapsed: Boolean,
    onToggleCollapse: () -> Unit,
    onAddExercise: () -> Unit,
    onAutoSuggest: (() -> Unit)?,
    onAttachPreset: (() -> Unit)?,
    onSkipPhase: (() -> Unit)?,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val hasMoreActions = onAutoSuggest != null || onAttachPreset != null || onSkipPhase != null

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .border(1.dp, phaseAccent(phase).copy(alpha = 0.28f), RoundedCornerShape(12.dp))
            .clickable { onToggleCollapse() }
            .padding(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        PhaseBadge(phase)
        Text(
            if (totalSets == 0) "Empty" else "$completedSets/$totalSets done",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        TextButton(
            onClick = onAddExercise,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
            modifier = Modifier.height(32.dp),
        ) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp), tint = phaseAccent(phase))
            Spacer(Modifier.width(2.dp))
            Text("Add", style = MaterialTheme.typography.labelMedium, color = phaseAccent(phase))
        }
        if (hasMoreActions) {
            Box {
                IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.MoreVert, contentDescription = "Phase actions", modifier = Modifier.size(18.dp))
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    onAutoSuggest?.let {
                        DropdownMenuItem(
                            text = { Text("Auto-Suggest Drills") },
                            leadingIcon = { Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = phaseAccent(phase)) },
                            onClick = { menuOpen = false; it() },
                        )
                    }
                    onAttachPreset?.let {
                        DropdownMenuItem(
                            text = { Text("Attach Mobility Preset") },
                            leadingIcon = { Icon(Icons.Default.SelfImprovement, contentDescription = null) },
                            onClick = { menuOpen = false; it() },
                        )
                    }
                    onSkipPhase?.let {
                        DropdownMenuItem(
                            text = { Text("Skip ${phase.label}") },
                            leadingIcon = { Icon(Icons.Default.FastForward, contentDescription = null) },
                            onClick = { menuOpen = false; it() },
                        )
                    }
                }
            }
        }
        Icon(
            if (isCollapsed) Icons.Default.ExpandMore else Icons.Default.ExpandLess,
            contentDescription = if (isCollapsed) "Expand" else "Collapse",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 2.dp),
        )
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
    val accent = phaseAccent(exWithSets.workoutExercise.phase)

    PureLiftCard(
        cornerRadius = 16.dp,
        borderColor = supersetColor?.copy(alpha = 0.5f) ?: MaterialTheme.colorScheme.outlineVariant,
        contentPadding = PaddingValues(14.dp),
    ) {
        // Card Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (supersetColor != null) {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .height(28.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(supersetColor),
                )
            }
            Text(
                exWithSets.exercise.name,
                style = MaterialTheme.typography.titleMedium,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            val restSec = exWithSets.workoutExercise.restSeconds ?: 90
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .clickable(onClick = onOpenRestPicker)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    Icon(Icons.Default.Timer, contentDescription = null, modifier = Modifier.size(12.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        if (restSec == 0) "Off" else UnitConverter.formatDuration(restSec),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Box {
                IconButton(onClick = { menuExpanded = true }, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.MoreVert, contentDescription = "Exercise options", modifier = Modifier.size(20.dp))
                }
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    if (exWithSets.workoutExercise.phase == WorkoutPhase.MAIN) {
                        DropdownMenuItem(
                            text = { Text("Plate Calculator") },
                            leadingIcon = { Icon(Icons.Default.Calculate, contentDescription = null) },
                            onClick = { menuExpanded = false; onOpenPlateCalc() },
                        )
                        DropdownMenuItem(
                            text = { Text("Warm-up Ramp Generator") },
                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.TrendingUp, contentDescription = null, tint = PureLiftColors.WarmupOrange) },
                            onClick = { menuExpanded = false; onOpenWarmupGen() },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Pinned Note") },
                        leadingIcon = { Icon(Icons.Default.PushPin, contentDescription = null, tint = PureLiftColors.Amber) },
                        onClick = { menuExpanded = false; onEditPinnedNote() },
                    )
                    DropdownMenuItem(
                        text = { Text("Switch Unit (${if (unit == WeightUnit.KG) "lb" else "kg"})") },
                        leadingIcon = { Icon(Icons.Default.Scale, contentDescription = null) },
                        onClick = { menuExpanded = false; onToggleUnit() },
                    )
                    DropdownMenuItem(
                        text = { Text(if (supersetColor == null) "Mark Superset" else "Remove Superset") },
                        leadingIcon = { Icon(Icons.Default.Link, contentDescription = null) },
                        onClick = { menuExpanded = false; onToggleSuperset() },
                    )
                    DropdownMenuItem(
                        text = { Text("Swap Exercise") },
                        leadingIcon = { Icon(Icons.Default.SwapHoriz, contentDescription = null) },
                        onClick = { menuExpanded = false; onSwapExercise() },
                    )
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text("Remove Exercise", color = PureLiftColors.DangerRed) },
                        leadingIcon = { Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = PureLiftColors.DangerRed) },
                        onClick = { menuExpanded = false; onRemoveExercise() },
                    )
                }
            }
        }

        if (exWithSets.exercise.pinnedNote.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(PureLiftColors.AmberDim.copy(alpha = 0.65f))
                    .clickable(onClick = onEditPinnedNote)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Default.PushPin, contentDescription = null, tint = PureLiftColors.Amber, modifier = Modifier.size(13.dp))
                Text(
                    exWithSets.exercise.pinnedNote,
                    style = MaterialTheme.typography.labelSmall,
                    color = PureLiftColors.Amber,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        // Column Headers
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("SET", style = MaterialTheme.typography.labelSmall, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(34.dp), textAlign = TextAlign.Center)
            Text("PREV", style = MaterialTheme.typography.labelSmall, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            if (isDuration) {
                Text("HOLD", style = MaterialTheme.typography.labelSmall, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(104.dp), textAlign = TextAlign.Center)
            } else {
                Text(unit.symbol.uppercase(), style = MaterialTheme.typography.labelSmall, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(68.dp), textAlign = TextAlign.Center)
                Text("REPS", style = MaterialTheme.typography.labelSmall, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(54.dp), textAlign = TextAlign.Center)
            }
            if (effortMetric != EffortMetric.NONE && exWithSets.workoutExercise.phase == WorkoutPhase.MAIN) {
                Text(effortMetric.label, style = MaterialTheme.typography.labelSmall, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(40.dp), textAlign = TextAlign.Center)
            }
            Box(modifier = Modifier.width(40.dp))
        }

        Spacer(Modifier.height(4.dp))

        // Set Rows (44dp+ touch ergonomics)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            exWithSets.sets.sortedBy { it.setOrder }.forEachIndexed { idx, set ->
                val prev = previousSets.getOrNull(idx)
                val rowBg = if (set.isCompleted) PureLiftColors.EmeraldDim.copy(alpha = 0.5f) else Color.Transparent
                var weightText by remember(set.id, set.weightKg, unit) {
                    mutableStateOf(set.weightKg?.let { UnitConverter.formatWeight(it, unit) }.orEmpty())
                }
                var repsText by remember(set.id, set.reps) {
                    mutableStateOf(set.reps?.toString().orEmpty())
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 46.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(rowBg)
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    // Set Type Badge (tap cycles N -> W -> D -> F)
                    val badgeText = if (set.setType == SetType.NORMAL) "${idx + 1}" else set.setType.badge
                    val badgeColor = when (set.setType) {
                        SetType.WARMUP -> PureLiftColors.WarmupOrange
                        SetType.DROP -> PureLiftColors.CooldownViolet
                        SetType.FAILURE -> PureLiftColors.DangerRed
                        SetType.NORMAL -> MaterialTheme.colorScheme.onSurface
                    }
                    val badgeBg = when (set.setType) {
                        SetType.WARMUP -> PureLiftColors.WarmupOrangeDim
                        SetType.DROP -> PureLiftColors.CooldownVioletDim
                        SetType.FAILURE -> PureLiftColors.DangerRedDim
                        SetType.NORMAL -> MaterialTheme.colorScheme.surfaceContainerHigh
                    }
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(badgeBg)
                            .clickable {
                                val nextType = SetType.entries[(set.setType.ordinal + 1) % SetType.entries.size]
                                onSetUpdated(set.copy(setType = nextType))
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(badgeText, color = badgeColor, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                    }

                    // Tappable Previous session ghost value (auto-fills set on tap!)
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
                        color = if (prev != null && !set.isCompleted) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f) else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(6.dp))
                            .then(
                                if (prev != null && !isDuration) {
                                    Modifier.clickable {
                                        onSetUpdated(
                                            set.copy(
                                                weightKg = prev.weightKg ?: set.weightKg,
                                                reps = prev.reps ?: set.reps,
                                            ),
                                        )
                                    }
                                } else Modifier,
                            )
                            .padding(vertical = 6.dp),
                        maxLines = 1,
                    )

                    if (isDuration) {
                        FilledTonalButton(
                            onClick = { onStartHoldTimer(set) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = phaseContainer(exWithSets.workoutExercise.phase),
                                contentColor = accent,
                            ),
                            modifier = Modifier.width(104.dp).height(38.dp),
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(2.dp))
                            Text(
                                "${set.durationSeconds ?: 30}s" + if (set.perSide) " L/R" else "",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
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
                            placeholder = prev?.weightKg?.let { UnitConverter.formatWeight(it, unit) } ?: "0",
                            modifier = Modifier.width(68.dp),
                        )
                        CompactNumberInput(
                            value = repsText,
                            onValueChange = { txt ->
                                repsText = txt
                                onSetUpdated(set.copy(reps = txt.toIntOrNull()))
                            },
                            placeholder = prev?.reps?.toString() ?: "0",
                            modifier = Modifier.width(54.dp),
                        )
                    }

                    if (effortMetric != EffortMetric.NONE && exWithSets.workoutExercise.phase == WorkoutPhase.MAIN) {
                        val effortLabel = if (effortMetric == EffortMetric.RPE) {
                            set.rpe?.let { if (it % 1f == 0f) it.toInt().toString() else it.toString() } ?: "—"
                        } else {
                            set.rir?.toString() ?: "—"
                        }
                        Box(
                            modifier = Modifier
                                .width(40.dp)
                                .height(38.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(9.dp))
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
                            Text(effortLabel, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    val checkScale by animateFloatAsState(
                        targetValue = if (set.isCompleted) 1.06f else 1f,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "checkScale",
                    )
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .scale(checkScale)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (set.isCompleted) PureLiftColors.Emerald else MaterialTheme.colorScheme.surfaceContainerHigh)
                            .border(
                                1.dp,
                                if (set.isCompleted) PureLiftColors.Emerald else MaterialTheme.colorScheme.outline,
                                RoundedCornerShape(10.dp),
                            )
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
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Card Footer
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilledTonalButton(
                onClick = onAddSet,
                modifier = Modifier.weight(1f).height(38.dp),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Add Set", style = MaterialTheme.typography.labelLarge)
            }
            if (exWithSets.sets.size > 1) {
                PureLiftIconCircleButton(
                    icon = Icons.Default.Remove,
                    contentDescription = "Remove last set",
                    size = 38.dp,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    onClick = { onDeleteSet(exWithSets.sets.last()) },
                )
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
    val shape = RoundedCornerShape(9.dp)
    Box(
        modifier = modifier
            .height(38.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (value.isEmpty()) {
            Text(placeholder, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f))
        }
        BasicTextField(
            value = value,
            onValueChange = { onValueChange(it.filter { c -> c.isDigit() || c == '.' }) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            textStyle = TextStyle(
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                fontFeatureSettings = "tnum",
            ),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
