package com.purelift.app.ui.workout

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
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
import com.purelift.app.ui.theme.JetBrainsMonoFamily
import com.purelift.app.ui.theme.PureLiftColors
import com.purelift.app.ui.theme.SpaceGroteskFamily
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

    val workout by container.workoutRepo.observeActiveWorkout().collectAsState(initial = null)
    val allExercises by container.exerciseRepo.observeAll().collectAsState(initial = emptyList())
    val mobilityPresets by container.routineRepo.observeMobilityPresets().collectAsState(initial = emptyList())
    val prefs by container.prefsRepo.preferences.collectAsState(initial = UserPreferences())
    val restTimer by container.restTimer.state.collectAsState()
    val liveHr by container.wearSync.liveHeartRate.collectAsState()
    val liveKcal by container.wearSync.liveCalories.collectAsState()
    val personalRecords by container.analyticsRepo.observePersonalRecords().collectAsState(initial = emptyList())

    var elapsedSeconds by remember { mutableIntStateOf(0) }
    var activePhase by remember { mutableStateOf<WorkoutPhase?>(null) }
    var focusedExerciseId by remember { mutableStateOf<String?>(null) }
    var focusedSetIdx by remember { mutableIntStateOf(0) }
    val previousSetsMap = remember { mutableStateMapOf<String, List<WorkoutSet>>() }

    var headerMenuOpen by remember { mutableStateOf(false) }
    var exMenuOpen by remember { mutableStateOf(false) }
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

    // Keep activePhase and focusedExerciseId cleanly synchronized with the live workout
    val orderedAll = remember(w?.exercises) {
        w?.exercises?.sortedWith(compareBy({ it.workoutExercise.phase.ordinal }, { it.workoutExercise.sortOrder })).orEmpty()
    }

    LaunchedEffect(orderedAll.map { it.workoutExercise.id }) {
        if (activePhase == null) {
            val firstIncomplete = orderedAll.firstOrNull { ex -> ex.sets.any { !it.isCompleted } } ?: orderedAll.firstOrNull()
            activePhase = firstIncomplete?.workoutExercise?.phase ?: WorkoutPhase.MAIN
        }
        val curExists = orderedAll.any { it.workoutExercise.id == focusedExerciseId }
        if (!curExists) {
            val phaseList = orderedAll.filter { it.workoutExercise.phase == activePhase }
            val next = phaseList.firstOrNull { ex -> ex.sets.any { !it.isCompleted } }
                ?: phaseList.firstOrNull()
                ?: orderedAll.firstOrNull()
            focusedExerciseId = next?.workoutExercise?.id
            val nextSet = next?.sets?.sortedBy { it.setOrder }?.indexOfFirst { !it.isCompleted } ?: 0
            focusedSetIdx = nextSet.coerceAtLeast(0)
        }
    }

    if (w == null && finishedSummary == null) {
        Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("No active workout", style = MaterialTheme.typography.titleMedium)
                Button(onClick = onExit, shape = RoundedCornerShape(999.dp)) { Text("Back to Hub") }
            }
        }
        return
    }

    val prBestMap = remember(personalRecords) {
        personalRecords.associate { (it.exerciseId to it.prType) to it.value }
    }

    val currentPhase = activePhase ?: WorkoutPhase.MAIN
    val phaseExercises = remember(orderedAll, currentPhase) {
        orderedAll.filter { it.workoutExercise.phase == currentPhase }
    }
    val focusedEx = remember(phaseExercises, focusedExerciseId) {
        phaseExercises.firstOrNull { it.workoutExercise.id == focusedExerciseId } ?: phaseExercises.firstOrNull()
    }
    val sortedSets = remember(focusedEx?.sets) {
        focusedEx?.sets?.sortedBy { it.setOrder }.orEmpty()
    }
    val clampedSetIdx = focusedSetIdx.coerceIn(0, (sortedSets.size - 1).coerceAtLeast(0))
    val currentSet = sortedSets.getOrNull(clampedSetIdx)

    val phaseProgress = remember(orderedAll) {
        WorkoutPhase.entries.associateWith { phase ->
            val list = orderedAll.filter { it.workoutExercise.phase == phase }
            val total = list.sumOf { it.sets.size }
            if (total == 0) 0f else list.sumOf { ex -> ex.sets.count { it.isCompleted } }.toFloat() / total
        }
    }

    fun selectPhase(phase: WorkoutPhase) {
        activePhase = phase
        val list = orderedAll.filter { it.workoutExercise.phase == phase }
        val next = list.firstOrNull { ex -> ex.sets.any { !it.isCompleted } } ?: list.firstOrNull()
        focusedExerciseId = next?.workoutExercise?.id
        focusedSetIdx = next?.sets?.sortedBy { it.setOrder }?.indexOfFirst { !it.isCompleted }?.coerceAtLeast(0) ?: 0
    }

    fun selectExercise(ex: WorkoutExerciseWithSets) {
        activePhase = ex.workoutExercise.phase
        focusedExerciseId = ex.workoutExercise.id
        focusedSetIdx = ex.sets.sortedBy { it.setOrder }.indexOfFirst { !it.isCompleted }.coerceAtLeast(0)
    }

    fun completeAndAdvance(ex: WorkoutExerciseWithSets, set: WorkoutSet, wasChecked: Boolean) {
        triggerLightHaptic(context)
        val newChecked = !wasChecked
        val prev = previousSetsMap[ex.exercise.id]?.getOrNull(clampedSetIdx)
        val effectiveUnit = UnitConverter.effectiveWeightUnit(ex.exercise, prefs, ex.workoutExercise.unitOverride)
        val updated = set.copy(
            weightKg = if (newChecked && set.weightKg == null) prev?.weightKg else set.weightKg,
            reps = if (newChecked && set.reps == null) prev?.reps else set.reps,
            isCompleted = newChecked,
            completedAtEpochMs = if (newChecked) System.currentTimeMillis() else null,
        )
        scope.launch {
            container.workoutRepo.upsertWorkoutSet(updated)
            if (newChecked) {
                if (ex.workoutExercise.phase == WorkoutPhase.MAIN && updated.setType != SetType.WARMUP) {
                    val wt = updated.weightKg ?: 0.0
                    val rp = updated.reps ?: 0
                    val prev1Rm = prBestMap[ex.exercise.id to PrType.ESTIMATED_1RM]
                    val cur1Rm = PrCalculator.epley1Rm(wt, rp)
                    if (wt > 0 && rp > 0 && (prev1Rm == null || cur1Rm > prev1Rm + 1e-6)) {
                        pulseHaptic(context, strong = true)
                        prBannerText = "PR! ${ex.exercise.name}: Est. 1RM ${UnitConverter.formatWeight(cur1Rm, effectiveUnit, true)}"
                    }
                }
                if (prefs.autoStartRestTimer) {
                    val restSec = ex.workoutExercise.restSeconds ?: prefs.defaultRestSeconds
                    if (restSec > 0) container.restTimer.start(restSec, ex.exercise.name)
                }
                // Advance focus cleanly to next incomplete set, or next incomplete exercise
                val curSets = ex.sets.sortedBy { it.setOrder }.map { if (it.id == set.id) updated else it }
                val nextIncompleteSet = curSets.indexOfFirst { !it.isCompleted }
                if (nextIncompleteSet >= 0) {
                    focusedSetIdx = nextIncompleteSet
                } else {
                    val nextEx = orderedAll.firstOrNull { other ->
                        other.workoutExercise.id != ex.workoutExercise.id &&
                            other.workoutExercise.phase.ordinal >= ex.workoutExercise.phase.ordinal &&
                            other.sets.any { !it.isCompleted }
                    }
                    if (nextEx != null) {
                        selectExercise(nextEx)
                    }
                }
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            if (w != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.background)
                        .statusBarsPadding()
                        .padding(horizontal = 20.dp),
                ) {
                    Spacer(Modifier.height(8.dp))
                    // Row 1: Minimize | PureLift / Title | Monospace Elapsed Clock | Overflow | Finish
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        PureLiftIconCircleButton(
                            icon = Icons.Default.KeyboardArrowDown,
                            contentDescription = "Minimize",
                            size = 36.dp,
                            onClick = onExit,
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { showEditTitleSheet = true }
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = w.workout.title,
                                style = MaterialTheme.typography.titleLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = buildString {
                                    append(UnitConverter.formatVolume(w.workingVolumeKg, prefs.defaultWeightUnit).uppercase())
                                    append(" · ${w.workingSetsCount} SETS")
                                    liveHr?.let { append(" · ♥ $it") }
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                        Text(
                            text = UnitConverter.formatDuration(elapsedSeconds),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontFeatureSettings = "tnum",
                            ),
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Box {
                            IconButton(onClick = { headerMenuOpen = true }, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Default.MoreVert, contentDescription = "Options", modifier = Modifier.size(20.dp))
                            }
                            DropdownMenu(expanded = headerMenuOpen, onDismissRequest = { headerMenuOpen = false }) {
                                DropdownMenuItem(
                                    text = { Text("Edit Title & Notes") },
                                    leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                                    onClick = { headerMenuOpen = false; showEditTitleSheet = true },
                                )
                                DropdownMenuItem(
                                    text = { Text("Auto-Suggest Mobility") },
                                    leadingIcon = { Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = PureLiftColors.Vermilion) },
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
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                            modifier = Modifier.height(34.dp),
                        ) {
                            Text("Finish", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    // Row 2: Signature 3-Step Swiss Phase Bar
                    SwissPhaseBar(
                        activePhase = currentPhase,
                        phaseProgress = phaseProgress,
                        onSelectPhase = ::selectPhase,
                    )

                    AnimatedVisibility(visible = prBannerText != null) {
                        prBannerText?.let { banner ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(PureLiftColors.Vermilion)
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                Text(banner, color = Color.White, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        },
        bottomBar = {
            // PINNED, NON-DISMISSIBLE MONOLITH REST TIMER DOCK (cannot be dismissed by tapping outside!)
            AnimatedVisibility(visible = restTimer.isRunning) {
                Surface(
                    color = PureLiftColors.MonolithBlack,
                    contentColor = PureLiftColors.MonolithText,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
                        val total = restTimer.totalSeconds.coerceAtLeast(1).toFloat()
                        val fraction = (restTimer.remainingSeconds / total).coerceIn(0f, 1f)
                        PureLiftProgressBar(
                            progress = fraction,
                            color = PureLiftColors.Vermilion,
                            trackColor = PureLiftColors.MonolithSurface,
                            height = 3.dp,
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    drawArc(
                                        color = PureLiftColors.MonolithBorder,
                                        startAngle = -90f,
                                        sweepAngle = 360f,
                                        useCenter = false,
                                        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
                                    )
                                    drawArc(
                                        color = PureLiftColors.Vermilion,
                                        startAngle = -90f,
                                        sweepAngle = 360f * fraction,
                                        useCenter = false,
                                        style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round),
                                    )
                                }
                                Icon(Icons.Default.Timer, contentDescription = null, tint = PureLiftColors.Vermilion, modifier = Modifier.size(16.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    UnitConverter.formatDuration(restTimer.remainingSeconds),
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = PureLiftColors.MonolithText,
                                )
                                Text(
                                    "REST · ${restTimer.label.uppercase()}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PureLiftColors.MonolithMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            RestDockPill("−15") { container.restTimer.adjust(-15) }
                            RestDockPill("+15") { container.restTimer.adjust(15) }
                            Button(
                                onClick = {
                                    triggerLightHaptic(context)
                                    container.restTimer.skip()
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = PureLiftColors.Vermilion,
                                    contentColor = Color.White,
                                ),
                                shape = RoundedCornerShape(999.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                                modifier = Modifier.height(38.dp),
                            ) {
                                Text("Skip", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        if (w != null) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 120.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // OPTION A · FOCUS CARD (Jet-Black Monolith Card)
                item(key = "focus_card") {
                    if (focusedEx == null || currentSet == null) {
                        // Empty phase onboarding card
                        PureLiftCard(cornerRadius = 22.dp, contentPadding = PaddingValues(20.dp)) {
                            Text(
                                "0${currentPhase.ordinal + 1} · ${currentPhase.label.uppercase()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                if (currentPhase == WorkoutPhase.MAIN) "Add your first lift" else "No ${currentPhase.label.lowercase()} drills yet",
                                style = MaterialTheme.typography.headlineSmall,
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                if (currentPhase == WorkoutPhase.MAIN) "Pick an exercise from the library to start logging sets."
                                else "Auto-generate drills matched to today's muscles, attach a preset, or skip this phase.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(14.dp))
                            if (currentPhase != WorkoutPhase.MAIN) {
                                Button(
                                    onClick = {
                                        scope.launch {
                                            val rec = SmartMobilityRecommender.recommend(
                                                mainExercises = w.mainExercises.map { it.exercise },
                                                catalog = allExercises,
                                                seed = (System.currentTimeMillis() % 10000).toInt(),
                                            )
                                            val drills = if (currentPhase == WorkoutPhase.WARMUP) rec.warmups else rec.cooldowns
                                            container.workoutRepo.replacePhaseDrills(w.workout.id, currentPhase, drills)
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth().height(46.dp),
                                    shape = RoundedCornerShape(999.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = PureLiftColors.Vermilion, contentColor = Color.White),
                                ) {
                                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Auto-Suggest ${currentPhase.label}", fontWeight = FontWeight.Bold)
                                }
                                Spacer(Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = { presetPickerPhase = currentPhase },
                                        modifier = Modifier.weight(1f).height(42.dp),
                                        shape = RoundedCornerShape(999.dp),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    ) { Text("Presets", color = MaterialTheme.colorScheme.onBackground) }
                                    OutlinedButton(
                                        onClick = { pickerPhase = currentPhase },
                                        modifier = Modifier.weight(1f).height(42.dp),
                                        shape = RoundedCornerShape(999.dp),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    ) { Text("+ Add", color = MaterialTheme.colorScheme.onBackground) }
                                }
                                Spacer(Modifier.height(4.dp))
                                TextButton(
                                    onClick = {
                                        scope.launch {
                                            val updated = if (currentPhase == WorkoutPhase.WARMUP) w.workout.copy(warmupSkipped = true)
                                            else w.workout.copy(cooldownSkipped = true)
                                            container.workoutRepo.upsertWorkoutHeader(updated)
                                            selectPhase(if (currentPhase == WorkoutPhase.WARMUP) WorkoutPhase.MAIN else WorkoutPhase.MAIN)
                                        }
                                    },
                                    modifier = Modifier.align(Alignment.CenterHorizontally),
                                ) {
                                    Text("Skip ${currentPhase.label}", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                                }
                            } else {
                                Button(
                                    onClick = { pickerPhase = WorkoutPhase.MAIN },
                                    modifier = Modifier.fillMaxWidth().height(48.dp),
                                    shape = RoundedCornerShape(999.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = PureLiftColors.Vermilion, contentColor = Color.White),
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Add Exercise", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    } else {
                        val effectiveUnit = UnitConverter.effectiveWeightUnit(focusedEx.exercise, prefs, focusedEx.workoutExercise.unitOverride)
                        val isDuration = focusedEx.exercise.category == ExerciseCategory.DURATION
                        val prevSet = previousSetsMap[focusedEx.exercise.id]?.getOrNull(clampedSetIdx)
                        val weightStep = if (effectiveUnit == WeightUnit.KG) 2.5 else 5.0
                        val restSec = focusedEx.workoutExercise.restSeconds ?: prefs.defaultRestSeconds

                        var weightText by remember(currentSet.id, currentSet.weightKg, effectiveUnit) {
                            mutableStateOf(
                                currentSet.weightKg?.let { UnitConverter.formatWeight(it, effectiveUnit) }
                                    ?: prevSet?.weightKg?.let { UnitConverter.formatWeight(it, effectiveUnit) }.orEmpty(),
                            )
                        }
                        var repsText by remember(currentSet.id, currentSet.reps) {
                            mutableStateOf(
                                currentSet.reps?.toString()
                                    ?: prevSet?.reps?.toString().orEmpty(),
                            )
                        }

                        MonolithHeroCard(cornerRadius = 26.dp, contentPadding = PaddingValues(20.dp)) {
                            // Top metadata row inside black card
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    "SET ${clampedSetIdx + 1} OF ${sortedSets.size}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PureLiftColors.MonolithMuted,
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(PureLiftColors.MonolithSurface)
                                        .clickable {
                                            val nextType = SetType.entries[(currentSet.setType.ordinal + 1) % SetType.entries.size]
                                            scope.launch { container.workoutRepo.upsertWorkoutSet(currentSet.copy(setType = nextType)) }
                                        }
                                        .padding(horizontal = 8.dp, vertical = 2.dp),
                                ) {
                                    Text(
                                        currentSet.setType.label.uppercase(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (currentSet.setType == SetType.NORMAL) PureLiftColors.MonolithMuted else PureLiftColors.Vermilion,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                                Spacer(Modifier.weight(1f))
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(PureLiftColors.MonolithSurface)
                                        .clickable { restPickerTarget = focusedEx.workoutExercise }
                                        .padding(horizontal = 8.dp, vertical = 3.dp),
                                ) {
                                    Text(
                                        if (restSec == 0) "NO REST" else "⏱ ${UnitConverter.formatDuration(restSec)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = PureLiftColors.MonolithMuted,
                                    )
                                }
                                Box {
                                    IconButton(onClick = { exMenuOpen = true }, modifier = Modifier.size(28.dp)) {
                                        Icon(Icons.Default.MoreVert, contentDescription = "Exercise options", tint = PureLiftColors.MonolithMuted, modifier = Modifier.size(18.dp))
                                    }
                                    DropdownMenu(expanded = exMenuOpen, onDismissRequest = { exMenuOpen = false }) {
                                        if (focusedEx.workoutExercise.phase == WorkoutPhase.MAIN) {
                                            DropdownMenuItem(
                                                text = { Text("Plate Calculator") },
                                                leadingIcon = { Icon(Icons.Default.Calculate, contentDescription = null) },
                                                onClick = {
                                                    exMenuOpen = false
                                                    val wt = currentSet.weightKg ?: prevSet?.weightKg ?: 0.0
                                                    plateCalcTarget = wt to effectiveUnit
                                                },
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Warm-up Ramp Generator") },
                                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.TrendingUp, contentDescription = null, tint = PureLiftColors.Vermilion) },
                                                onClick = { exMenuOpen = false; warmupGenTarget = focusedEx },
                                            )
                                        }
                                        DropdownMenuItem(
                                            text = { Text("Pinned Note") },
                                            leadingIcon = { Icon(Icons.Default.PushPin, contentDescription = null) },
                                            onClick = { exMenuOpen = false; noteEditExercise = focusedEx.exercise },
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Switch Unit (${if (effectiveUnit == WeightUnit.KG) "lb" else "kg"})") },
                                            leadingIcon = { Icon(Icons.Default.Scale, contentDescription = null) },
                                            onClick = {
                                                exMenuOpen = false
                                                scope.launch {
                                                    val next = if (effectiveUnit == WeightUnit.KG) WeightUnit.LB else WeightUnit.KG
                                                    container.workoutRepo.upsertWorkoutExercise(focusedEx.workoutExercise.copy(unitOverride = next))
                                                }
                                            },
                                        )
                                        DropdownMenuItem(
                                            text = { Text(if (focusedEx.workoutExercise.supersetGroupId == null) "Mark Superset" else "Remove Superset") },
                                            leadingIcon = { Icon(Icons.Default.Link, contentDescription = null) },
                                            onClick = {
                                                exMenuOpen = false
                                                scope.launch {
                                                    val nextGroup = if (focusedEx.workoutExercise.supersetGroupId == null) 1 else null
                                                    container.workoutRepo.upsertWorkoutExercise(focusedEx.workoutExercise.copy(supersetGroupId = nextGroup))
                                                }
                                            },
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Swap Exercise") },
                                            leadingIcon = { Icon(Icons.Default.SwapHoriz, contentDescription = null) },
                                            onClick = { exMenuOpen = false; swapTarget = focusedEx },
                                        )
                                        HorizontalDivider()
                                        DropdownMenuItem(
                                            text = { Text("Remove Exercise", color = PureLiftColors.DangerRed) },
                                            leadingIcon = { Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = PureLiftColors.DangerRed) },
                                            onClick = {
                                                exMenuOpen = false
                                                scope.launch { container.workoutRepo.deleteWorkoutExercise(focusedEx.workoutExercise.id) }
                                            },
                                        )
                                    }
                                }
                            }

                            Spacer(Modifier.height(10.dp))

                            Text(
                                focusedEx.exercise.name,
                                fontFamily = SpaceGroteskFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 24.sp,
                                lineHeight = 28.sp,
                                color = PureLiftColors.MonolithText,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth(),
                            )

                            if (focusedEx.exercise.pinnedNote.isNotBlank()) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    "📌 ${focusedEx.exercise.pinnedNote}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PureLiftColors.Vermilion,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth().clickable { noteEditExercise = focusedEx.exercise },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            Spacer(Modifier.height(22.dp))

                            if (isDuration) {
                                val sec = currentSet.durationSeconds ?: 30
                                FocusStepperRow(
                                    valueText = "$sec",
                                    unitLabel = if (currentSet.perSide) "s L/R" else "sec",
                                    editable = false,
                                    onValueChange = {},
                                    onMinus = {
                                        triggerLightHaptic(context)
                                        scope.launch { container.workoutRepo.upsertWorkoutSet(currentSet.copy(durationSeconds = (sec - 5).coerceAtLeast(5))) }
                                    },
                                    onPlus = {
                                        triggerLightHaptic(context)
                                        scope.launch { container.workoutRepo.upsertWorkoutSet(currentSet.copy(durationSeconds = (sec + 5).coerceAtMost(600))) }
                                    },
                                )
                                Spacer(Modifier.height(22.dp))
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(66.dp)
                                            .clip(CircleShape)
                                            .background(PureLiftColors.Vermilion)
                                            .clickable { holdTimerTarget = focusedEx to currentSet },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(Icons.Default.PlayArrow, contentDescription = "Start Hold Timer", tint = Color.White, modifier = Modifier.size(34.dp))
                                    }
                                    Text("START HOLD TIMER", style = MaterialTheme.typography.labelSmall, color = PureLiftColors.MonolithMuted, fontWeight = FontWeight.Bold)
                                    TextButton(onClick = { completeAndAdvance(focusedEx, currentSet, currentSet.isCompleted) }) {
                                        Text(
                                            if (currentSet.isCompleted) "COMPLETED · UNDO" else "MARK DONE WITHOUT TIMER",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = PureLiftColors.MonolithText.copy(alpha = 0.72f),
                                        )
                                    }
                                }
                            } else {
                                // Weight Stepper Row
                                FocusStepperRow(
                                    valueText = weightText,
                                    unitLabel = effectiveUnit.symbol,
                                    editable = true,
                                    onValueChange = { txt ->
                                        val clean = txt.filter { it.isDigit() || it == '.' }
                                        weightText = clean
                                        val kg = clean.toDoubleOrNull()?.let { UnitConverter.weightToKg(it, effectiveUnit) }
                                        scope.launch { container.workoutRepo.upsertWorkoutSet(currentSet.copy(weightKg = kg)) }
                                    },
                                    onMinus = {
                                        triggerLightHaptic(context)
                                        val cur = weightText.toDoubleOrNull() ?: 0.0
                                        val next = (cur - weightStep).coerceAtLeast(0.0)
                                        weightText = formatStepperNum(next)
                                        scope.launch {
                                            container.workoutRepo.upsertWorkoutSet(currentSet.copy(weightKg = UnitConverter.weightToKg(next, effectiveUnit)))
                                        }
                                    },
                                    onPlus = {
                                        triggerLightHaptic(context)
                                        val cur = weightText.toDoubleOrNull() ?: 0.0
                                        val next = cur + weightStep
                                        weightText = formatStepperNum(next)
                                        scope.launch {
                                            container.workoutRepo.upsertWorkoutSet(currentSet.copy(weightKg = UnitConverter.weightToKg(next, effectiveUnit)))
                                        }
                                    },
                                )

                                Spacer(Modifier.height(14.dp))

                                // Reps Stepper Row
                                FocusStepperRow(
                                    valueText = repsText,
                                    unitLabel = "reps",
                                    editable = true,
                                    onValueChange = { txt ->
                                        val clean = txt.filter { it.isDigit() }
                                        repsText = clean
                                        scope.launch { container.workoutRepo.upsertWorkoutSet(currentSet.copy(reps = clean.toIntOrNull())) }
                                    },
                                    onMinus = {
                                        triggerLightHaptic(context)
                                        val cur = repsText.toIntOrNull() ?: 0
                                        val next = (cur - 1).coerceAtLeast(0)
                                        repsText = next.toString()
                                        scope.launch { container.workoutRepo.upsertWorkoutSet(currentSet.copy(reps = next)) }
                                    },
                                    onPlus = {
                                        triggerLightHaptic(context)
                                        val cur = repsText.toIntOrNull() ?: 0
                                        val next = cur + 1
                                        repsText = next.toString()
                                        scope.launch { container.workoutRepo.upsertWorkoutSet(currentSet.copy(reps = next)) }
                                    },
                                )

                                Spacer(Modifier.height(14.dp))

                                // Target / Prev / RPE hint strip
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    val prevText = when {
                                        prevSet?.weightKg != null -> "PREV: ${UnitConverter.formatWeight(prevSet.weightKg!!, effectiveUnit)} × ${prevSet.reps ?: 0}"
                                        currentSet.targetRepsMin != null -> "TARGET: ${currentSet.targetRepsMin}–${currentSet.targetRepsMax ?: currentSet.targetRepsMin} REPS"
                                        else -> "TAP TO LOG"
                                    }
                                    Text(
                                        prevText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = PureLiftColors.MonolithMuted,
                                        modifier = Modifier.clickable(enabled = prevSet?.weightKg != null) {
                                            if (prevSet != null) {
                                                scope.launch {
                                                    container.workoutRepo.upsertWorkoutSet(
                                                        currentSet.copy(weightKg = prevSet.weightKg, reps = prevSet.reps ?: currentSet.reps),
                                                    )
                                                }
                                            }
                                        },
                                    )
                                    if (prefs.effortMetric != EffortMetric.NONE && focusedEx.workoutExercise.phase == WorkoutPhase.MAIN) {
                                        Spacer(Modifier.width(12.dp))
                                        val effLabel = if (prefs.effortMetric == EffortMetric.RPE) {
                                            "RPE ${currentSet.rpe?.let { if (it % 1f == 0f) it.toInt().toString() else it.toString() } ?: "—"}"
                                        } else {
                                            "RIR ${currentSet.rir?.toString() ?: "—"}"
                                        }
                                        Text(
                                            effLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = PureLiftColors.MonolithText.copy(alpha = 0.85f),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(PureLiftColors.MonolithSurface)
                                                .clickable {
                                                    scope.launch {
                                                        if (prefs.effortMetric == EffortMetric.RPE) {
                                                            val next = when {
                                                                currentSet.rpe == null -> 7f
                                                                currentSet.rpe!! >= 10f -> null
                                                                else -> currentSet.rpe!! + 0.5f
                                                            }
                                                            container.workoutRepo.upsertWorkoutSet(currentSet.copy(rpe = next))
                                                        } else {
                                                            val next = when {
                                                                currentSet.rir == null -> 3
                                                                currentSet.rir!! <= 0 -> null
                                                                else -> currentSet.rir!! - 1
                                                            }
                                                            container.workoutRepo.upsertWorkoutSet(currentSet.copy(rir = next))
                                                        }
                                                    }
                                                }
                                                .padding(horizontal = 8.dp, vertical = 2.dp),
                                        )
                                    }
                                }

                                Spacer(Modifier.height(20.dp))

                                // Signature Centered Circular Vermilion COMPLETE SET Button
                                val checkScale by animateFloatAsState(
                                    targetValue = if (currentSet.isCompleted) 0.94f else 1f,
                                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                    label = "completeScale",
                                )
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(66.dp)
                                            .scale(checkScale)
                                            .clip(CircleShape)
                                            .background(if (currentSet.isCompleted) PureLiftColors.Emerald else PureLiftColors.Vermilion)
                                            .clickable { completeAndAdvance(focusedEx, currentSet, currentSet.isCompleted) },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            Icons.Default.Check,
                                            contentDescription = "Complete Set",
                                            tint = Color.White,
                                            modifier = Modifier.size(32.dp),
                                        )
                                    }
                                    Text(
                                        if (currentSet.isCompleted) "COMPLETED · TAP TO UNDO" else "COMPLETE SET",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (currentSet.isCompleted) PureLiftColors.Emerald else PureLiftColors.MonolithMuted,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }

                            Spacer(Modifier.height(18.dp))
                            HorizontalDivider(thickness = 1.dp, color = PureLiftColors.MonolithBorder)
                            Spacer(Modifier.height(12.dp))

                            // Compact Set Selector Pills inside bottom of Monolith card
                            LazyRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                itemsIndexed(sortedSets) { idx, s ->
                                    val isCurrent = idx == clampedSetIdx
                                    val pillBg = when {
                                        isCurrent -> PureLiftColors.Vermilion
                                        s.isCompleted -> PureLiftColors.MonolithSurface
                                        else -> Color.Transparent
                                    }
                                    val pillBorder = when {
                                        isCurrent -> PureLiftColors.Vermilion
                                        s.isCompleted -> PureLiftColors.Emerald.copy(alpha = 0.65f)
                                        else -> PureLiftColors.MonolithBorder
                                    }
                                    Box(
                                        modifier = Modifier
                                            .height(34.dp)
                                            .widthIn(min = 38.dp)
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(pillBg)
                                            .border(1.dp, pillBorder, RoundedCornerShape(999.dp))
                                            .clickable { focusedSetIdx = idx }
                                            .padding(horizontal = 10.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            if (s.isCompleted && !isCurrent) "✓ ${idx + 1}" else "${idx + 1}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isCurrent) Color.White else if (s.isCompleted) PureLiftColors.Emerald else PureLiftColors.MonolithMuted,
                                        )
                                    }
                                }
                                item("add_set") {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .border(1.dp, PureLiftColors.MonolithBorder, CircleShape)
                                            .clickable {
                                                scope.launch {
                                                    val last = sortedSets.lastOrNull()
                                                    val isDur = focusedEx.exercise.category == ExerciseCategory.DURATION
                                                    container.workoutRepo.upsertWorkoutSet(
                                                        WorkoutSet(
                                                            id = UUID.randomUUID().toString(),
                                                            workoutExerciseId = focusedEx.workoutExercise.id,
                                                            setOrder = sortedSets.size,
                                                            setType = SetType.NORMAL,
                                                            weightKg = last?.weightKg,
                                                            reps = last?.reps ?: if (isDur) null else 10,
                                                            durationSeconds = last?.durationSeconds ?: if (isDur) 30 else null,
                                                            perSide = last?.perSide ?: (focusedEx.exercise.sideMode == SideMode.PER_SIDE),
                                                            updatedAtEpochMs = System.currentTimeMillis(),
                                                        ),
                                                    )
                                                    focusedSetIdx = sortedSets.size
                                                }
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = "Add set", tint = PureLiftColors.MonolithText, modifier = Modifier.size(16.dp))
                                    }
                                }
                                if (sortedSets.size > 1) {
                                    item("del_set") {
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .border(1.dp, PureLiftColors.MonolithBorder, CircleShape)
                                                .clickable {
                                                    scope.launch {
                                                        container.workoutRepo.deleteWorkoutSet(sortedSets.last().id)
                                                        focusedSetIdx = (focusedSetIdx).coerceAtMost((sortedSets.size - 2).coerceAtLeast(0))
                                                    }
                                                },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(Icons.Default.Remove, contentDescription = "Remove last set", tint = PureLiftColors.MonolithMuted, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // NUMBERED EXERCISE QUEUE UNDERNEATH ON WARM ALABASTER
                if (phaseExercises.isNotEmpty()) {
                    item(key = "queue_hdr") {
                        Spacer(Modifier.height(2.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                "0${currentPhase.ordinal + 1} · ${currentPhase.label.uppercase()} QUEUE",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Bold,
                            )
                            TextButton(
                                onClick = { pickerPhase = currentPhase },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                modifier = Modifier.height(28.dp),
                            ) {
                                Text("+ Add Exercise", style = MaterialTheme.typography.labelSmall, color = PureLiftColors.Vermilion, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    item(key = "queue_rows") {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            phaseExercises.forEachIndexed { idx, ex ->
                                val isSelected = ex.workoutExercise.id == focusedEx?.workoutExercise?.id
                                val doneSets = ex.sets.count { it.isCompleted }
                                val totalSets = ex.sets.size
                                val allDone = totalSets > 0 && doneSets == totalSets
                                EditorialHairlineRow(
                                    indexLabel = String.format("%02d", idx + 1),
                                    title = ex.exercise.name,
                                    subtitle = "$totalSets sets" + if (ex.exercise.category == ExerciseCategory.DURATION) " · hold" else "",
                                    isActive = isSelected,
                                    onClick = { selectExercise(ex) },
                                    trailing = {
                                        Text(
                                            if (allDone) "✓ $doneSets/$totalSets" else "$doneSets/$totalSets",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (allDone) PureLiftColors.Emerald else if (isSelected) PureLiftColors.Vermilion else MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Sheets & Utilities
    if (showEditTitleSheet && w != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var titleDraft by remember(w.workout.id, showEditTitleSheet) { mutableStateOf(w.workout.title) }
        var notesDraft by remember(w.workout.id, showEditTitleSheet) { mutableStateOf(w.workout.notes) }
        ModalBottomSheet(onDismissRequest = { showEditTitleSheet = false }, sheetState = sheetState, containerColor = MaterialTheme.colorScheme.background) {
            Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Workout Details", style = MaterialTheme.typography.headlineSmall)
                OutlinedTextField(value = titleDraft, onValueChange = { titleDraft = it }, label = { Text("Title") }, singleLine = true, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = notesDraft, onValueChange = { notesDraft = it }, label = { Text("Session Notes") }, minLines = 2, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth())
                Button(
                    onClick = {
                        scope.launch {
                            container.workoutRepo.upsertWorkoutHeader(w.workout.copy(title = titleDraft.trim().ifBlank { w.workout.title }, notes = notesDraft.trim()))
                        }
                        showEditTitleSheet = false
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondaryContainer, contentColor = MaterialTheme.colorScheme.onSecondaryContainer),
                ) { Text("Save Details", fontWeight = FontWeight.Bold) }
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
                        val weId = container.workoutRepo.addExerciseToWorkout(it.workout.id, ex, phase, if (phase == WorkoutPhase.MAIN) 3 else 2)
                        activePhase = phase
                        focusedExerciseId = weId
                        focusedSetIdx = 0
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
                scope.launch { container.workoutRepo.upsertWorkoutExercise(target.workoutExercise.copy(exerciseId = newEx.id)) }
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
        PlateCalculatorDialog(initialWeightKg = wtKg, unit = unit, prefs = prefs, onDismiss = { plateCalcTarget = null })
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
                        WorkoutSet(UUID.randomUUID().toString(), exWithSets.workoutExercise.id, idx, SetType.WARMUP, g.weightKg, g.reps, updatedAtEpochMs = now)
                    }
                    container.workoutRepo.upsertWorkoutSets(newSets + shifted)
                    focusedSetIdx = 0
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
                completeAndAdvance(exWithSets, set.copy(durationSeconds = actualSec), false)
                holdTimerTarget = null
            },
            onDismiss = { holdTimerTarget = null },
        )
    }

    noteEditExercise?.let { ex ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var noteText by remember(ex.id) { mutableStateOf(ex.pinnedNote) }
        ModalBottomSheet(onDismissRequest = { noteEditExercise = null }, sheetState = sheetState, containerColor = MaterialTheme.colorScheme.background) {
            Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Pinned Note", style = MaterialTheme.typography.headlineSmall)
                Text(ex.name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(value = noteText, onValueChange = { noteText = it }, label = { Text("Seat setting, grip width, cues…") }, minLines = 3, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth())
                Button(
                    onClick = {
                        scope.launch { container.exerciseRepo.setPinnedNote(ex.id, noteText.trim()) }
                        noteEditExercise = null
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondaryContainer, contentColor = MaterialTheme.colorScheme.onSecondaryContainer),
                ) { Text("Save Note", fontWeight = FontWeight.Bold) }
            }
        }
    }

    restPickerTarget?.let { we ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val presets = listOf(0, 30, 45, 60, 90, 120, 150, 180, 240)
        ModalBottomSheet(onDismissRequest = { restPickerTarget = null }, sheetState = sheetState, containerColor = MaterialTheme.colorScheme.background) {
            Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Rest Duration", style = MaterialTheme.typography.headlineSmall)
                presets.chunked(3).forEach { row ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { sec ->
                            val selected = (we.restSeconds ?: prefs.defaultRestSeconds) == sec
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer)
                                    .border(1.dp, if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                                    .clickable {
                                        scope.launch { container.workoutRepo.upsertWorkoutExercise(we.copy(restSeconds = sec)) }
                                        restPickerTarget = null
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    if (sec == 0) "Off" else UnitConverter.formatDuration(sec),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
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
        ModalBottomSheet(onDismissRequest = { showDiscardSheet = false }, sheetState = sheetState, containerColor = MaterialTheme.colorScheme.background) {
            Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Discard this workout?", style = MaterialTheme.typography.headlineSmall)
                Text("All sets logged during this session will be deleted permanently.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                    shape = RoundedCornerShape(999.dp),
                ) { Text("Discard Workout", fontWeight = FontWeight.Bold) }
                OutlinedButton(onClick = { showDiscardSheet = false }, modifier = Modifier.fillMaxWidth().height(46.dp), shape = RoundedCornerShape(999.dp)) {
                    Text("Keep Training", color = MaterialTheme.colorScheme.onBackground)
                }
            }
        }
    }

    finishedSummary?.let { (done, hits, drifted) ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(onDismissRequest = { }, sheetState = sheetState, containerColor = PureLiftColors.MonolithBlack) {
            Column(
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 22.dp).padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("SESSION COMPLETE", style = MaterialTheme.typography.labelSmall, color = PureLiftColors.Vermilion, fontWeight = FontWeight.Bold)
                Text(done.workout.title, style = MaterialTheme.typography.displaySmall.copy(fontSize = 28.sp), color = PureLiftColors.MonolithText, textAlign = TextAlign.Center)

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SummaryDarkTile("DURATION", UnitConverter.formatDuration(done.workout.totalDurationSeconds.toInt()), Modifier.weight(1f))
                    SummaryDarkTile("VOLUME", UnitConverter.formatVolume(done.workingVolumeKg, prefs.defaultWeightUnit), Modifier.weight(1f))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SummaryDarkTile("SETS", "${done.workingSetsCount}", Modifier.weight(1f))
                    SummaryDarkTile("PRS HIT", "${hits.size}", Modifier.weight(1f), highlight = hits.isNotEmpty())
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PureLiftPillBadge(if (done.workout.warmupCompleted) "WU ✓" else "WU —", PureLiftColors.MonolithText, PureLiftColors.MonolithSurface)
                    PureLiftPillBadge(if (done.workout.cooldownCompleted) "CD ✓" else "CD —", PureLiftColors.MonolithText, PureLiftColors.MonolithSurface)
                    if (done.workout.avgHeartRateBpm != null || liveKcal != null) {
                        PureLiftPillBadge(
                            listOfNotNull(done.workout.avgHeartRateBpm?.let { "♥ $it" }, liveKcal?.let { "${it.toInt()} kcal" }).joinToString(" · "),
                            PureLiftColors.Vermilion,
                            PureLiftColors.VermilionDarkDim,
                        )
                    }
                }

                if (hits.isNotEmpty()) {
                    Column(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(PureLiftColors.VermilionDarkDim).padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        hits.take(4).forEach { hit ->
                            Text("PR · ${hit.exerciseName} (${hit.prType.label})", style = MaterialTheme.typography.labelSmall, color = PureLiftColors.Vermilion, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                hcSyncStatus?.let {
                    Text(it.uppercase(), style = MaterialTheme.typography.labelSmall, color = PureLiftColors.Emerald)
                }

                if (drifted && done.workout.routineId != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(PureLiftColors.MonolithSurface).clickable { updateRoutineChecked = !updateRoutineChecked }.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Update routine with changes", style = MaterialTheme.typography.bodySmall, color = PureLiftColors.MonolithText, modifier = Modifier.weight(1f))
                        Switch(checked = updateRoutineChecked, onCheckedChange = { updateRoutineChecked = it })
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
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PureLiftColors.Vermilion, contentColor = Color.White),
                ) { Text("Done", fontWeight = FontWeight.Bold) }
            }
        }
    }
}

@Composable
private fun FocusStepperRow(
    valueText: String,
    unitLabel: String,
    editable: Boolean,
    onValueChange: (String) -> Unit,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .border(1.dp, PureLiftColors.MonolithBorder, CircleShape)
                .clickable(onClick = onMinus),
            contentAlignment = Alignment.Center,
        ) {
            Text("−", color = PureLiftColors.MonolithText, fontSize = 22.sp, fontWeight = FontWeight.Medium)
        }
        Row(
            modifier = Modifier
                .weight(1f)
                .height(54.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(PureLiftColors.MonolithSurface)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (editable) {
                Box(modifier = Modifier.widthIn(min = 36.dp, max = 110.dp), contentAlignment = Alignment.Center) {
                    if (valueText.isEmpty()) {
                        Text("0", fontFamily = SpaceGroteskFamily, fontSize = 28.sp, fontWeight = FontWeight.Bold, color = PureLiftColors.MonolithMuted)
                    }
                    BasicTextField(
                        value = valueText,
                        onValueChange = onValueChange,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        textStyle = TextStyle(
                            fontFamily = SpaceGroteskFamily,
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Bold,
                            color = PureLiftColors.MonolithText,
                            textAlign = TextAlign.Center,
                            fontFeatureSettings = "tnum",
                        ),
                        cursorBrush = SolidColor(PureLiftColors.Vermilion),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            } else {
                Text(valueText, fontFamily = SpaceGroteskFamily, fontSize = 28.sp, fontWeight = FontWeight.Bold, color = PureLiftColors.MonolithText)
            }
            Spacer(Modifier.width(5.dp))
            Text(
                unitLabel,
                fontFamily = JetBrainsMonoFamily,
                fontSize = 13.sp,
                color = PureLiftColors.MonolithMuted,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .border(1.dp, PureLiftColors.MonolithBorder, CircleShape)
                .clickable(onClick = onPlus),
            contentAlignment = Alignment.Center,
        ) {
            Text("+", color = PureLiftColors.MonolithText, fontSize = 22.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun RestDockPill(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .height(38.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(PureLiftColors.MonolithSurface)
            .border(1.dp, PureLiftColors.MonolithBorder, RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = PureLiftColors.MonolithText)
    }
}

@Composable
private fun SummaryDarkTile(label: String, value: String, modifier: Modifier = Modifier, highlight: Boolean = false) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(PureLiftColors.MonolithSurface)
            .padding(14.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = PureLiftColors.MonolithMuted)
        Spacer(Modifier.height(2.dp))
        Text(value, fontFamily = SpaceGroteskFamily, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = if (highlight) PureLiftColors.Vermilion else PureLiftColors.MonolithText)
    }
}

private fun formatStepperNum(v: Double): String =
    if (v % 1.0 == 0.0) v.toInt().toString() else String.format("%.2g", v)
