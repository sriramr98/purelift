package com.purelift.wear

import android.app.Application
import com.purelift.core.model.ExerciseCategory
import com.purelift.core.model.HeartRateSample
import com.purelift.core.model.SetType
import com.purelift.core.model.SideMode
import com.purelift.core.model.WorkoutPhase
import com.purelift.core.sync.*
import com.purelift.wear.crash.WearCrashTracker
import com.purelift.wear.data.WatchLocalStore
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.UUID

class PureLiftWearApp : Application() {
    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        WearCrashTracker.captureException(throwable, "wearScope")
    }
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO + exceptionHandler)
    lateinit var localStore: WatchLocalStore
        private set
    lateinit var wearClient: WearDataLayerClient
        private set

    private val _liveHrBpm = MutableStateFlow<Int?>(null)
    val liveHrBpm: StateFlow<Int?> = _liveHrBpm

    private val _liveActiveKcal = MutableStateFlow<Double?>(null)
    val liveActiveKcal: StateFlow<Double?> = _liveActiveKcal

    private val _liveTotalKcal = MutableStateFlow<Double?>(null)
    val liveTotalKcal: StateFlow<Double?> = _liveTotalKcal

    val hrSamples = mutableListOf<HeartRateSample>()

    override fun onCreate() {
        super.onCreate()
        WearCrashTracker.install(this, BuildConfig.SENTRY_DSN)
        localStore = WatchLocalStore(this)
        wearClient = WearDataLayerClient(this)
        scope.launch {
            runCatching { flushPendingWorkouts() }
        }
    }

    fun updateLiveMetrics(workoutId: String, bpm: Int?, activeKcal: Double?, totalKcal: Double?) {
        if (bpm != null) {
            _liveHrBpm.value = bpm
            synchronized(hrSamples) {
                hrSamples.add(HeartRateSample(UUID.randomUUID().toString(), workoutId, System.currentTimeMillis(), bpm))
            }
        }
        activeKcal?.let { _liveActiveKcal.value = it }
        totalKcal?.let { _liveTotalKcal.value = it }
        scope.launch {
            wearClient.sendObject(
                WearSyncPaths.CMD_HR_LIVE,
                WatchCommandPayload(
                    workoutId = workoutId,
                    heartRateBpm = bpm,
                    activeCaloriesKcal = activeKcal,
                    totalCaloriesKcal = totalKcal,
                ),
            )
        }
    }

    fun resetLiveMetrics() {
        _liveHrBpm.value = null
        _liveActiveKcal.value = null
        _liveTotalKcal.value = null
        synchronized(hrSamples) { hrSamples.clear() }
    }

    suspend fun startRoutineWorkout(routine: SyncedRoutinePayload?): ActiveSessionSyncState {
        val summary = localStore.getSummary()
        val now = System.currentTimeMillis()
        resetLiveMetrics()
        val session = ActiveSessionSyncState(
            workoutId = UUID.randomUUID().toString(),
            routineId = routine?.id,
            title = routine?.name ?: "Watch Workout",
            startedAtEpochMs = now,
            isInProgress = true,
            exercises = routine?.exercises?.map { ex ->
                ex.copy(
                    workoutExerciseId = UUID.randomUUID().toString(),
                    sets = ex.sets.map { s -> s.copy(setId = UUID.randomUUID().toString(), isCompleted = false, completedAtEpochMs = null, updatedAtEpochMs = now) },
                    updatedAtEpochMs = now,
                )
            }.orEmpty(),
            watchWeightStepKg = summary.watchWeightStepKg,
            watchWeightStepLb = summary.watchWeightStepLb,
            defaultWeightUnit = summary.defaultWeightUnit,
            updatedAtEpochMs = now,
        )
        localStore.saveActiveSession(session)
        return session
    }

    suspend fun addAdHocExercise(quick: SyncedQuickExercise) {
        val current = localStore.getActiveSession() ?: return
        val now = System.currentTimeMillis()
        val weId = UUID.randomUUID().toString()
        val isDur = quick.category == ExerciseCategory.DURATION
        val newEx = SyncedExerciseState(
            workoutExerciseId = weId,
            exerciseId = quick.id,
            name = quick.name,
            category = quick.category,
            phase = quick.defaultPhase,
            sortOrder = current.exercises.count { it.phase == quick.defaultPhase },
            restSeconds = quick.defaultRestSeconds,
            unit = quick.unit,
            sets = List(if (quick.defaultPhase == WorkoutPhase.MAIN) 3 else 2) { idx ->
                SyncedSetState(
                    setId = UUID.randomUUID().toString(),
                    setOrder = idx,
                    setType = SetType.NORMAL,
                    weightKg = if (isDur) null else 20.0,
                    reps = if (isDur) null else 10,
                    durationSeconds = if (isDur) 30 else null,
                    perSide = quick.sideMode == SideMode.PER_SIDE,
                    isCompleted = false,
                    updatedAtEpochMs = now,
                )
            },
            updatedAtEpochMs = now,
        )
        localStore.saveActiveSession(current.copy(exercises = current.exercises + newEx, updatedAtEpochMs = now))
        wearClient.sendObject(
            WearSyncPaths.CMD_ADD_EXERCISE,
            WatchCommandPayload(workoutId = current.workoutId, exerciseId = quick.id, phase = quick.defaultPhase),
        )
    }

    suspend fun finishCurrentWorkout() {
        val current = localStore.getActiveSession() ?: return
        val now = System.currentTimeMillis()
        val samples = synchronized(hrSamples) { hrSamples.toList() }
        val avgHr = samples.takeIf { it.isNotEmpty() }?.map { it.bpm }?.average()?.toInt()
        val maxHr = samples.maxOfOrNull { it.bpm }

        val completed = CompletedWatchWorkoutPayload(
            session = current.copy(isInProgress = false, updatedAtEpochMs = now),
            endedAtEpochMs = now,
            avgHeartRateBpm = avgHr,
            maxHeartRateBpm = maxHr,
            activeCaloriesKcal = _liveActiveKcal.value,
            totalCaloriesKcal = _liveTotalKcal.value,
            heartRateSamples = samples,
        )
        localStore.enqueueCompletedWorkout(completed)
        localStore.saveActiveSession(null)
        resetLiveMetrics()

        // Try immediate send (both MessageClient and DataItem for offline reliability)
        val ok = wearClient.putObject("${WearSyncPaths.COMPLETED_PREFIX}${current.workoutId}", completed, urgent = true)
        if (!ok) {
            wearClient.sendObject("${WearSyncPaths.COMPLETED_PREFIX}${current.workoutId}", completed)
        }
        wearClient.sendObject(WearSyncPaths.CMD_FINISH_WORKOUT, WatchCommandPayload(workoutId = current.workoutId))
    }

    suspend fun flushPendingWorkouts() {
        val pending = localStore.getPendingCompleted()
        for (item in pending) {
            wearClient.putObject("${WearSyncPaths.COMPLETED_PREFIX}${item.session.workoutId}", item, urgent = true)
        }
    }
}
