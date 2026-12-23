package com.purelift.core.model

import kotlinx.serialization.Serializable

@Serializable
data class Workout(
    val id: String,
    val routineId: String? = null,
    val title: String,
    val notes: String = "",
    val startedAtEpochMs: Long,
    val endedAtEpochMs: Long? = null,
    val isInProgress: Boolean = true,
    val warmupCompleted: Boolean = false,
    val cooldownCompleted: Boolean = false,
    val warmupSkipped: Boolean = false,
    val cooldownSkipped: Boolean = false,
    val warmupDurationSeconds: Int = 0,
    val cooldownDurationSeconds: Int = 0,
    val avgHeartRateBpm: Int? = null,
    val maxHeartRateBpm: Int? = null,
    val activeCaloriesKcal: Double? = null,
    val totalCaloriesKcal: Double? = null,
    val healthConnectRecordId: String? = null,
    val originDevice: OriginDevice = OriginDevice.PHONE,
    val updatedAtEpochMs: Long = startedAtEpochMs,
) {
    val totalDurationSeconds: Long
        get() = ((endedAtEpochMs ?: startedAtEpochMs) - startedAtEpochMs).coerceAtLeast(0L) / 1000L
}

@Serializable
data class WorkoutExercise(
    val id: String,
    val workoutId: String,
    val exerciseId: String,
    val phase: WorkoutPhase = WorkoutPhase.MAIN,
    val sortOrder: Int = 0,
    val supersetGroupId: Int? = null,
    val restSeconds: Int? = null,
    val note: String = "",
    val unitOverride: WeightUnit? = null,
    val updatedAtEpochMs: Long = 0L,
)

@Serializable
data class WorkoutSet(
    val id: String,
    val workoutExerciseId: String,
    val setOrder: Int = 0,
    val setType: SetType = SetType.NORMAL,
    val weightKg: Double? = null,
    val reps: Int? = null,
    val durationSeconds: Int? = null,
    val distanceMeters: Double? = null,
    val rpe: Float? = null,
    val rir: Int? = null,
    val perSide: Boolean = false,
    val targetRepsMin: Int? = null,
    val targetRepsMax: Int? = null,
    val isCompleted: Boolean = false,
    val completedAtEpochMs: Long? = null,
    val updatedAtEpochMs: Long = 0L,
)

@Serializable
data class HeartRateSample(
    val id: String,
    val workoutId: String,
    val timestampEpochMs: Long,
    val bpm: Int,
)

@Serializable
data class WorkoutExerciseWithSets(
    val workoutExercise: WorkoutExercise,
    val exercise: Exercise,
    val sets: List<WorkoutSet>,
)

@Serializable
data class WorkoutWithDetails(
    val workout: Workout,
    val exercises: List<WorkoutExerciseWithSets>,
    val heartRateSamples: List<HeartRateSample> = emptyList(),
) {
    val warmupExercises: List<WorkoutExerciseWithSets>
        get() = exercises.filter { it.workoutExercise.phase == WorkoutPhase.WARMUP }.sortedBy { it.workoutExercise.sortOrder }

    val mainExercises: List<WorkoutExerciseWithSets>
        get() = exercises.filter { it.workoutExercise.phase == WorkoutPhase.MAIN }.sortedBy { it.workoutExercise.sortOrder }

    val cooldownExercises: List<WorkoutExerciseWithSets>
        get() = exercises.filter { it.workoutExercise.phase == WorkoutPhase.COOLDOWN }.sortedBy { it.workoutExercise.sortOrder }

    /**
     * Strength working volume excludes WARMUP and COOLDOWN phases, as well as WARMUP set types.
     */
    val workingVolumeKg: Double
        get() = mainExercises.sumOf { ex ->
            ex.sets.filter { it.isCompleted && it.setType != SetType.WARMUP }
                .sumOf { set -> (set.weightKg ?: 0.0) * (set.reps ?: 0) }
        }

    val workingSetsCount: Int
        get() = mainExercises.sumOf { ex ->
            ex.sets.count { it.isCompleted && it.setType != SetType.WARMUP }
        }
}
