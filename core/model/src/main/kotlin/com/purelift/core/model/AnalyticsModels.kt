package com.purelift.core.model

import kotlinx.serialization.Serializable

@Serializable
data class PersonalRecord(
    val id: String,
    val exerciseId: String,
    val workoutId: String,
    val setId: String? = null,
    val prType: PrType,
    val value: Double,
    val weightKg: Double? = null,
    val reps: Int? = null,
    val achievedAtEpochMs: Long,
)

@Serializable
data class WorkoutPrHit(
    val exerciseId: String,
    val exerciseName: String,
    val setId: String?,
    val prType: PrType,
    val value: Double,
    val previousBest: Double?,
)

@Serializable
data class MuscleWeeklyTarget(
    val muscle: MuscleGroup,
    val minSetsPerWeek: Float = 10f,
    val maxSetsPerWeek: Float = 20f,
)

@Serializable
enum class TargetStatus {
    UNDER,
    IN_TARGET,
    OVER,
}

@Serializable
data class MuscleVolumeSummary(
    val muscle: MuscleGroup,
    val effectiveSets: Float,
    val targetMin: Float,
    val targetMax: Float,
    val status: TargetStatus,
    val heatIntensity: Float,
    val primaryExercises: List<String> = emptyList(),
)

@Serializable
data class MobilityAnalyticsSummary(
    val totalCompletedWorkouts: Int,
    val warmupCompletedCount: Int,
    val cooldownCompletedCount: Int,
    val warmupCompletionRate: Float,
    val cooldownCompletionRate: Float,
    val weeklyWarmupMinutes: Int,
    val weeklyCooldownMinutes: Int,
    val monthlyWarmupMinutes: Int,
    val monthlyCooldownMinutes: Int,
)

@Serializable
data class ExerciseProgressPoint(
    val workoutId: String,
    val timestampEpochMs: Long,
    val heaviestWeightKg: Double,
    val estimated1RmKg: Double,
    val bestSetVolumeKg: Double,
    val sessionVolumeKg: Double,
    val totalReps: Int,
)
