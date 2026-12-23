package com.purelift.core.domain

import com.purelift.core.model.ExerciseProgressPoint
import com.purelift.core.model.PersonalRecord
import com.purelift.core.model.PrType
import com.purelift.core.model.SetType
import com.purelift.core.model.WorkoutPhase
import com.purelift.core.model.WorkoutPrHit
import com.purelift.core.model.WorkoutWithDetails
import java.util.UUID

object PrCalculator {

    fun epley1Rm(weightKg: Double, reps: Int): Double {
        if (weightKg <= 0.0 || reps <= 0) return 0.0
        return if (reps == 1) weightKg else weightKg * (1.0 + reps / 30.0)
    }

    /**
     * Evaluates PRs for a single workout against prior historical best values per (exerciseId, PrType).
     * Strictly ignores WARMUP and COOLDOWN phases, as well as WARMUP set types.
     */
    fun detectWorkoutPrs(
        workout: WorkoutWithDetails,
        historicalBest: Map<Pair<String, PrType>, Double>,
    ): List<WorkoutPrHit> {
        val hits = mutableListOf<WorkoutPrHit>()
        val runningBest = historicalBest.toMutableMap()

        for (exWithSets in workout.exercises) {
            if (exWithSets.workoutExercise.phase != WorkoutPhase.MAIN) continue
            val exId = exWithSets.exercise.id
            val exName = exWithSets.exercise.name
            val workingSets = exWithSets.sets.filter { it.isCompleted && it.setType != SetType.WARMUP }
            if (workingSets.isEmpty()) continue

            var sessionVolume = 0.0
            var bestSetVolHit: WorkoutPrHit? = null
            var heaviestHit: WorkoutPrHit? = null
            var est1RmHit: WorkoutPrHit? = null

            for (set in workingSets) {
                val weight = set.weightKg ?: 0.0
                val reps = set.reps ?: 0
                if (weight <= 0.0 || reps <= 0) continue

                val setVol = weight * reps
                sessionVolume += setVol
                val est1Rm = epley1Rm(weight, reps)

                val prevWeight = runningBest[exId to PrType.HEAVIEST_WEIGHT]
                if (prevWeight == null || weight > prevWeight + 1e-6) {
                    if (weight > (heaviestHit?.value ?: -1.0)) {
                        heaviestHit = WorkoutPrHit(exId, exName, set.id, PrType.HEAVIEST_WEIGHT, weight, prevWeight)
                    }
                    runningBest[exId to PrType.HEAVIEST_WEIGHT] = weight
                }

                val prev1Rm = runningBest[exId to PrType.ESTIMATED_1RM]
                if (prev1Rm == null || est1Rm > prev1Rm + 1e-6) {
                    if (est1Rm > (est1RmHit?.value ?: -1.0)) {
                        est1RmHit = WorkoutPrHit(exId, exName, set.id, PrType.ESTIMATED_1RM, est1Rm, prev1Rm)
                    }
                    runningBest[exId to PrType.ESTIMATED_1RM] = est1Rm
                }

                val prevSetVol = runningBest[exId to PrType.BEST_SET_VOLUME]
                if (prevSetVol == null || setVol > prevSetVol + 1e-6) {
                    if (setVol > (bestSetVolHit?.value ?: -1.0)) {
                        bestSetVolHit = WorkoutPrHit(exId, exName, set.id, PrType.BEST_SET_VOLUME, setVol, prevSetVol)
                    }
                    runningBest[exId to PrType.BEST_SET_VOLUME] = setVol
                }
            }

            heaviestHit?.let(hits::add)
            est1RmHit?.let(hits::add)
            bestSetVolHit?.let(hits::add)

            if (sessionVolume > 0.0) {
                val prevSessionVol = runningBest[exId to PrType.BEST_SESSION_VOLUME]
                if (prevSessionVol == null || sessionVolume > prevSessionVol + 1e-6) {
                    hits.add(WorkoutPrHit(exId, exName, null, PrType.BEST_SESSION_VOLUME, sessionVolume, prevSessionVol))
                    runningBest[exId to PrType.BEST_SESSION_VOLUME] = sessionVolume
                }
            }
        }
        return hits
    }

