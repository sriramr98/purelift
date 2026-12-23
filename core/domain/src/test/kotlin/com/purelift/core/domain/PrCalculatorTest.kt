package com.purelift.core.domain

import com.purelift.core.model.EquipmentType
import com.purelift.core.model.Exercise
import com.purelift.core.model.ExerciseCategory
import com.purelift.core.model.MuscleGroup
import com.purelift.core.model.PrType
import com.purelift.core.model.SetType
import com.purelift.core.model.Workout
import com.purelift.core.model.WorkoutExercise
import com.purelift.core.model.WorkoutExerciseWithSets
import com.purelift.core.model.WorkoutPhase
import com.purelift.core.model.WorkoutSet
import com.purelift.core.model.WorkoutWithDetails
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PrCalculatorTest {

    private val bench = Exercise(
        id = "ex_bench",
        name = "Bench Press (Barbell)",
        primaryMuscle = MuscleGroup.CHEST,
        secondaryMuscles = listOf(MuscleGroup.TRICEPS, MuscleGroup.FRONT_DELTS),
        equipment = EquipmentType.BARBELL,
        category = ExerciseCategory.WEIGHT_REPS,
    )

    private fun workout(id: String, timeMs: Long, sets: List<WorkoutSet>, phase: WorkoutPhase = WorkoutPhase.MAIN): WorkoutWithDetails {
        return WorkoutWithDetails(
            workout = Workout(id = id, title = "Push", startedAtEpochMs = timeMs, endedAtEpochMs = timeMs + 3600_000, isInProgress = false),
            exercises = listOf(
                WorkoutExerciseWithSets(
                    workoutExercise = WorkoutExercise(id = "we_$id", workoutId = id, exerciseId = bench.id, phase = phase),
                    exercise = bench,
                    sets = sets,
                ),
            ),
        )
    }

    @Test
    fun epleyFormulaMatchesStandardDefinition() {
        assertEquals(100.0, PrCalculator.epley1Rm(100.0, 1), 1e-6)
        assertEquals(100.0 * (1.0 + 10.0 / 30.0), PrCalculator.epley1Rm(100.0, 10), 1e-6)
    }

    @Test
    fun ignoresWarmupPhaseCooldownPhaseAndWarmupSets() {
        val wWarmupPhase = workout(
            "w1", 1000L,
            listOf(WorkoutSet("s1", "we_w1", weightKg = 200.0, reps = 5, isCompleted = true)),
            phase = WorkoutPhase.WARMUP,
        )
        val wCooldownPhase = workout(
            "w2", 2000L,
            listOf(WorkoutSet("s2", "we_w2", weightKg = 250.0, reps = 5, isCompleted = true)),
            phase = WorkoutPhase.COOLDOWN,
        )
        val wMainWithWarmupSet = workout(
            "w3", 3000L,
            listOf(
                WorkoutSet("s3", "we_w3", setType = SetType.WARMUP, weightKg = 180.0, reps = 5, isCompleted = true),
                WorkoutSet("s4", "we_w3", setType = SetType.NORMAL, weightKg = 100.0, reps = 5, isCompleted = true),
            ),
            phase = WorkoutPhase.MAIN,
        )

        val prs = PrCalculator.recalculateAllPrs(listOf(wWarmupPhase, wCooldownPhase, wMainWithWarmupSet))
        val heaviest = prs.first { it.prType == PrType.HEAVIEST_WEIGHT }
        assertEquals(100.0, heaviest.value, 1e-6)
        assertEquals("s4", heaviest.setId)

        val hits = PrCalculator.detectWorkoutPrs(wMainWithWarmupSet, emptyMap())
        assertTrue(hits.all { it.prType == PrType.BEST_SESSION_VOLUME || it.setId == "s4" })
    }
}
