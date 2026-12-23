package com.purelift.core.domain

import com.purelift.core.model.EquipmentType
import com.purelift.core.model.Exercise
import com.purelift.core.model.ExerciseCategory
import com.purelift.core.model.MuscleGroup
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

class DomainEnginesTest {

    @Test
    fun muscleVolumeCountsPrimaryAndSecondaryOnlyForMainWorkingSets() {
        val bench = Exercise("e1", "Bench", primaryMuscle = MuscleGroup.CHEST, secondaryMuscles = listOf(MuscleGroup.TRICEPS), equipment = EquipmentType.BARBELL, category = ExerciseCategory.WEIGHT_REPS)
        val band = Exercise("e2", "Band Pull-Apart", primaryMuscle = MuscleGroup.REAR_DELTS, equipment = EquipmentType.RESISTANCE_BAND, category = ExerciseCategory.REPS_ONLY, defaultPhase = WorkoutPhase.WARMUP)
        val w = WorkoutWithDetails(
            workout = Workout("w1", null, "Push", "", 1_000_000L, 4_600_000L, isInProgress = false, warmupCompleted = true, cooldownCompleted = false, warmupDurationSeconds = 360),
            exercises = listOf(
                WorkoutExerciseWithSets(WorkoutExercise("we1", "w1", "e2", WorkoutPhase.WARMUP), band, listOf(WorkoutSet("s1", "we1", reps = 15, isCompleted = true))),
                WorkoutExerciseWithSets(
                    WorkoutExercise("we2", "w1", "e1", WorkoutPhase.MAIN), bench,
                    listOf(
                        WorkoutSet("s2", "we2", setType = SetType.WARMUP, weightKg = 40.0, reps = 10, isCompleted = true),
                        WorkoutSet("s3", "we2", setType = SetType.NORMAL, weightKg = 80.0, reps = 8, isCompleted = true),
                        WorkoutSet("s4", "we2", setType = SetType.NORMAL, weightKg = 80.0, reps = 8, isCompleted = true),
                    ),
                ),
            ),
        )
        val volume = MuscleVolumeCalculator.calculateWeeklyMuscleVolume(listOf(w), MuscleVolumeCalculator.defaultWeeklyTargets())
        assertEquals(2.0f, volume.first { it.muscle == MuscleGroup.CHEST }.effectiveSets, 1e-4f)
        assertEquals(1.0f, volume.first { it.muscle == MuscleGroup.TRICEPS }.effectiveSets, 1e-4f)
        assertEquals(0.0f, volume.first { it.muscle == MuscleGroup.REAR_DELTS }.effectiveSets, 1e-4f)

        val mobility = MuscleVolumeCalculator.calculateMobilityAnalytics(listOf(w), 1_500_000L)
        assertEquals(1.0f, mobility.warmupCompletionRate, 1e-4f)
        assertEquals(0.0f, mobility.cooldownCompletionRate, 1e-4f)
        assertEquals(6, mobility.weeklyWarmupMinutes)
    }

    @Test
    fun smartMobilityRecommenderAdaptsToLegVsPushDays() {
        val catalog = ExerciseCatalogLoader.loadDefaultCatalog()
        val legMain = catalog.filter { it.name in listOf("Squat (Barbell)", "Romanian Deadlift (Barbell)", "Hip Thrust (Barbell)") }
        val pushMain = catalog.filter { it.name in listOf("Bench Press (Barbell)", "Overhead Press (Barbell)", "Triceps Rope Pushdown") }

        val legRec = SmartMobilityRecommender.recommend(legMain, catalog)
        val pushRec = SmartMobilityRecommender.recommend(pushMain, catalog)

        assertEquals(5, legRec.warmups.size)
        assertEquals(5, legRec.cooldowns.size)
        assertTrue(legRec.warmups.map { it.exercise.id }.toSet() != pushRec.warmups.map { it.exercise.id }.toSet())
        assertTrue(legRec.cooldowns.any { it.exercise.primaryMuscle in setOf(MuscleGroup.QUADS, MuscleGroup.HAMSTRINGS, MuscleGroup.GLUTES, MuscleGroup.HIP_FLEXORS) })
        assertTrue(pushRec.cooldowns.any { it.exercise.primaryMuscle in setOf(MuscleGroup.CHEST, MuscleGroup.FRONT_DELTS, MuscleGroup.TRICEPS) })
    }

    @Test
    fun plateCalculatorAndWarmupGeneratorComputeAccurateLoad() {
        val plates = PlateCalculator.calculate(
            targetWeight = 100.0,
            barWeight = 20.0,
            availablePlates = listOf(25.0, 20.0, 15.0, 10.0, 5.0, 2.5, 1.25),
            unit = com.purelift.core.model.WeightUnit.KG,
        )
        assertEquals(listOf(25.0, 15.0), plates.platesPerSide)
        assertEquals(100.0, plates.achievedWeight, 1e-4)

        val warmups = WarmupSetGenerator.generate(workingWeightKg = 100.0)
        assertTrue(warmups.size >= 3)
        assertEquals(20.0, warmups.first().weightKg, 1e-4)
        assertTrue(warmups.all { it.weightKg < 100.0 && it.setType == SetType.WARMUP })
    }

    @Test
    fun hevyCsvImportAndExportRoundTripHandlesQuotedFieldsAndCustomExercises() {
        val catalog = ExerciseCatalogLoader.loadDefaultCatalog()
        val csv = """
            title,start_time,end_time,description,exercise_title,superset_id,exercise_notes,set_index,set_type,weight_kg,reps,distance_km,duration_seconds,rpe
            "Push Day, Heavy","10 Jan 2026, 09:00","10 Jan 2026, 10:15","Felt strong, slept well",Bench Press (Barbell),,"Pause 1s",0,warmup,60,8,,,6.0
            "Push Day, Heavy","10 Jan 2026, 09:00","10 Jan 2026, 10:15","Felt strong, slept well",Bench Press (Barbell),,"Pause 1s",1,normal,100,5,,,8.5
            "Push Day, Heavy","10 Jan 2026, 09:00","10 Jan 2026, 10:15","Felt strong, slept well",My Weird Gym Machine,1,"Pin 4",0,normal,45,12,,,9.0
        """.trimIndent()

        val result = HevyCsvImporter.importCsv(csv, catalog)
        assertEquals(0, result.skippedRows)
        assertEquals(1, result.workouts.size)
        assertEquals(1, result.newCustomExercises.size)
        assertEquals("My Weird Gym Machine", result.newCustomExercises.first().name)
        assertEquals(2, result.workouts.first().exercises.size)
        assertEquals(SetType.WARMUP, result.workouts.first().exercises.first().sets.first().setType)
        assertEquals(100.0, result.workouts.first().exercises.first().sets[1].weightKg!!, 1e-4)

        val exported = HevyCsvExporter.exportCsv(result.workouts)
        assertTrue(exported.contains("Push Day, Heavy"))
        assertTrue(exported.contains("Bench Press (Barbell)"))

        val routine = WorkoutToRoutineConverter.convert(result.workouts.first(), catalogForMobility = catalog)
        assertTrue(routine.warmupExercises.isNotEmpty())
        assertTrue(routine.cooldownExercises.isNotEmpty())
        assertEquals(2, routine.mainExercises.size)
    }
}
