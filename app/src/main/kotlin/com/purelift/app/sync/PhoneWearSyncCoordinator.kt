package com.purelift.app.sync

import com.purelift.app.AppContainer
import com.purelift.core.domain.UnitConverter
import com.purelift.core.model.Exercise
import com.purelift.core.model.OriginDevice
import com.purelift.core.model.RoutineWithDetails
import com.purelift.core.model.UserPreferences
import com.purelift.core.model.Workout
import com.purelift.core.model.WorkoutExercise
import com.purelift.core.model.WorkoutExerciseWithSets
import com.purelift.core.model.WorkoutPhase
import com.purelift.core.model.WorkoutSet
import com.purelift.core.model.WorkoutWithDetails
import com.purelift.core.sync.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

class PhoneWearSyncCoordinator(private val container: AppContainer) {

    private val _liveHeartRate = MutableStateFlow<Int?>(null)
    val liveHeartRate: StateFlow<Int?> = _liveHeartRate

    private val _liveCalories = MutableStateFlow<Double?>(null)
    val liveCalories: StateFlow<Double?> = _liveCalories

    private val _connectedWatchName = MutableStateFlow<String?>(null)
    val connectedWatchName: StateFlow<String?> = _connectedWatchName

    fun startObserving() {
        container.restTimer.onTimerChanged = { endMs, durationSec ->
            container.appScope.launch {
                val active = container.workoutRepo.getActiveWorkout() ?: return@launch
                container.wearClient.sendObject(
                    WearSyncPaths.CMD_REST_TIMER,
                    WatchCommandPayload(
                        workoutId = active.workout.id,
                        restEndEpochMs = endMs,
                        restDurationSeconds = durationSec,
                    ),
                )
            }
        }

        container.appScope.launch {
            refreshWatchConnection()
        }

        container.appScope.launch {
            combine(
                container.routineRepo.observeRoutines(),
                container.prefsRepo.preferences,
            ) { routines, prefs -> routines to prefs }
                .collectLatest { (routines, prefs) ->
                    pushRoutinesAndQuickExercises(routines, prefs)
                }
        }

        container.appScope.launch {
            combine(
                container.workoutRepo.observeCompletedWorkouts(),
                container.workoutRepo.observeActiveWorkout(),
                container.prefsRepo.preferences,
            ) { completed, active, prefs -> Triple(completed, active, prefs) }
                .collectLatest { (completed, active, prefs) ->
                    pushComplicationSummary(completed, active, prefs)
                }
        }

        container.appScope.launch {
            combine(
                container.workoutRepo.observeActiveWorkout(),
                container.prefsRepo.preferences,
            ) { active, prefs -> active to prefs }
                .collectLatest { (active, prefs) ->
                    pushActiveSession(active, prefs)
                }
        }
    }

    suspend fun refreshWatchConnection() {
        val nodes = container.wearClient.getConnectedNodes()
        _connectedWatchName.value = nodes.firstOrNull()?.displayName
    }

    suspend fun pushAllNow() {
        refreshWatchConnection()
        val prefs = container.prefsRepo.getCurrent()
        val routines = container.routineRepo.getRoutines()
        val completed = container.workoutRepo.getCompletedWorkouts()
        val active = container.workoutRepo.getActiveWorkout()
        pushRoutinesAndQuickExercises(routines, prefs)
        pushComplicationSummary(completed, active, prefs)
        pushActiveSession(active, prefs)
    }

