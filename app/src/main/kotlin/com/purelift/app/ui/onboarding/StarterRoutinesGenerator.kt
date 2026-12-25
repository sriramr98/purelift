package com.purelift.app.ui.onboarding

import com.purelift.app.AppContainer
import com.purelift.core.domain.SmartMobilityRecommender
import com.purelift.core.model.Exercise
import com.purelift.core.model.ExerciseCategory
import com.purelift.core.model.Routine
import com.purelift.core.model.RoutineExercise
import com.purelift.core.model.RoutineExerciseWithSets
import com.purelift.core.model.RoutineFolder
import com.purelift.core.model.RoutineSet
import com.purelift.core.model.RoutineWithDetails
import com.purelift.core.model.SetType
import com.purelift.core.model.SideMode
import com.purelift.core.model.WorkoutPhase
import java.util.UUID

private data class StarterExerciseSpec(
    val name: String,
    val sets: Int,
    val repsMin: Int? = null,
    val repsMax: Int? = null,
    val durationSeconds: Int? = null,
    val restSeconds: Int = 90,
)

private data class StarterRoutineSpec(
    val name: String,
    val notes: String,
    val mainExercises: List<StarterExerciseSpec>,
)

private val starterPplSpecs = listOf(
    StarterRoutineSpec(
        name = "Push Day",
        notes = "Chest, shoulders, and triceps with shoulder/T-spine prep and static cool-down.",
        mainExercises = listOf(
            StarterExerciseSpec("Bench Press (Barbell)", sets = 4, repsMin = 6, repsMax = 8, restSeconds = 150),
            StarterExerciseSpec("Incline Bench Press (Dumbbell)", sets = 3, repsMin = 8, repsMax = 10, restSeconds = 120),
            StarterExerciseSpec("Overhead Press (Dumbbell)", sets = 3, repsMin = 8, repsMax = 10, restSeconds = 120),
            StarterExerciseSpec("Lateral Raise (Dumbbell)", sets = 3, repsMin = 12, repsMax = 15, restSeconds = 60),
            StarterExerciseSpec("Triceps Rope Pushdown", sets = 3, repsMin = 10, repsMax = 12, restSeconds = 60),
        ),
    ),
    StarterRoutineSpec(
        name = "Pull Day",
        notes = "Back, rear delts, and biceps with scapular activation and decompression cool-down.",
        mainExercises = listOf(
            StarterExerciseSpec("Pull Up", sets = 3, repsMin = 6, repsMax = 10, restSeconds = 120),
            StarterExerciseSpec("Bent Over Row (Barbell)", sets = 4, repsMin = 6, repsMax = 8, restSeconds = 150),
            StarterExerciseSpec("Lat Pulldown (Cable)", sets = 3, repsMin = 8, repsMax = 12, restSeconds = 90),
            StarterExerciseSpec("Face Pull", sets = 3, repsMin = 12, repsMax = 15, restSeconds = 60),
            StarterExerciseSpec("Bicep Curl (Dumbbell)", sets = 3, repsMin = 10, repsMax = 12, restSeconds = 60),
        ),
    ),
    StarterRoutineSpec(
        name = "Leg Day",
        notes = "Quads, hamstrings, calves, and core with hip/ankle warm-up and lower-body cool-down.",
        mainExercises = listOf(
            StarterExerciseSpec("Squat (Barbell)", sets = 4, repsMin = 6, repsMax = 8, restSeconds = 180),
            StarterExerciseSpec("Romanian Deadlift (Barbell)", sets = 3, repsMin = 8, repsMax = 10, restSeconds = 150),
            StarterExerciseSpec("Leg Press (Machine)", sets = 3, repsMin = 10, repsMax = 12, restSeconds = 120),
            StarterExerciseSpec("Seated Leg Curl (Machine)", sets = 3, repsMin = 10, repsMax = 12, restSeconds = 90),
            StarterExerciseSpec("Standing Calf Raise (Machine)", sets = 3, repsMin = 12, repsMax = 15, restSeconds = 60),
            StarterExerciseSpec("Plank", sets = 3, durationSeconds = 45, restSeconds = 60),
        ),
    ),
)

/**
 * Installs an idempotent "Starter PPL" folder with Push, Pull, and Leg Day routines,
 * each pre-populated with tailored Warm-up and Cool-down phases via SmartMobilityRecommender.
 */
