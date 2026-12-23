package com.purelift.core.domain

import com.purelift.core.model.Exercise
import com.purelift.core.model.Routine
import com.purelift.core.model.RoutineExercise
import com.purelift.core.model.RoutineExerciseWithSets
import com.purelift.core.model.RoutineSet
import com.purelift.core.model.RoutineWithDetails
import com.purelift.core.model.SetType
import com.purelift.core.model.WorkoutPhase
import com.purelift.core.model.WorkoutWithDetails
import java.util.UUID

object WorkoutToRoutineConverter {

    fun convert(
        workout: WorkoutWithDetails,
        name: String = workout.workout.title,
        folderId: String? = null,
        catalogForMobility: List<Exercise> = emptyList(),
        autoSuggestMobilityIfMissing: Boolean = true,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): RoutineWithDetails {
        val routineId = UUID.randomUUID().toString()
        val routine = Routine(
            id = routineId,
            folderId = folderId,
            name = name,
            notes = workout.workout.notes,
            lastPerformedEpochMs = workout.workout.endedAtEpochMs ?: workout.workout.startedAtEpochMs,
            updatedAtEpochMs = nowEpochMs,
        )

        val convertedExercises = mutableListOf<RoutineExerciseWithSets>()

        fun addExercises(list: List<com.purelift.core.model.WorkoutExerciseWithSets>, phase: WorkoutPhase) {
            list.forEachIndexed { idx, ex ->
                val reId = UUID.randomUUID().toString()
                val re = RoutineExercise(
                    id = reId,
                    routineId = routineId,
                    exerciseId = ex.exercise.id,
                    phase = phase,
                    sortOrder = idx,
                    supersetGroupId = ex.workoutExercise.supersetGroupId,
                    restSeconds = ex.workoutExercise.restSeconds,
                    note = ex.workoutExercise.note,
                )
                val sets = ex.sets.sortedBy { it.setOrder }.mapIndexed { sIdx, s ->
                    RoutineSet(
                        id = UUID.randomUUID().toString(),
                        routineExerciseId = reId,
                        setOrder = sIdx,
                        setType = s.setType,
                        targetWeightKg = s.weightKg,
                        targetRepsMin = s.targetRepsMin ?: s.reps,
                        targetRepsMax = s.targetRepsMax ?: s.reps,
                        targetDurationSeconds = s.durationSeconds,
                        targetDistanceMeters = s.distanceMeters,
                        targetRpe = s.rpe,
                        targetRir = s.rir,
                        perSide = s.perSide,
                    )
                }
                convertedExercises.add(RoutineExerciseWithSets(re, ex.exercise, sets))
            }
        }

        val warmups = workout.warmupExercises
        val mains = workout.mainExercises
        val cooldowns = workout.cooldownExercises

        if (autoSuggestMobilityIfMissing && catalogForMobility.isNotEmpty() && (warmups.isEmpty() || cooldowns.isEmpty())) {
            val suggestion = SmartMobilityRecommender.recommend(
                mainExercises = mains.map { it.exercise },
                catalog = catalogForMobility,
            )
            if (warmups.isEmpty()) {
                convertedExercises.addAll(drillsToRoutineExercises(routineId, suggestion.warmups))
            } else {
                addExercises(warmups, WorkoutPhase.WARMUP)
            }
            addExercises(mains, WorkoutPhase.MAIN)
            if (cooldowns.isEmpty()) {
                convertedExercises.addAll(drillsToRoutineExercises(routineId, suggestion.cooldowns))
            } else {
                addExercises(cooldowns, WorkoutPhase.COOLDOWN)
            }
        } else {
            addExercises(warmups, WorkoutPhase.WARMUP)
            addExercises(mains, WorkoutPhase.MAIN)
            addExercises(cooldowns, WorkoutPhase.COOLDOWN)
        }

        return RoutineWithDetails(routine, convertedExercises)
    }

    /**
     * Checks whether a completed workout drifted from its source routine (exercises, phase counts,
     * set counts, or working weights/targets changed) so the UI can offer "Update Routine".
     */
    fun hasDriftedFromRoutine(workout: WorkoutWithDetails, routine: RoutineWithDetails): Boolean {
        for (phase in WorkoutPhase.entries) {
            val wEx = workout.exercises.filter { it.workoutExercise.phase == phase }.sortedBy { it.workoutExercise.sortOrder }
            val rEx = routine.exercises.filter { it.routineExercise.phase == phase }.sortedBy { it.routineExercise.sortOrder }
            if (wEx.size != rEx.size) return true
            for (i in wEx.indices) {
                if (wEx[i].exercise.id != rEx[i].exercise.id) return true
                if (wEx[i].sets.size != rEx[i].sets.size) return true
                for (s in wEx[i].sets.indices) {
                    val ws = wEx[i].sets[s]
                    val rs = rEx[i].sets[s]
                    if (ws.isCompleted && ws.weightKg != null && rs.targetWeightKg != null &&
                        kotlin.math.abs(ws.weightKg!! - rs.targetWeightKg!!) > 0.1
                    ) {
                        return true
                    }
                }
            }
        }
        return false
    }

    private fun drillsToRoutineExercises(
        routineId: String,
        drills: List<RecommendedDrill>,
    ): List<RoutineExerciseWithSets> = drills.mapIndexed { idx, drill ->
        val reId = UUID.randomUUID().toString()
        val re = RoutineExercise(
            id = reId,
            routineId = routineId,
            exerciseId = drill.exercise.id,
            phase = drill.phase,
            sortOrder = idx,
            restSeconds = 30,
        )
        val sets = List(drill.sets) { sIdx ->
            RoutineSet(
                id = UUID.randomUUID().toString(),
                routineExerciseId = reId,
                setOrder = sIdx,
                setType = SetType.NORMAL,
                targetRepsMin = drill.reps,
                targetRepsMax = drill.reps,
                targetDurationSeconds = drill.durationSeconds,
                perSide = drill.perSide,
            )
        }
        RoutineExerciseWithSets(re, drill.exercise, sets)
    }
}