    private suspend fun pushRoutinesAndQuickExercises(
        routines: List<RoutineWithDetails>,
        prefs: UserPreferences,
    ) {
        val syncedRoutines = routines.map { r ->
            SyncedRoutinePayload(
                id = r.routine.id,
                name = r.routine.name,
                isFavorite = r.routine.isFavorite,
                lastPerformedEpochMs = r.routine.lastPerformedEpochMs,
                exercises = r.exercises.map { re ->
                    SyncedExerciseState(
                        workoutExerciseId = re.routineExercise.id,
                        exerciseId = re.exercise.id,
                        name = re.exercise.name,
                        category = re.exercise.category,
                        phase = re.routineExercise.phase,
                        sortOrder = re.routineExercise.sortOrder,
                        restSeconds = re.routineExercise.restSeconds ?: re.exercise.defaultRestSeconds,
                        unit = UnitConverter.effectiveWeightUnit(re.exercise, prefs),
                        sets = re.sets.map { s ->
                            SyncedSetState(
                                setId = s.id,
                                setOrder = s.setOrder,
                                setType = s.setType,
                                weightKg = s.targetWeightKg,
                                reps = s.targetRepsMin,
                                durationSeconds = s.targetDurationSeconds,
                                perSide = s.perSide,
                                isCompleted = false,
                            )
                        },
                    )
                },
            )
        }
        container.wearClient.putObject(
            WearSyncPaths.ROUTINES,
            SyncedRoutineListPayload(syncedRoutines, System.currentTimeMillis()),
        )

        val allExercises = container.exerciseRepo.getAll()
        val recentIds = container.workoutRepo.getRecentExerciseIds(25).toSet()
        val quick = allExercises
            .filter { it.isFavorite || it.id in recentIds }
            .ifEmpty { allExercises.filter { it.defaultPhase == WorkoutPhase.MAIN }.take(20) }
            .take(35)
            .map { ex ->
                SyncedQuickExercise(
                    id = ex.id,
                    name = ex.name,
                    category = ex.category,
                    defaultPhase = ex.defaultPhase,
                    sideMode = ex.sideMode,
                    defaultRestSeconds = ex.defaultRestSeconds,
                    unit = UnitConverter.effectiveWeightUnit(ex, prefs),
                    isFavorite = ex.isFavorite,
                )
            }
        container.wearClient.putObject(
            WearSyncPaths.QUICK_EXERCISES,
            SyncedQuickExercisesPayload(quick, System.currentTimeMillis()),
        )
    }

    private suspend fun pushComplicationSummary(
        completed: List<WorkoutWithDetails>,
        active: WorkoutWithDetails?,
        prefs: UserPreferences,
    ) {
        val zone = ZoneId.systemDefault()
        val startOfWeek = Instant.now().atZone(zone).toLocalDate()
            .minusDays(Instant.now().atZone(zone).dayOfWeek.value.toLong() - 1L)
            .atStartOfDay(zone).toInstant().toEpochMilli()
        val countThisWeek = completed.count { it.workout.startedAtEpochMs >= startOfWeek }

        // Compute consecutive week streak
        val activeWeeks = completed.map {
            val d = Instant.ofEpochMilli(it.workout.startedAtEpochMs).atZone(zone).toLocalDate()
            ChronoUnit.WEEKS.between(
                d.minusDays(d.dayOfWeek.value.toLong() - 1L),
                Instant.now().atZone(zone).toLocalDate().let { today -> today.minusDays(today.dayOfWeek.value.toLong() - 1L) },
            )
        }.toSet()
        var streak = 0
        var weekOffset = 0L
        if (0L !in activeWeeks && 1L in activeWeeks) weekOffset = 1L
        while (weekOffset in activeWeeks) {
            streak++
            weekOffset++
        }

        container.wearClient.putObject(
            WearSyncPaths.SUMMARY,
            ComplicationSummaryPayload(
                workoutsThisWeek = countThisWeek,
                weeklyGoal = prefs.weeklyWorkoutGoal,
                currentStreakWeeks = streak,
                isWorkoutActive = active != null,
                activeWorkoutTitle = active?.workout?.title,
                watchWeightStepKg = prefs.watchWeightStepKg,
                watchWeightStepLb = prefs.watchWeightStepLb,
                defaultWeightUnit = prefs.defaultWeightUnit,
                sentryDsn = com.purelift.app.crash.CrashTracker.getConfiguredDsn(container.appContext),
                updatedAtEpochMs = System.currentTimeMillis(),
            ),
        )
    }