    /**
     * Recomputes all PersonalRecord rows from scratch in chronological order.
     * Used after finishing, editing, deleting, or importing workouts.
     */
    fun recalculateAllPrs(completedWorkouts: List<WorkoutWithDetails>): List<PersonalRecord> {
        val sorted = completedWorkouts
            .filter { !it.workout.isInProgress }
            .sortedBy { it.workout.startedAtEpochMs }

        val bests = mutableMapOf<Pair<String, PrType>, Double>()
        val records = mutableMapOf<Pair<String, PrType>, PersonalRecord>()

        for (workout in sorted) {
            val workoutTime = workout.workout.endedAtEpochMs ?: workout.workout.startedAtEpochMs
            for (exWithSets in workout.exercises) {
                if (exWithSets.workoutExercise.phase != WorkoutPhase.MAIN) continue
                val exId = exWithSets.exercise.id
                val workingSets = exWithSets.sets.filter { it.isCompleted && it.setType != SetType.WARMUP }
                var sessionVolume = 0.0

                for (set in workingSets) {
                    val weight = set.weightKg ?: 0.0
                    val reps = set.reps ?: 0
                    if (weight <= 0.0 || reps <= 0) continue

                    val setVol = weight * reps
                    sessionVolume += setVol
                    val est1Rm = epley1Rm(weight, reps)
                    val achievedAt = set.completedAtEpochMs ?: workoutTime

                    val candidates = listOf(
                        PrType.HEAVIEST_WEIGHT to weight,
                        PrType.ESTIMATED_1RM to est1Rm,
                        PrType.BEST_SET_VOLUME to setVol,
                    )
                    for ((type, value) in candidates) {
                        val key = exId to type
                        val prev = bests[key]
                        if (prev == null || value > prev + 1e-6) {
                            bests[key] = value
                            records[key] = PersonalRecord(
                                id = UUID.nameUUIDFromBytes("${exId}_${type.name}".toByteArray()).toString(),
                                exerciseId = exId,
                                workoutId = workout.workout.id,
                                setId = set.id,
                                prType = type,
                                value = value,
                                weightKg = weight,
                                reps = reps,
                                achievedAtEpochMs = achievedAt,
                            )
                        }
                    }
                }

                if (sessionVolume > 0.0) {
                    val key = exId to PrType.BEST_SESSION_VOLUME
                    val prev = bests[key]
                    if (prev == null || sessionVolume > prev + 1e-6) {
                        bests[key] = sessionVolume
                        records[key] = PersonalRecord(
                            id = UUID.nameUUIDFromBytes("${exId}_${PrType.BEST_SESSION_VOLUME.name}".toByteArray()).toString(),
                            exerciseId = exId,
                            workoutId = workout.workout.id,
                            setId = null,
                            prType = PrType.BEST_SESSION_VOLUME,
                            value = sessionVolume,
                            weightKg = null,
                            reps = null,
                            achievedAtEpochMs = workoutTime,
                        )
                    }
                }
            }
        }
        return records.values.toList()
    }

    fun buildExerciseProgressSeries(
        exerciseId: String,
        completedWorkouts: List<WorkoutWithDetails>,
    ): List<ExerciseProgressPoint> {
        return completedWorkouts
            .filter { !it.workout.isInProgress }
            .sortedBy { it.workout.startedAtEpochMs }
            .mapNotNull { w ->
                val sets = w.exercises
                    .filter { it.workoutExercise.phase == WorkoutPhase.MAIN && it.exercise.id == exerciseId }
                    .flatMap { it.sets }
                    .filter { it.isCompleted && it.setType != SetType.WARMUP }

                if (sets.isEmpty()) return@mapNotNull null

                var heaviest = 0.0
                var best1Rm = 0.0
                var bestSetVol = 0.0
                var sessionVol = 0.0
                var totalReps = 0

                for (set in sets) {
                    val weight = set.weightKg ?: 0.0
                    val reps = set.reps ?: 0
                    val setVol = weight * reps
                    heaviest = maxOf(heaviest, weight)
                    best1Rm = maxOf(best1Rm, epley1Rm(weight, reps))
                    bestSetVol = maxOf(bestSetVol, setVol)
                    sessionVol += setVol
                    totalReps += reps
                }

                ExerciseProgressPoint(
                    workoutId = w.workout.id,
                    timestampEpochMs = w.workout.startedAtEpochMs,
                    heaviestWeightKg = heaviest,
                    estimated1RmKg = best1Rm,
                    bestSetVolumeKg = bestSetVol,
                    sessionVolumeKg = sessionVol,
                    totalReps = totalReps,
                )
            }
    }
}
