package com.purelift.core.sync

import com.purelift.core.model.ExerciseCategory
import com.purelift.core.model.HeartRateSample
import com.purelift.core.model.SetType
import com.purelift.core.model.SideMode
import com.purelift.core.model.WeightUnit
import com.purelift.core.model.WorkoutPhase
import kotlinx.serialization.Serializable

@Serializable
data class SyncedRoutineListPayload(
    val routines: List<SyncedRoutinePayload> = emptyList(),
    val updatedAtEpochMs: Long = 0L,
)

@Serializable
data class SyncedRoutinePayload(
    val id: String,
    val name: String,
    val isFavorite: Boolean = false,
    val lastPerformedEpochMs: Long? = null,
    val exercises: List<SyncedExerciseState> = emptyList(),
)

@Serializable
data class SyncedQuickExercisesPayload(
    val exercises: List<SyncedQuickExercise> = emptyList(),
    val updatedAtEpochMs: Long = 0L,
)

@Serializable
data class SyncedQuickExercise(
    val id: String,
    val name: String,
    val category: ExerciseCategory,
    val defaultPhase: WorkoutPhase,
    val sideMode: SideMode,
    val defaultRestSeconds: Int,
    val unit: WeightUnit,
    val isFavorite: Boolean,
)

@Serializable
data class SyncedExerciseState(
    val workoutExerciseId: String,
    val exerciseId: String,
    val name: String,
    val category: ExerciseCategory,
    val phase: WorkoutPhase,
    val sortOrder: Int,
    val restSeconds: Int,
    val unit: WeightUnit,
    val sets: List<SyncedSetState>,
    val updatedAtEpochMs: Long = 0L,
)

@Serializable
data class SyncedSetState(
    val setId: String,
    val setOrder: Int,
    val setType: SetType,
    val weightKg: Double? = null,
    val reps: Int? = null,
    val durationSeconds: Int? = null,
    val perSide: Boolean = false,
    val isCompleted: Boolean = false,
    val completedAtEpochMs: Long? = null,
    val updatedAtEpochMs: Long = 0L,
)

@Serializable
data class ActiveSessionSyncState(
    val workoutId: String,
    val routineId: String? = null,
    val title: String,
    val startedAtEpochMs: Long,
    val isInProgress: Boolean = true,
    val exercises: List<SyncedExerciseState> = emptyList(),
    val restEndEpochMs: Long? = null,
    val restDurationSeconds: Int = 0,
    val liveHeartRateBpm: Int? = null,
    val activeCaloriesKcal: Double? = null,
    val totalCaloriesKcal: Double? = null,
    val watchWeightStepKg: Double = 2.5,
    val watchWeightStepLb: Double = 5.0,
    val defaultWeightUnit: WeightUnit = WeightUnit.KG,
    val updatedAtEpochMs: Long = 0L,
)

@Serializable
data class CompletedWatchWorkoutPayload(
    val session: ActiveSessionSyncState,
    val endedAtEpochMs: Long,
    val avgHeartRateBpm: Int? = null,
    val maxHeartRateBpm: Int? = null,
    val activeCaloriesKcal: Double? = null,
    val totalCaloriesKcal: Double? = null,
    val heartRateSamples: List<HeartRateSample> = emptyList(),
)

@Serializable
data class WatchCommandPayload(
    val workoutId: String,
    val workoutExerciseId: String? = null,
    val setId: String? = null,
    val exerciseId: String? = null,
    val phase: WorkoutPhase? = null,
    val weightKg: Double? = null,
    val reps: Int? = null,
    val durationSeconds: Int? = null,
    val isCompleted: Boolean? = null,
    val restEndEpochMs: Long? = null,
    val restDurationSeconds: Int? = null,
    val heartRateBpm: Int? = null,
    val activeCaloriesKcal: Double? = null,
    val totalCaloriesKcal: Double? = null,
    val updatedAtEpochMs: Long = System.currentTimeMillis(),
)

@Serializable
data class ComplicationSummaryPayload(
    val workoutsThisWeek: Int = 0,
    val weeklyGoal: Int = 4,
    val currentStreakWeeks: Int = 0,
    val isWorkoutActive: Boolean = false,
    val activeWorkoutTitle: String? = null,
    val watchWeightStepKg: Double = 2.5,
    val watchWeightStepLb: Double = 5.0,
    val defaultWeightUnit: WeightUnit = WeightUnit.KG,
    val sentryDsn: String = "",
    val updatedAtEpochMs: Long = 0L,
)
