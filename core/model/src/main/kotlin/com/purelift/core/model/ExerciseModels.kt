package com.purelift.core.model

import kotlinx.serialization.Serializable

@Serializable
data class Exercise(
    val id: String,
    val name: String,
    val hevyAliases: List<String> = emptyList(),
    val primaryMuscle: MuscleGroup,
    val secondaryMuscles: List<MuscleGroup> = emptyList(),
    val equipment: EquipmentType,
    val category: ExerciseCategory,
    val defaultPhase: WorkoutPhase = WorkoutPhase.MAIN,
    val sideMode: SideMode = SideMode.BILATERAL,
    val defaultRestSeconds: Int = 90,
    val preferredUnit: WeightUnit? = null,
    val pinnedNote: String = "",
    val isCustom: Boolean = false,
    val isFavorite: Boolean = false,
    val instructions: String = "",
    val createdAtEpochMs: Long = 0L,
)