    private suspend fun pushActiveSession(active: WorkoutWithDetails?, prefs: UserPreferences) {
        if (active == null) {
            _liveHeartRate.value = null
            _liveCalories.value = null
            container.wearClient.deleteDataPath(WearSyncPaths.ACTIVE_SESSION)
            return
        }
        val timerState = container.restTimer.state.value
        val payload = ActiveSessionSyncState(
            workoutId = active.workout.id,
            routineId = active.workout.routineId,
            title = active.workout.title,
            startedAtEpochMs = active.workout.startedAtEpochMs,
            isInProgress = true,
            exercises = active.exercises.map { ex ->
                SyncedExerciseState(
                    workoutExerciseId = ex.workoutExercise.id,
                    exerciseId = ex.exercise.id,
                    name = ex.exercise.name,
                    category = ex.exercise.category,
                    phase = ex.workoutExercise.phase,
                    sortOrder = ex.workoutExercise.sortOrder,
                    restSeconds = ex.workoutExercise.restSeconds ?: ex.exercise.defaultRestSeconds,
                    unit = UnitConverter.effectiveWeightUnit(ex.exercise, prefs, ex.workoutExercise.unitOverride),
                    sets = ex.sets.map { s ->
                        SyncedSetState(
                            setId = s.id,
                            setOrder = s.setOrder,
                            setType = s.setType,
                            weightKg = s.weightKg,
                            reps = s.reps,
                            durationSeconds = s.durationSeconds,
                            perSide = s.perSide,
                            isCompleted = s.isCompleted,
                            completedAtEpochMs = s.completedAtEpochMs,
                            updatedAtEpochMs = s.updatedAtEpochMs,
                        )
                    },
                    updatedAtEpochMs = ex.workoutExercise.updatedAtEpochMs,
                )
            },
            restEndEpochMs = timerState.endEpochMs,
            restDurationSeconds = timerState.totalSeconds,
            liveHeartRateBpm = _liveHeartRate.value,
            activeCaloriesKcal = _liveCalories.value,
            watchWeightStepKg = prefs.watchWeightStepKg,
            watchWeightStepLb = prefs.watchWeightStepLb,
            defaultWeightUnit = prefs.defaultWeightUnit,
            updatedAtEpochMs = active.workout.updatedAtEpochMs,
        )
        container.wearClient.putObject(WearSyncPaths.ACTIVE_SESSION, payload, urgent = true)
    }

    suspend fun handleWatchCommand(path: String, payloadJson: String) {
        val json = container.wearClient.json
        when (path) {
            WearSyncPaths.CMD_REQUEST_SYNC -> pushAllNow()
            WearSyncPaths.CMD_HR_LIVE -> {
                val cmd = runCatching { json.decodeFromString<WatchCommandPayload>(payloadJson) }.getOrNull() ?: return
                cmd.heartRateBpm?.let { _liveHeartRate.value = it }
                cmd.activeCaloriesKcal?.let { _liveCalories.value = it }
            }
            WearSyncPaths.CMD_REST_TIMER -> {
                val cmd = runCatching { json.decodeFromString<WatchCommandPayload>(payloadJson) }.getOrNull() ?: return
                container.restTimer.syncFromRemote(cmd.restEndEpochMs, cmd.restDurationSeconds ?: 0)
            }
            WearSyncPaths.CMD_COMPLETE_SET, WearSyncPaths.CMD_UPDATE_SET -> {
                val cmd = runCatching { json.decodeFromString<WatchCommandPayload>(payloadJson) }.getOrNull() ?: return
                val active = container.workoutRepo.getActiveWorkout() ?: return
                if (active.workout.id != cmd.workoutId) return
                val set = active.exercises.flatMap { it.sets }.firstOrNull { it.id == cmd.setId } ?: return
                val updated = set.copy(
                    weightKg = cmd.weightKg ?: set.weightKg,
                    reps = cmd.reps ?: set.reps,
                    durationSeconds = cmd.durationSeconds ?: set.durationSeconds,
                    isCompleted = cmd.isCompleted ?: set.isCompleted,
                    completedAtEpochMs = if (cmd.isCompleted == true) System.currentTimeMillis() else set.completedAtEpochMs,
                    updatedAtEpochMs = System.currentTimeMillis(),
                )
                container.workoutRepo.upsertWorkoutSet(updated)
            }
            WearSyncPaths.CMD_ADD_EXERCISE -> {
                val cmd = runCatching { json.decodeFromString<WatchCommandPayload>(payloadJson) }.getOrNull() ?: return
                val active = container.workoutRepo.getActiveWorkout() ?: return
                val exId = cmd.exerciseId ?: return
                val exercise = container.exerciseRepo.getById(exId) ?: return
                container.workoutRepo.addExerciseToWorkout(
                    workoutId = active.workout.id,
                    exercise = exercise,
                    phase = cmd.phase ?: exercise.defaultPhase,
                )
            }
            WearSyncPaths.CMD_FINISH_WORKOUT -> {
                val cmd = runCatching { json.decodeFromString<WatchCommandPayload>(payloadJson) }.getOrNull() ?: return
                val active = container.workoutRepo.getActiveWorkout() ?: return
                if (active.workout.id == cmd.workoutId) {
                    val (finished, _) = container.workoutRepo.finishWorkout(cmd.workoutId)
                    if (container.prefsRepo.getCurrent().healthConnectAutoSync) {
                        container.healthConnect.writeCompletedWorkout(finished).onSuccess { hcId ->
                            container.workoutRepo.setHealthConnectRecordId(finished.workout.id, hcId)
                        }
                    }
                }
            }
        }
    }

