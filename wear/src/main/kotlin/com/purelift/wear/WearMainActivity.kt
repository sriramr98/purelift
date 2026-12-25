package com.purelift.wear

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.wear.ambient.AmbientLifecycleObserver
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.material.*
import com.purelift.core.domain.UnitConverter
import com.purelift.core.model.ExerciseCategory
import com.purelift.core.model.WeightUnit
import com.purelift.core.model.WorkoutPhase
import com.purelift.core.sync.*
import com.purelift.wear.service.WatchWorkoutService
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private object WearColors {
    val Bg = Color.Black
    val Surface = Color(0xFF0F141D)
    val SurfaceElevated = Color(0xFF1A2232)
    val Primary = Color(0xFF3B82F6)
    val Emerald = Color(0xFF22C55E)
    val Amber = Color(0xFFF59E0B)
    val Warmup = Color(0xFFFB923C)
    val Cooldown = Color(0xFFA78BFA)
    val Danger = Color(0xFFF43F5E)
    val Muted = Color(0xFF8C98AB)
    val Track = Color(0xFF1E293B)
}

class WearMainActivity : ComponentActivity() {

    private var isAmbientState = mutableStateOf(false)
    private lateinit var ambientObserver: AmbientLifecycleObserver

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { /* continue cleanly even if denied */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        runCatching {
            ambientObserver = AmbientLifecycleObserver(
                this,
                object : AmbientLifecycleObserver.AmbientLifecycleCallback {
                    override fun onEnterAmbient(ambientDetails: AmbientLifecycleObserver.AmbientDetails) {
                        isAmbientState.value = true
                    }

                    override fun onExitAmbient() {
                        isAmbientState.value = false
                    }

                    override fun onUpdateAmbient() = Unit
                },
            )
            lifecycle.addObserver(ambientObserver)
        }

        val app = application as PureLiftWearApp
        handleLaunchIntent(intent, app)

        setContent {
            LaunchedEffect(Unit) {
                runCatching { requestSensorPermissions() }
            }
            MaterialTheme(
                colors = Colors(
                    primary = WearColors.Primary,
                    primaryVariant = Color(0xFF2563EB),
                    secondary = WearColors.Amber,
                    background = WearColors.Bg,
                    surface = WearColors.Surface,
                    onPrimary = Color.White,
                    onSecondary = Color.Black,
                    onBackground = Color.White,
                    onSurface = Color.White,
                ),
            ) {
                PureLiftWearRoot(app = app, isAmbient = isAmbientState.value)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleLaunchIntent(intent, application as PureLiftWearApp)
    }

    private fun handleLaunchIntent(intent: Intent?, app: PureLiftWearApp) {
        val routineId = intent?.getStringExtra(EXTRA_START_ROUTINE_ID) ?: return
        app.scope.launch {
            val routine = app.localStore.getRoutines().firstOrNull { it.id == routineId }
            val session = app.startRoutineWorkout(routine)
            startTrackingService(session.workoutId, session.title)
        }
    }

    private fun requestSensorPermissions() {
        val needed = mutableListOf(Manifest.permission.BODY_SENSORS, Manifest.permission.ACTIVITY_RECOGNITION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        val missing = needed.filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) permissionLauncher.launch(missing.toTypedArray())
    }

    fun startTrackingService(workoutId: String, title: String) {
        val svc = Intent(this, WatchWorkoutService::class.java).apply {
            action = WatchWorkoutService.ACTION_START
            putExtra(WatchWorkoutService.EXTRA_WORKOUT_ID, workoutId)
            putExtra(WatchWorkoutService.EXTRA_TITLE, title)
        }
        runCatching { startForegroundService(svc) }
    }

    fun stopTrackingService() {
        val svc = Intent(this, WatchWorkoutService::class.java).apply {
            action = WatchWorkoutService.ACTION_STOP
        }
        runCatching { startService(svc) }
    }

    companion object {
        const val EXTRA_START_ROUTINE_ID = "extra_start_routine_id"
    }
}

private enum class WatchOverlay { NONE, EDIT_SET, QUICK_ADD, FINISH_CONFIRM, HOLD_TIMER }

@Composable
private fun PureLiftWearRoot(app: PureLiftWearApp, isAmbient: Boolean) {
    val activeSession by app.localStore.activeSession.collectAsState(initial = null)
    val routines by app.localStore.routines.collectAsState(initial = emptyList())
    val quickExercises by app.localStore.quickExercises.collectAsState(initial = emptyList())
    val pending by app.localStore.pendingCompleted.collectAsState(initial = emptyList())
    val liveHr by app.liveHrBpm.collectAsState()
    val liveKcal by app.liveActiveKcal.collectAsState()
    val scope = rememberCoroutineScope()
    val activity = LocalContext.current as WearMainActivity

    val session = activeSession
    if (session == null) {
        WearHomeScreen(
            routines = routines,
            pendingCount = pending.size,
            onStartRoutine = { r ->
                scope.launch {
                    val created = app.startRoutineWorkout(r)
                    activity.startTrackingService(created.workoutId, created.title)
                }
            },
            onSyncRequest = {
                scope.launch {
                    app.flushPendingWorkouts()
                    app.wearClient.sendObject(WearSyncPaths.CMD_REQUEST_SYNC, WatchCommandPayload(workoutId = ""))
                }
            },
        )
    } else {
        WearActiveWorkoutScreen(
            app = app,
            session = session,
            quickExercises = quickExercises,
            liveHr = liveHr,
            liveKcal = liveKcal,
            isAmbient = isAmbient,
            onFinishWorkout = {
                scope.launch {
                    app.finishCurrentWorkout()
                    activity.stopTrackingService()
                }
            },
        )
    }
}

@Composable
private fun WearHomeScreen(
    routines: List<SyncedRoutinePayload>,
    pendingCount: Int,
    onStartRoutine: (SyncedRoutinePayload?) -> Unit,
    onSyncRequest: () -> Unit,
) {
    Scaffold(
        timeText = { TimeText() },
        vignette = { Vignette(vignettePosition = VignettePosition.TopAndBottom) },
    ) {
        ScalingLazyColumn(
            modifier = Modifier.fillMaxSize().background(WearColors.Bg),
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(top = 26.dp, bottom = 30.dp, start = 12.dp, end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        Icons.Default.FitnessCenter,
                        contentDescription = null,
                        tint = WearColors.Primary,
                        modifier = Modifier.size(15.dp),
                    )
                    Text("PureLift", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 15.sp)
                }
            }
            if (pendingCount > 0) {
                item {
                    Text("$pendingCount queued to sync", color = WearColors.Amber, fontSize = 10.sp)
                }
            }
            item {
                Chip(
                    onClick = { onStartRoutine(null) },
                    label = { Text("Quick Start", maxLines = 1, fontWeight = FontWeight.SemiBold) },
                    icon = { Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    colors = ChipDefaults.primaryChipColors(backgroundColor = WearColors.Primary),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            items(routines, key = { it.id }) { r ->
                Chip(
                    onClick = { onStartRoutine(r) },
                    label = { Text(r.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    secondaryLabel = { Text("${r.exercises.size} items", color = WearColors.Muted) },
                    colors = ChipDefaults.secondaryChipColors(backgroundColor = WearColors.Surface),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item {
                Spacer(Modifier.height(2.dp))
                CompactChip(
                    onClick = onSyncRequest,
                    label = { Text("Sync Phone", fontSize = 11.sp) },
                    icon = { Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(14.dp)) },
                    colors = ChipDefaults.secondaryChipColors(backgroundColor = WearColors.SurfaceElevated),
                )
            }
        }
    }
}

@Composable
private fun WearActiveWorkoutScreen(
    app: PureLiftWearApp,
    session: ActiveSessionSyncState,
    quickExercises: List<SyncedQuickExercise>,
    liveHr: Int?,
    liveKcal: Double?,
    isAmbient: Boolean,
    onFinishWorkout: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var overlay by remember { mutableStateOf(WatchOverlay.NONE) }
    var restRemaining by remember { mutableIntStateOf(0) }
    var elapsedSec by remember { mutableIntStateOf(0) }

    val orderedExercises = remember(session.exercises) {
        session.exercises.sortedWith(compareBy({ it.phase.ordinal }, { it.sortOrder }))
    }
    var selectedExIndex by remember { mutableIntStateOf(0) }
    val currentEx = orderedExercises.getOrNull(selectedExIndex.coerceIn(0, (orderedExercises.size - 1).coerceAtLeast(0)))
    val currentSetIdx = currentEx?.sets?.indexOfFirst { !it.isCompleted }?.takeIf { it >= 0 }
        ?: (currentEx?.sets?.lastIndex ?: -1)
    val currentSet = currentEx?.sets?.getOrNull(currentSetIdx)

    val completedTotalSets = remember(session.exercises) {
        session.exercises.sumOf { ex -> ex.sets.count { it.isCompleted } }
    }
    val totalSets = remember(session.exercises) {
        session.exercises.sumOf { it.sets.size }
    }

    LaunchedEffect(session.startedAtEpochMs) {
        while (true) {
            elapsedSec = ((System.currentTimeMillis() - session.startedAtEpochMs) / 1000L).toInt().coerceAtLeast(0)
            delay(1000L)
        }
    }

    LaunchedEffect(session.restEndEpochMs) {
        var lastBuzzed = -1
        while (true) {
            val end = session.restEndEpochMs
            if (end == null) {
                restRemaining = 0
                break
            }
            val rem = ((end - System.currentTimeMillis() + 999L) / 1000L).toInt()
            if (rem <= 0) {
                restRemaining = 0
                WatchWorkoutService.buzz(context, strong = true)
                app.localStore.saveActiveSession(session.copy(restEndEpochMs = null, restDurationSeconds = 0))
                break
            }
            restRemaining = rem
            if (rem in 1..3 && rem != lastBuzzed) {
                lastBuzzed = rem
                WatchWorkoutService.buzz(context, strong = false)
            }
            delay(250L)
        }
    }

    // Burn-in-safe Always-On Display (Ambient Mode)
    if (isAmbient) {
        Column(
            modifier = Modifier.fillMaxSize().background(WearColors.Bg).padding(20.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                currentEx?.name ?: session.title,
                color = Color(0xFFB0B8C4),
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                if (restRemaining > 0) UnitConverter.formatDuration(restRemaining) else UnitConverter.formatDuration(elapsedSec),
                color = Color.White,
                fontSize = 32.sp,
                fontWeight = FontWeight.Light,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                buildString {
                    if (currentSet != null) append("Set ${currentSetIdx + 1}/${currentEx.sets.size}  ")
                    liveHr?.let { append("♥ $it") }
                },
                color = WearColors.Muted,
                fontSize = 12.sp,
            )
        }
        return
    }

    when (overlay) {
        WatchOverlay.FINISH_CONFIRM -> {
            Column(
                modifier = Modifier.fillMaxSize().background(WearColors.Bg).padding(20.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("Finish Workout?", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Spacer(Modifier.height(4.dp))
                Text(
                    "$completedTotalSets/$totalSets sets done",
                    fontSize = 11.sp,
                    color = WearColors.Muted,
                )
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Button(
                        onClick = { overlay = WatchOverlay.NONE },
                        modifier = Modifier.size(48.dp),
                        colors = ButtonDefaults.secondaryButtonColors(backgroundColor = WearColors.SurfaceElevated),
                    ) { Icon(Icons.Default.Close, contentDescription = "Cancel") }
                    Button(
                        onClick = {
                            overlay = WatchOverlay.NONE
                            onFinishWorkout()
                        },
                        modifier = Modifier.size(48.dp),
                        colors = ButtonDefaults.primaryButtonColors(backgroundColor = WearColors.Emerald),
                    ) { Icon(Icons.Default.Check, contentDescription = "Finish", tint = Color.Black) }
                }
            }
            return
        }

        WatchOverlay.QUICK_ADD -> {
            ScalingLazyColumn(
                modifier = Modifier.fillMaxSize().background(WearColors.Bg),
                contentPadding = PaddingValues(top = 26.dp, bottom = 26.dp, start = 12.dp, end = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                item { Text("Quick Add", fontWeight = FontWeight.Bold, fontSize = 14.sp) }
                items(quickExercises, key = { it.id }) { q ->
                    Chip(
                        onClick = {
                            scope.launch {
                                app.addAdHocExercise(q)
                                selectedExIndex = orderedExercises.size
                                overlay = WatchOverlay.NONE
                            }
                        },
                        label = { Text(q.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        colors = ChipDefaults.secondaryChipColors(backgroundColor = WearColors.Surface),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                item {
                    CompactChip(onClick = { overlay = WatchOverlay.NONE }, label = { Text("Back") })
                }
            }
            return
        }

        WatchOverlay.EDIT_SET -> {
            if (currentEx != null && currentSet != null) {
                val unit = currentEx.unit
                val step = if (unit == WeightUnit.KG) session.watchWeightStepKg else session.watchWeightStepLb
                var editWeight by remember(currentSet.setId) {
                    mutableDoubleStateOf(UnitConverter.weightFromKg(currentSet.weightKg ?: 0.0, unit))
                }
                var editReps by remember(currentSet.setId) { mutableIntStateOf(currentSet.reps ?: 10) }
                var editingWeight by remember { mutableStateOf(true) }
                val focusRequester = remember { FocusRequester() }

                LaunchedEffect(Unit) { focusRequester.requestFocus() }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(WearColors.Bg)
                        .onRotaryScrollEvent { event ->
                            val delta = if (event.verticalScrollPixels > 0) 1 else -1
                            if (editingWeight) {
                                editWeight = (editWeight + delta * step).coerceAtLeast(0.0)
                            } else {
                                editReps = (editReps + delta).coerceAtLeast(0)
                            }
                            WatchWorkoutService.buzz(context, false)
                            true
                        }
                        .focusRequester(focusRequester)
                        .focusable()
                        .padding(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CompactChip(
                            onClick = { editingWeight = true },
                            label = { Text(unit.symbol.uppercase(), fontSize = 10.sp) },
                            colors = ChipDefaults.chipColors(
                                backgroundColor = if (editingWeight) WearColors.Primary else WearColors.SurfaceElevated,
                            ),
                        )
                        CompactChip(
                            onClick = { editingWeight = false },
                            label = { Text("REPS", fontSize = 10.sp) },
                            colors = ChipDefaults.chipColors(
                                backgroundColor = if (!editingWeight) WearColors.Primary else WearColors.SurfaceElevated,
                            ),
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        if (editingWeight) String.format("%.2g %s", editWeight, unit.symbol) else "$editReps reps",
                        fontSize = 25.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text("Twist bezel or tap ±", fontSize = 10.sp, color = WearColors.Muted)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(
                            onClick = {
                                if (editingWeight) editWeight = (editWeight - step).coerceAtLeast(0.0)
                                else editReps = (editReps - 1).coerceAtLeast(0)
                            },
                            modifier = Modifier.size(40.dp),
                            colors = ButtonDefaults.secondaryButtonColors(backgroundColor = WearColors.SurfaceElevated),
                        ) { Text("−", fontSize = 18.sp) }
                        Button(
                            onClick = {
                                if (editingWeight) editWeight += step else editReps += 1
                            },
                            modifier = Modifier.size(40.dp),
                            colors = ButtonDefaults.secondaryButtonColors(backgroundColor = WearColors.SurfaceElevated),
                        ) { Text("+", fontSize = 18.sp) }
                    }
                    Spacer(Modifier.height(8.dp))
                    CompactChip(
                        onClick = {
                            scope.launch {
                                val now = System.currentTimeMillis()
                                val weightKg = UnitConverter.weightToKg(editWeight, unit)
                                val updatedExs = session.exercises.map { ex ->
                                    if (ex.workoutExerciseId != currentEx.workoutExerciseId) ex
                                    else ex.copy(
                                        sets = ex.sets.map { s ->
                                            if (s.setId != currentSet.setId) s
                                            else s.copy(weightKg = weightKg, reps = editReps, updatedAtEpochMs = now)
                                        },
                                    )
                                }
                                app.localStore.saveActiveSession(session.copy(exercises = updatedExs, updatedAtEpochMs = now))
                                app.wearClient.sendObject(
                                    WearSyncPaths.CMD_UPDATE_SET,
                                    WatchCommandPayload(
                                        workoutId = session.workoutId,
                                        workoutExerciseId = currentEx.workoutExerciseId,
                                        setId = currentSet.setId,
                                        weightKg = weightKg,
                                        reps = editReps,
                                    ),
                                )
                                overlay = WatchOverlay.NONE
                            }
                        },
                        label = { Text("Save", fontWeight = FontWeight.Bold) },
                        colors = ChipDefaults.primaryChipColors(backgroundColor = WearColors.Emerald, contentColor = Color.Black),
                    )
                }
                return
            }
        }

        WatchOverlay.HOLD_TIMER -> {
            if (currentEx != null && currentSet != null) {
                val targetSec = (currentSet.durationSeconds ?: 30).coerceAtLeast(1)
                var stage by remember { mutableStateOf(if (currentSet.perSide) "LEFT" else "HOLD") }
                var rem by remember { mutableIntStateOf(targetSec) }
                val stageColor = when {
                    stage == "SWAP" -> WearColors.Amber
                    currentEx.phase == WorkoutPhase.WARMUP -> WearColors.Warmup
                    else -> WearColors.Cooldown
                }
                val stageTotal = if (stage == "SWAP") 5f else targetSec.toFloat()

                LaunchedEffect(stage) {
                    while (rem > 0) {
                        delay(1000L)
                        rem -= 1
                    }
                    when (stage) {
                        "LEFT" -> {
                            WatchWorkoutService.buzz(context, true)
                            stage = "SWAP"
                            rem = 5
                        }
                        "SWAP" -> {
                            WatchWorkoutService.buzz(context, false)
                            stage = "RIGHT"
                            rem = targetSec
                        }
                        else -> {
                            WatchWorkoutService.buzz(context, true)
                            val now = System.currentTimeMillis()
                            val updatedExs = session.exercises.map { ex ->
                                if (ex.workoutExerciseId != currentEx.workoutExerciseId) ex
                                else ex.copy(sets = ex.sets.map { s -> if (s.setId != currentSet.setId) s else s.copy(isCompleted = true, completedAtEpochMs = now, updatedAtEpochMs = now) })
                            }
                            app.localStore.saveActiveSession(session.copy(exercises = updatedExs, updatedAtEpochMs = now))
                            app.wearClient.sendObject(
                                WearSyncPaths.CMD_COMPLETE_SET,
                                WatchCommandPayload(workoutId = session.workoutId, setId = currentSet.setId, isCompleted = true),
                            )
                            overlay = WatchOverlay.NONE
                        }
                    }
                }
                Box(modifier = Modifier.fillMaxSize().background(WearColors.Bg)) {
                    CircularProgressIndicator(
                        progress = (rem / stageTotal).coerceIn(0f, 1f),
                        modifier = Modifier.fillMaxSize().padding(4.dp),
                        indicatorColor = stageColor,
                        trackColor = WearColors.Track,
                        strokeWidth = 5.dp,
                    )
                    Column(
                        modifier = Modifier.fillMaxSize().padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(stageColor.copy(alpha = 0.2f))
                                .padding(horizontal = 10.dp, vertical = 2.dp),
                        ) {
                            Text(
                                when (stage) {
                                    "LEFT" -> "LEFT SIDE"
                                    "SWAP" -> "SWITCH"
                                    "RIGHT" -> "RIGHT SIDE"
                                    else -> "HOLD"
                                },
                                color = stageColor,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(UnitConverter.formatDuration(rem), fontSize = 36.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(10.dp))
                        CompactChip(
                            onClick = { overlay = WatchOverlay.NONE },
                            label = { Text("Cancel") },
                            colors = ChipDefaults.secondaryChipColors(backgroundColor = WearColors.SurfaceElevated),
                        )
                    }
                }
                return
            }
        }

        WatchOverlay.NONE -> Unit
    }

    // Rest timer overlay with full-bezel circular progress ring
    if (restRemaining > 0) {
        val totalRest = session.restDurationSeconds.coerceAtLeast(restRemaining).coerceAtLeast(1).toFloat()
        Box(modifier = Modifier.fillMaxSize().background(WearColors.Bg)) {
            CircularProgressIndicator(
                progress = (restRemaining / totalRest).coerceIn(0f, 1f),
                modifier = Modifier.fillMaxSize().padding(4.dp),
                indicatorColor = WearColors.Amber,
                trackColor = WearColors.Track,
                strokeWidth = 5.dp,
            )
            Column(
                modifier = Modifier.fillMaxSize().padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text("REST", color = WearColors.Amber, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                Text(UnitConverter.formatDuration(restRemaining), fontSize = 38.sp, fontWeight = FontWeight.Bold, color = Color.White)
                liveHr?.let { Text("♥ $it bpm", fontSize = 11.sp, color = WearColors.Danger) }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            scope.launch {
                                val newEnd = (session.restEndEpochMs ?: return@launch) - 15_000L
                                app.localStore.saveActiveSession(session.copy(restEndEpochMs = newEnd))
                                app.wearClient.sendObject(WearSyncPaths.CMD_REST_TIMER, WatchCommandPayload(session.workoutId, restEndEpochMs = newEnd))
                            }
                        },
                        modifier = Modifier.size(38.dp),
                        colors = ButtonDefaults.secondaryButtonColors(backgroundColor = WearColors.SurfaceElevated),
                    ) { Text("-15", fontSize = 10.sp) }
                    CompactChip(
                        onClick = {
                            scope.launch {
                                app.localStore.saveActiveSession(session.copy(restEndEpochMs = null, restDurationSeconds = 0))
                                app.wearClient.sendObject(WearSyncPaths.CMD_REST_TIMER, WatchCommandPayload(session.workoutId, restEndEpochMs = null))
                            }
                        },
                        label = { Text("Skip", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                        colors = ChipDefaults.primaryChipColors(backgroundColor = WearColors.Amber, contentColor = Color.Black),
                    )
                    Button(
                        onClick = {
                            scope.launch {
                                val newEnd = (session.restEndEpochMs ?: return@launch) + 15_000L
                                app.localStore.saveActiveSession(session.copy(restEndEpochMs = newEnd))
                                app.wearClient.sendObject(WearSyncPaths.CMD_REST_TIMER, WatchCommandPayload(session.workoutId, restEndEpochMs = newEnd))
                            }
                        },
                        modifier = Modifier.size(38.dp),
                        colors = ButtonDefaults.secondaryButtonColors(backgroundColor = WearColors.SurfaceElevated),
                    ) { Text("+15", fontSize = 10.sp) }
                }
            }
        }
        return
    }

    // Active workout main screen with subtle workout-progress arc around the bezel
    val sessionProgress = if (totalSets > 0) completedTotalSets.toFloat() / totalSets else 0f
    Box(modifier = Modifier.fillMaxSize().background(WearColors.Bg)) {
        CircularProgressIndicator(
            progress = sessionProgress.coerceIn(0f, 1f),
            modifier = Modifier.fillMaxSize().padding(3.dp),
            indicatorColor = WearColors.Primary.copy(alpha = 0.75f),
            trackColor = WearColors.Track.copy(alpha = 0.45f),
            strokeWidth = 3.dp,
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Top live metrics strip
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(UnitConverter.formatDuration(elapsedSec), fontSize = 11.sp, color = WearColors.Muted)
                liveHr?.let { Text("♥ $it", fontSize = 11.sp, color = WearColors.Danger, fontWeight = FontWeight.Bold) }
                liveKcal?.let { Text("${it.toInt()}", fontSize = 11.sp, color = WearColors.Amber) }
            }

            if (currentEx == null || currentSet == null) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("No exercises yet", fontSize = 13.sp, color = WearColors.Muted)
                    CompactChip(onClick = { overlay = WatchOverlay.QUICK_ADD }, label = { Text("+ Add") })
                    CompactChip(
                        onClick = { overlay = WatchOverlay.FINISH_CONFIRM },
                        label = { Text("Finish") },
                        colors = ChipDefaults.primaryChipColors(backgroundColor = WearColors.Emerald, contentColor = Color.Black),
                    )
                }
            } else {
                val phaseColor = when (currentEx.phase) {
                    WorkoutPhase.WARMUP -> WearColors.Warmup
                    WorkoutPhase.MAIN -> WearColors.Primary
                    WorkoutPhase.COOLDOWN -> WearColors.Cooldown
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(phaseColor.copy(alpha = 0.2f))
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    ) {
                        Text(currentEx.phase.label.uppercase(), fontSize = 9.sp, fontWeight = FontWeight.Bold, color = phaseColor)
                    }
                    Text(
                        currentEx.name,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                    val targetLabel = if (currentEx.category == ExerciseCategory.DURATION) {
                        "Set ${currentSetIdx + 1}/${currentEx.sets.size} · ${currentSet.durationSeconds ?: 30}s" + if (currentSet.perSide) " L/R" else ""
                    } else {
                        "Set ${currentSetIdx + 1}/${currentEx.sets.size} · ${currentSet.weightKg?.let { UnitConverter.formatWeight(it, currentEx.unit, true) } ?: "BW"} × ${currentSet.reps ?: 0}"
                    }
                    Text(targetLabel, fontSize = 12.sp, color = Color(0xFFDBEAFE), fontWeight = FontWeight.Medium)
                }

                // Centered tactile action row (prev / CHECK / next) — never clips on round bezel
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(
                        onClick = { if (selectedExIndex > 0) selectedExIndex -= 1 },
                        enabled = selectedExIndex > 0,
                        modifier = Modifier.size(36.dp),
                        colors = ButtonDefaults.secondaryButtonColors(backgroundColor = WearColors.SurfaceElevated),
                    ) {
                        Icon(Icons.Default.ChevronLeft, contentDescription = "Previous", modifier = Modifier.size(20.dp))
                    }

                    Button(
                        onClick = {
                            if (currentEx.category == ExerciseCategory.DURATION) {
                                overlay = WatchOverlay.HOLD_TIMER
                            } else {
                                scope.launch {
                                    val now = System.currentTimeMillis()
                                    val updatedExs = session.exercises.map { ex ->
                                        if (ex.workoutExerciseId != currentEx.workoutExerciseId) ex
                                        else ex.copy(
                                            sets = ex.sets.map { s ->
                                                if (s.setId != currentSet.setId) s
                                                else s.copy(isCompleted = true, completedAtEpochMs = now, updatedAtEpochMs = now)
                                            },
                                        )
                                    }
                                    val restSec = currentEx.restSeconds.coerceAtLeast(0)
                                    val restEnd = if (restSec > 0) now + restSec * 1000L else null
                                    app.localStore.saveActiveSession(
                                        session.copy(
                                            exercises = updatedExs,
                                            restEndEpochMs = restEnd,
                                            restDurationSeconds = restSec,
                                            updatedAtEpochMs = now,
                                        ),
                                    )
                                    WatchWorkoutService.buzz(context, false)
                                    app.wearClient.sendObject(
                                        WearSyncPaths.CMD_COMPLETE_SET,
                                        WatchCommandPayload(
                                            workoutId = session.workoutId,
                                            workoutExerciseId = currentEx.workoutExerciseId,
                                            setId = currentSet.setId,
                                            weightKg = currentSet.weightKg,
                                            reps = currentSet.reps,
                                            isCompleted = true,
                                        ),
                                    )
                                    if (restEnd != null) {
                                        app.wearClient.sendObject(
                                            WearSyncPaths.CMD_REST_TIMER,
                                            WatchCommandPayload(session.workoutId, restEndEpochMs = restEnd, restDurationSeconds = restSec),
                                        )
                                    }
                                    val updatedCur = updatedExs.first { it.workoutExerciseId == currentEx.workoutExerciseId }
                                    if (updatedCur.sets.all { it.isCompleted } && selectedExIndex < orderedExercises.lastIndex) {
                                        selectedExIndex += 1
                                    }
                                }
                            }
                        },
                        modifier = Modifier.size(54.dp),
                        colors = ButtonDefaults.primaryButtonColors(backgroundColor = WearColors.Emerald),
                    ) {
                        Icon(
                            if (currentEx.category == ExerciseCategory.DURATION) Icons.Default.Timer else Icons.Default.Check,
                            contentDescription = "Complete Set",
                            tint = Color.Black,
                            modifier = Modifier.size(26.dp),
                        )
                    }

                    Button(
                        onClick = { if (selectedExIndex < orderedExercises.lastIndex) selectedExIndex += 1 },
                        enabled = selectedExIndex < orderedExercises.lastIndex,
                        modifier = Modifier.size(36.dp),
                        colors = ButtonDefaults.secondaryButtonColors(backgroundColor = WearColors.SurfaceElevated),
                    ) {
                        Icon(Icons.Default.ChevronRight, contentDescription = "Next", modifier = Modifier.size(20.dp))
                    }
                }

                // Bottom compact utility row: Edit | + | End
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (currentEx.category != ExerciseCategory.DURATION) {
                        Button(
                            onClick = { overlay = WatchOverlay.EDIT_SET },
                            modifier = Modifier.size(34.dp),
                            colors = ButtonDefaults.secondaryButtonColors(backgroundColor = WearColors.SurfaceElevated),
                        ) { Icon(Icons.Default.Edit, contentDescription = "Edit", modifier = Modifier.size(15.dp)) }
                    }
                    Button(
                        onClick = { overlay = WatchOverlay.QUICK_ADD },
                        modifier = Modifier.size(34.dp),
                        colors = ButtonDefaults.secondaryButtonColors(backgroundColor = WearColors.SurfaceElevated),
                    ) { Icon(Icons.Default.Add, contentDescription = "Add", modifier = Modifier.size(16.dp)) }
                    CompactChip(
                        onClick = { overlay = WatchOverlay.FINISH_CONFIRM },
                        label = { Text("End", fontSize = 10.sp, fontWeight = FontWeight.Bold) },
                        colors = ChipDefaults.secondaryChipColors(backgroundColor = Color(0xFF38141E), contentColor = WearColors.Danger),
                    )
                }
            }
        }
    }
}