suspend fun installStarterPplRoutines(container: AppContainer): Int {
    val catalog = container.exerciseRepo.getAll()
    val byName = catalog.associateBy { it.name }
    val existingRoutines = container.routineRepo.getRoutines()
    val existingNames = existingRoutines.map { it.routine.name.lowercase() }.toSet()

    val existingFolders = container.routineRepo.getFolders()
    val folder = existingFolders.firstOrNull { it.name.equals("Starter PPL", ignoreCase = true) }
        ?: RoutineFolder(
            id = "folder_starter_ppl",
            name = "Starter PPL",
            sortOrder = existingFolders.size,
            isCollapsed = false,
        ).also { container.routineRepo.saveFolder(it) }

    var createdCount = 0
    val now = System.currentTimeMillis()

    starterPplSpecs.forEachIndexed { specIdx, spec ->
        if (spec.name.lowercase() in existingNames) return@forEachIndexed

        val routineId = UUID.randomUUID().toString()
        val mainPairs = spec.mainExercises.mapNotNull { exSpec ->
            val exercise = byName[exSpec.name] ?: return@mapNotNull null
            exercise to exSpec
        }
        if (mainPairs.isEmpty()) return@forEachIndexed

        val mobility = SmartMobilityRecommender.recommend(
            mainExercises = mainPairs.map { it.first },
            catalog = catalog,
            seed = specIdx * 17 + 3,
        )

        val routineExercises = mutableListOf<RoutineExerciseWithSets>()

        mobility.warmups.forEachIndexed { idx, drill ->
            routineExercises += buildMobilityRoutineExercise(
                routineId = routineId,
                exercise = drill.exercise,
                phase = WorkoutPhase.WARMUP,
                sortOrder = idx,
                setsCount = drill.sets,
                reps = drill.reps,
                durationSeconds = drill.durationSeconds,
                perSide = drill.perSide,
            )
        }

        mainPairs.forEachIndexed { idx, (exercise, exSpec) ->
            val reId = UUID.randomUUID().toString()
            val isDuration = exercise.category == ExerciseCategory.DURATION || exSpec.durationSeconds != null
            val sets = List(exSpec.sets) { sIdx ->
                RoutineSet(
                    id = UUID.randomUUID().toString(),
                    routineExerciseId = reId,
                    setOrder = sIdx,
                    setType = SetType.NORMAL,
                    targetRepsMin = if (isDuration) null else exSpec.repsMin,
                    targetRepsMax = if (isDuration) null else exSpec.repsMax,
                    targetDurationSeconds = if (isDuration) (exSpec.durationSeconds ?: 45) else null,
                    perSide = exercise.sideMode == SideMode.PER_SIDE,
                )
            }
            routineExercises += RoutineExerciseWithSets(
                routineExercise = RoutineExercise(
                    id = reId,
                    routineId = routineId,
                    exerciseId = exercise.id,
                    phase = WorkoutPhase.MAIN,
                    sortOrder = idx,
                    restSeconds = exSpec.restSeconds,
                ),
                exercise = exercise,
                sets = sets,
            )
        }

        mobility.cooldowns.forEachIndexed { idx, drill ->
            routineExercises += buildMobilityRoutineExercise(
                routineId = routineId,
                exercise = drill.exercise,
                phase = WorkoutPhase.COOLDOWN,
                sortOrder = idx,
                setsCount = drill.sets,
                reps = drill.reps,
                durationSeconds = drill.durationSeconds,
                perSide = drill.perSide,
            )
        }

        container.routineRepo.saveRoutine(
            RoutineWithDetails(
                routine = Routine(
                    id = routineId,
                    folderId = folder.id,
                    name = spec.name,
                    notes = spec.notes,
                    sortOrder = specIdx,
                    updatedAtEpochMs = now,
                ),
                exercises = routineExercises,
            ),
        )
        createdCount++
    }

    return createdCount
}

private fun buildMobilityRoutineExercise(
    routineId: String,
    exercise: Exercise,
    phase: WorkoutPhase,
    sortOrder: Int,
    setsCount: Int,
    reps: Int?,
    durationSeconds: Int?,
    perSide: Boolean,
): RoutineExerciseWithSets {
    val reId = UUID.randomUUID().toString()
    val sets = List(setsCount.coerceAtLeast(1)) { sIdx ->
        RoutineSet(
            id = UUID.randomUUID().toString(),
            routineExerciseId = reId,
            setOrder = sIdx,
            setType = SetType.NORMAL,
            targetRepsMin = reps,
            targetRepsMax = reps,
            targetDurationSeconds = durationSeconds,
            perSide = perSide || exercise.sideMode == SideMode.PER_SIDE,
        )
    }
    return RoutineExerciseWithSets(
        routineExercise = RoutineExercise(
            id = reId,
            routineId = routineId,
            exerciseId = exercise.id,
            phase = phase,
            sortOrder = sortOrder,
            restSeconds = if (phase == WorkoutPhase.WARMUP) 20 else 15,
        ),
        exercise = exercise,
        sets = sets,
    )
}