    suspend fun handleCompletedWatchWorkout(payloadJson: String) {
        val payload = runCatching {
            container.wearClient.json.decodeFromString<CompletedWatchWorkoutPayload>(payloadJson)
        }.getOrNull() ?: return

        val exercisesById = container.exerciseRepo.getAll().associateBy { it.id }
        val s = payload.session
        val warmupDone = s.exercises.any { it.phase == WorkoutPhase.WARMUP && it.sets.any { st -> st.isCompleted } }
        val cooldownDone = s.exercises.any { it.phase == WorkoutPhase.COOLDOWN && it.sets.any { st -> st.isCompleted } }

        val workout = Workout(
            id = s.workoutId,
            routineId = s.routineId,
            title = s.title,
            startedAtEpochMs = s.startedAtEpochMs,
            endedAtEpochMs = payload.endedAtEpochMs,
            isInProgress = false,
            warmupCompleted = warmupDone,
            cooldownCompleted = cooldownDone,
            avgHeartRateBpm = payload.avgHeartRateBpm,
            maxHeartRateBpm = payload.maxHeartRateBpm,
            activeCaloriesKcal = payload.activeCaloriesKcal,
            totalCaloriesKcal = payload.totalCaloriesKcal,
            originDevice = OriginDevice.WATCH,
            updatedAtEpochMs = payload.endedAtEpochMs,
        )

        val weList = s.exercises.mapNotNull { se ->
            val ex: Exercise = exercisesById[se.exerciseId] ?: return@mapNotNull null
            WorkoutExerciseWithSets(
                workoutExercise = WorkoutExercise(
                    id = se.workoutExerciseId,
                    workoutId = s.workoutId,
                    exerciseId = ex.id,
                    phase = se.phase,
                    sortOrder = se.sortOrder,
                    restSeconds = se.restSeconds,
                    unitOverride = se.unit,
                    updatedAtEpochMs = se.updatedAtEpochMs,
                ),
                exercise = ex,
                sets = se.sets.map { st ->
                    WorkoutSet(
                        id = st.setId,
                        workoutExerciseId = se.workoutExerciseId,
                        setOrder = st.setOrder,
                        setType = st.setType,
                        weightKg = st.weightKg,
                        reps = st.reps,
                        durationSeconds = st.durationSeconds,
                        perSide = st.perSide,
                        isCompleted = st.isCompleted,
                        completedAtEpochMs = st.completedAtEpochMs,
                        updatedAtEpochMs = st.updatedAtEpochMs,
                    )
                },
            )
        }

        val full = WorkoutWithDetails(workout, weList, payload.heartRateSamples)
        container.workoutRepo.saveFullWorkout(full, recalculatePrs = true)

        // Single-writer Health Connect sync now that full Watch HR & calories arrived
        if (container.prefsRepo.preferences.first().healthConnectAutoSync) {
            container.healthConnect.writeCompletedWorkout(full).onSuccess { hcId ->
                container.workoutRepo.setHealthConnectRecordId(full.workout.id, hcId)
            }
        }

        // Send ACK back so Watch Ultra can clear its offline queue
        container.wearClient.sendMessageToAllNodes("${WearSyncPaths.ACK_PREFIX}${s.workoutId}", s.workoutId)
        container.wearClient.deleteDataPath("${WearSyncPaths.COMPLETED_PREFIX}${s.workoutId}")
    }
}
