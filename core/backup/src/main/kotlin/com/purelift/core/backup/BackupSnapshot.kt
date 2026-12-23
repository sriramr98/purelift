package com.purelift.core.backup

import com.purelift.core.model.*
import kotlinx.serialization.Serializable

@Serializable
data class BackupSnapshot(
    val schemaVersion: Int = 1,
    val exportedAtEpochMs: Long = System.currentTimeMillis(),
    val exercises: List<Exercise> = emptyList(),
    val folders: List<RoutineFolder> = emptyList(),
    val routines: List<RoutineWithDetails> = emptyList(),
    val mobilityPresets: List<MobilityPresetWithItems> = emptyList(),
    val workouts: List<WorkoutWithDetails> = emptyList(),
    val personalRecords: List<PersonalRecord> = emptyList(),
    val muscleTargets: List<MuscleWeeklyTarget> = emptyList(),
    val bodyMeasurements: List<BodyMeasurement> = emptyList(),
    val progressPhotos: List<ProgressPhoto> = emptyList(),
    val preferences: UserPreferences = UserPreferences(),
)
