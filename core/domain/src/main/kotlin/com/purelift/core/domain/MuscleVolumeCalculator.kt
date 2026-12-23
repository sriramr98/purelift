package com.purelift.core.domain

import com.purelift.core.model.MobilityAnalyticsSummary
import com.purelift.core.model.MuscleGroup
import com.purelift.core.model.MuscleVolumeSummary
import com.purelift.core.model.MuscleWeeklyTarget
import com.purelift.core.model.SetType
import com.purelift.core.model.TargetStatus
import com.purelift.core.model.WorkoutPhase
import com.purelift.core.model.WorkoutWithDetails

object MuscleVolumeCalculator {

    val trackedHypertrophyMuscles: List<MuscleGroup> = listOf(
        MuscleGroup.CHEST,
        MuscleGroup.LATS,
        MuscleGroup.UPPER_BACK,
        MuscleGroup.LOWER_BACK,
        MuscleGroup.TRAPS,
        MuscleGroup.FRONT_DELTS,
        MuscleGroup.SIDE_DELTS,
        MuscleGroup.REAR_DELTS,
        MuscleGroup.BICEPS,
        MuscleGroup.TRICEPS,
        MuscleGroup.FOREARMS,
        MuscleGroup.QUADS,
        MuscleGroup.HAMSTRINGS,
        MuscleGroup.GLUTES,
        MuscleGroup.ADDUCTORS,
        MuscleGroup.ABDUCTORS,
        MuscleGroup.CALVES,
        MuscleGroup.ABS,
        MuscleGroup.OBLIQUES,
    )

    fun defaultWeeklyTargets(): List<MuscleWeeklyTarget> = trackedHypertrophyMuscles.map { muscle ->
        val (min, max) = when (muscle) {
            MuscleGroup.CHEST, MuscleGroup.LATS, MuscleGroup.UPPER_BACK, MuscleGroup.QUADS -> 10f to 20f
            MuscleGroup.HAMSTRINGS, MuscleGroup.GLUTES, MuscleGroup.SIDE_DELTS,
            MuscleGroup.BICEPS, MuscleGroup.TRICEPS, MuscleGroup.CALVES, MuscleGroup.ABS -> 8f to 16f
            else -> 4f to 12f
        }
        MuscleWeeklyTarget(muscle = muscle, minSetsPerWeek = min, maxSetsPerWeek = max)
    }

    /**
     * Computes weekly sets-per-muscle.
     * Primary muscle = 1.0 set, secondary muscle = 0.5 set.
     * Strictly counts MAIN phase completed non-WARMUP sets only.
     */
    fun calculateWeeklyMuscleVolume(
        workoutsInWindow: List<WorkoutWithDetails>,
        targets: List<MuscleWeeklyTarget>,
    ): List<MuscleVolumeSummary> {
        val targetMap = targets.associateBy { it.muscle }
        val setCounts = mutableMapOf<MuscleGroup, Float>()
        val contributingExercises = mutableMapOf<MuscleGroup, MutableSet<String>>()

        for (workout in workoutsInWindow) {
            if (workout.workout.isInProgress) continue
            for (exWithSets in workout.exercises) {
                if (exWithSets.workoutExercise.phase != WorkoutPhase.MAIN) continue
                val workingSets = exWithSets.sets.count { it.isCompleted && it.setType != SetType.WARMUP }
                if (workingSets == 0) continue

                val primary = exWithSets.exercise.primaryMuscle
                setCounts[primary] = (setCounts[primary] ?: 0f) + workingSets.toFloat()
                contributingExercises.getOrPut(primary) { linkedSetOf() }.add(exWithSets.exercise.name)

                for (secondary in exWithSets.exercise.secondaryMuscles) {
                    setCounts[secondary] = (setCounts[secondary] ?: 0f) + workingSets * 0.5f
                    contributingExercises.getOrPut(secondary) { linkedSetOf() }.add(exWithSets.exercise.name)
                }
            }
        }

        val maxSetsObserved = (setCounts.values.maxOrNull() ?: 1f).coerceAtLeast(1f)
        return trackedHypertrophyMuscles.map { muscle ->
            val target = targetMap[muscle] ?: MuscleWeeklyTarget(muscle, 8f, 16f)
            val sets = setCounts[muscle] ?: 0f
            val status = when {
                sets < target.minSetsPerWeek -> TargetStatus.UNDER
                sets > target.maxSetsPerWeek -> TargetStatus.OVER
                else -> TargetStatus.IN_TARGET
            }
            val denominator = maxOf(target.maxSetsPerWeek, maxSetsObserved, 1f)
            MuscleVolumeSummary(
                muscle = muscle,
                effectiveSets = sets,
                targetMin = target.minSetsPerWeek,
                targetMax = target.maxSetsPerWeek,
                status = status,
                heatIntensity = (sets / denominator).coerceIn(0f, 1f),
                primaryExercises = contributingExercises[muscle]?.toList().orEmpty(),
            )
        }
    }

    /**
     * Separate analytics card tracking warm-up & cool-down adherence and mobility minutes.
     */
    fun calculateMobilityAnalytics(
        allCompletedWorkouts: List<WorkoutWithDetails>,
        nowEpochMs: Long,
    ): MobilityAnalyticsSummary {
        val completed = allCompletedWorkouts.filter { !it.workout.isInProgress }
        val weekAgo = nowEpochMs - 7L * 24 * 60 * 60 * 1000
        val monthAgo = nowEpochMs - 30L * 24 * 60 * 60 * 1000

        val warmupDone = completed.count { it.workout.warmupCompleted }
        val cooldownDone = completed.count { it.workout.cooldownCompleted }
        val total = completed.size

        fun phaseDurationSeconds(w: WorkoutWithDetails, phase: WorkoutPhase): Int {
            val recorded = when (phase) {
                WorkoutPhase.WARMUP -> w.workout.warmupDurationSeconds
                WorkoutPhase.COOLDOWN -> w.workout.cooldownDurationSeconds
                WorkoutPhase.MAIN -> 0
            }
            if (recorded > 0) return recorded
            // Fallback estimate from completed mobility drill durations or 30s per completed set
            return w.exercises
                .filter { it.workoutExercise.phase == phase }
                .flatMap { it.sets }
                .filter { it.isCompleted }
                .sumOf { set ->
                    val base = set.durationSeconds ?: ((set.reps ?: 10) * 3)
                    if (set.perSide) base * 2 else base
                }
        }

        val weeklyWorkouts = completed.filter { it.workout.startedAtEpochMs >= weekAgo }
        val monthlyWorkouts = completed.filter { it.workout.startedAtEpochMs >= monthAgo }

        return MobilityAnalyticsSummary(
            totalCompletedWorkouts = total,
            warmupCompletedCount = warmupDone,
            cooldownCompletedCount = cooldownDone,
            warmupCompletionRate = if (total == 0) 0f else warmupDone.toFloat() / total,
            cooldownCompletionRate = if (total == 0) 0f else cooldownDone.toFloat() / total,
            weeklyWarmupMinutes = weeklyWorkouts.sumOf { phaseDurationSeconds(it, WorkoutPhase.WARMUP) } / 60,
            weeklyCooldownMinutes = weeklyWorkouts.sumOf { phaseDurationSeconds(it, WorkoutPhase.COOLDOWN) } / 60,
            monthlyWarmupMinutes = monthlyWorkouts.sumOf { phaseDurationSeconds(it, WorkoutPhase.WARMUP) } / 60,
            monthlyCooldownMinutes = monthlyWorkouts.sumOf { phaseDurationSeconds(it, WorkoutPhase.COOLDOWN) } / 60,
        )
    }
}
