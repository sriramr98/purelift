package com.purelift.core.domain

import com.purelift.core.model.Exercise
import com.purelift.core.model.ExerciseCategory
import com.purelift.core.model.MuscleGroup
import com.purelift.core.model.SideMode
import com.purelift.core.model.WorkoutPhase
import kotlin.random.Random

data class RecommendedDrill(
    val exercise: Exercise,
    val phase: WorkoutPhase,
    val sets: Int,
    val reps: Int?,
    val durationSeconds: Int?,
    val perSide: Boolean,
    val score: Double,
)

data class RecommendedMobility(
    val warmups: List<RecommendedDrill>,
    val cooldowns: List<RecommendedDrill>,
)

object SmartMobilityRecommender {

    /**
     * Suggests dynamic warm-up drills and static cool-down stretches tailored to the muscles
     * hit by that day's Main exercises.
     */
    fun recommend(
        mainExercises: List<Exercise>,
        catalog: List<Exercise>,
        warmupCount: Int = 5,
        cooldownCount: Int = 5,
        seed: Int? = null,
    ): RecommendedMobility {
        val muscleWeights = mutableMapOf<MuscleGroup, Double>()
        for (ex in mainExercises) {
            muscleWeights[ex.primaryMuscle] = (muscleWeights[ex.primaryMuscle] ?: 0.0) + 2.0
            for (sec in ex.secondaryMuscles) {
                muscleWeights[sec] = (muscleWeights[sec] ?: 0.0) + 1.0
            }
        }

        // If no main exercises yet, provide balanced full-body mobility.
        if (muscleWeights.isEmpty()) {
            listOf(
                MuscleGroup.FRONT_DELTS,
                MuscleGroup.UPPER_BACK,
                MuscleGroup.HIP_FLEXORS,
                MuscleGroup.HAMSTRINGS,
                MuscleGroup.ABS,
            ).forEach { muscleWeights[it] = 1.0 }
        }

        // Add joint-adjacent stabilizers so presses always suggest upper back/shoulder warm-ups
        // and squats/hinges suggest hip/ankle mobility.
        if ((muscleWeights[MuscleGroup.CHEST] ?: 0.0) > 0 || (muscleWeights[MuscleGroup.FRONT_DELTS] ?: 0.0) > 0) {
            muscleWeights[MuscleGroup.REAR_DELTS] = (muscleWeights[MuscleGroup.REAR_DELTS] ?: 0.0) + 0.8
            muscleWeights[MuscleGroup.UPPER_BACK] = (muscleWeights[MuscleGroup.UPPER_BACK] ?: 0.0) + 0.6
        }
        if ((muscleWeights[MuscleGroup.QUADS] ?: 0.0) > 0 || (muscleWeights[MuscleGroup.GLUTES] ?: 0.0) > 0) {
            muscleWeights[MuscleGroup.HIP_FLEXORS] = (muscleWeights[MuscleGroup.HIP_FLEXORS] ?: 0.0) + 1.0
            muscleWeights[MuscleGroup.CALVES] = (muscleWeights[MuscleGroup.CALVES] ?: 0.0) + 0.6
        }

        val rng = seed?.let { Random(it) }

        fun selectForPhase(phase: WorkoutPhase, count: Int): List<RecommendedDrill> {
            val candidates = catalog.filter { it.defaultPhase == phase }
            val scored = candidates.map { drill ->
                var score = (muscleWeights[drill.primaryMuscle] ?: 0.0) * 2.0
                for (sec in drill.secondaryMuscles) {
                    score += (muscleWeights[sec] ?: 0.0) * 0.75
                }
                if (drill.primaryMuscle == MuscleGroup.FULL_BODY) {
                    score += 1.2
                }
                if (rng != null) {
                    score += rng.nextDouble(0.0, 0.9)
                }
                drill to score
            }.sortedWith(compareByDescending<Pair<Exercise, Double>> { it.second }.thenBy { it.first.name })

            // Prefer muscle diversity so we don't pick 5 chest stretches for a chest day.
            val picked = mutableListOf<Pair<Exercise, Double>>()
            val usedMuscles = mutableSetOf<MuscleGroup>()
            for (candidate in scored) {
                if (picked.size >= count) break
                if (candidate.first.primaryMuscle !in usedMuscles) {
                    picked.add(candidate)
                    usedMuscles.add(candidate.first.primaryMuscle)
                }
            }
            for (candidate in scored) {
                if (picked.size >= count) break
                if (picked.none { it.first.id == candidate.first.id }) {
                    picked.add(candidate)
                }
            }

            return picked.map { (ex, score) ->
                val isTimed = ex.category == ExerciseCategory.DURATION
                val isPerSide = ex.sideMode == SideMode.PER_SIDE
                RecommendedDrill(
                    exercise = ex,
                    phase = phase,
                    sets = if (phase == WorkoutPhase.WARMUP) 2 else 1,
                    reps = if (isTimed) null else if (phase == WorkoutPhase.WARMUP) 12 else 10,
                    durationSeconds = if (isTimed) {
                        if (phase == WorkoutPhase.WARMUP) 30 else 45
                    } else null,
                    perSide = isPerSide,
                    score = score,
                )
            }
        }

        return RecommendedMobility(
            warmups = selectForPhase(WorkoutPhase.WARMUP, warmupCount),
            cooldowns = selectForPhase(WorkoutPhase.COOLDOWN, cooldownCount),
        )
    }
}
