package com.purelift.core.model

import kotlinx.serialization.Serializable

@Serializable
data class RoutineFolder(
    val id: String,
    val name: String,
    val sortOrder: Int = 0,
    val isCollapsed: Boolean = false,
)

@Serializable
data class Routine(
    val id: String,
    val folderId: String? = null,
    val name: String,
    val notes: String = "",
    val isFavorite: Boolean = false,
    val sortOrder: Int = 0,
    val lastPerformedEpochMs: Long? = null,
    val updatedAtEpochMs: Long = 0L,
)

@Serializable
data class RoutineExercise(
    val id: String,
    val routineId: String,
    val exerciseId: String,
    val phase: WorkoutPhase = WorkoutPhase.MAIN,
    val sortOrder: Int = 0,
    val supersetGroupId: Int? = null,
    val restSeconds: Int? = null,
    val note: String = "",
)

@Serializable
data class RoutineSet(
    val id: String,
    val routineExerciseId: String,
    val setOrder: Int = 0,
    val setType: SetType = SetType.NORMAL,
    val targetWeightKg: Double? = null,
    val targetRepsMin: Int? = null,
    val targetRepsMax: Int? = null,
    val targetDurationSeconds: Int? = null,
    val targetDistanceMeters: Double? = null,
    val targetRpe: Float? = null,
    val targetRir: Int? = null,
    val perSide: Boolean = false,
)

@Serializable
data class RoutineExerciseWithSets(
    val routineExercise: RoutineExercise,
    val exercise: Exercise,
    val sets: List<RoutineSet>,
)

@Serializable
data class RoutineWithDetails(
    val routine: Routine,
    val exercises: List<RoutineExerciseWithSets>,
) {
    val warmupExercises: List<RoutineExerciseWithSets>
        get() = exercises.filter { it.routineExercise.phase == WorkoutPhase.WARMUP }.sortedBy { it.routineExercise.sortOrder }

    val mainExercises: List<RoutineExerciseWithSets>
        get() = exercises.filter { it.routineExercise.phase == WorkoutPhase.MAIN }.sortedBy { it.routineExercise.sortOrder }

    val cooldownExercises: List<RoutineExerciseWithSets>
        get() = exercises.filter { it.routineExercise.phase == WorkoutPhase.COOLDOWN }.sortedBy { it.routineExercise.sortOrder }
}

@Serializable
data class MobilityPreset(
    val id: String,
    val name: String,
    val phase: WorkoutPhase,
    val description: String = "",
    val createdAtEpochMs: Long = 0L,
)

@Serializable
data class MobilityPresetItem(
    val id: String,
    val presetId: String,
    val exerciseId: String,
    val sortOrder: Int = 0,
    val defaultSets: Int = 2,
    val defaultReps: Int? = null,
    val defaultDurationSeconds: Int? = null,
    val perSide: Boolean = false,
)

@Serializable
data class MobilityPresetWithItems(
    val preset: MobilityPreset,
    val items: List<MobilityPresetItemWithExercise>,
)

@Serializable
data class MobilityPresetItemWithExercise(
    val item: MobilityPresetItem,
    val exercise: Exercise,
)
