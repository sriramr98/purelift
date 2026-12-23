package com.purelift.core.database

import com.purelift.core.database.entity.*
import com.purelift.core.model.*

fun ExerciseEntity.toDomain() = Exercise(
    id = id, name = name, hevyAliases = hevyAliases, primaryMuscle = primaryMuscle,
    secondaryMuscles = secondaryMuscles, equipment = equipment, category = category,
    defaultPhase = defaultPhase, sideMode = sideMode, defaultRestSeconds = defaultRestSeconds,
    preferredUnit = preferredUnit, pinnedNote = pinnedNote, isCustom = isCustom,
    isFavorite = isFavorite, instructions = instructions, createdAtEpochMs = createdAtEpochMs,
)

fun Exercise.toEntity() = ExerciseEntity(
    id = id, name = name, hevyAliases = hevyAliases, primaryMuscle = primaryMuscle,
    secondaryMuscles = secondaryMuscles, equipment = equipment, category = category,
    defaultPhase = defaultPhase, sideMode = sideMode, defaultRestSeconds = defaultRestSeconds,
    preferredUnit = preferredUnit, pinnedNote = pinnedNote, isCustom = isCustom,
    isFavorite = isFavorite, instructions = instructions, createdAtEpochMs = createdAtEpochMs,
)

fun RoutineFolderEntity.toDomain() = RoutineFolder(id, name, sortOrder, isCollapsed)
fun RoutineFolder.toEntity() = RoutineFolderEntity(id, name, sortOrder, isCollapsed)

fun RoutineEntity.toDomain() = Routine(id, folderId, name, notes, isFavorite, sortOrder, lastPerformedEpochMs, updatedAtEpochMs)
fun Routine.toEntity() = RoutineEntity(id, folderId, name, notes, isFavorite, sortOrder, lastPerformedEpochMs, updatedAtEpochMs)

fun RoutineExerciseEntity.toDomain() = RoutineExercise(id, routineId, exerciseId, phase, sortOrder, supersetGroupId, restSeconds, note)
fun RoutineExercise.toEntity() = RoutineExerciseEntity(id, routineId, exerciseId, phase, sortOrder, supersetGroupId, restSeconds, note)

fun RoutineSetEntity.toDomain() = RoutineSet(
    id, routineExerciseId, setOrder, setType, targetWeightKg, targetRepsMin, targetRepsMax,
    targetDurationSeconds, targetDistanceMeters, targetRpe, targetRir, perSide,
)
fun RoutineSet.toEntity() = RoutineSetEntity(
    id, routineExerciseId, setOrder, setType, targetWeightKg, targetRepsMin, targetRepsMax,
    targetDurationSeconds, targetDistanceMeters, targetRpe, targetRir, perSide,
)

fun RoutineWithDetailsRelation.toDomain() = RoutineWithDetails(
    routine = routine.toDomain(),
    exercises = exercises
        .sortedWith(compareBy({ it.routineExercise.phase.ordinal }, { it.routineExercise.sortOrder }))
        .map { rel ->
            RoutineExerciseWithSets(
                routineExercise = rel.routineExercise.toDomain(),
                exercise = rel.exercise.toDomain(),
                sets = rel.sets.sortedBy { it.setOrder }.map { it.toDomain() },
            )
        },
)

fun MobilityPresetEntity.toDomain() = MobilityPreset(id, name, phase, description, createdAtEpochMs)
fun MobilityPreset.toEntity() = MobilityPresetEntity(id, name, phase, description, createdAtEpochMs)

fun MobilityPresetItemEntity.toDomain() = MobilityPresetItem(id, presetId, exerciseId, sortOrder, defaultSets, defaultReps, defaultDurationSeconds, perSide)
fun MobilityPresetItem.toEntity() = MobilityPresetItemEntity(id, presetId, exerciseId, sortOrder, defaultSets, defaultReps, defaultDurationSeconds, perSide)

fun MobilityPresetWithItemsRelation.toDomain() = MobilityPresetWithItems(
    preset = preset.toDomain(),
    items = items.sortedBy { it.item.sortOrder }.map { MobilityPresetItemWithExercise(it.item.toDomain(), it.exercise.toDomain()) },
)

fun WorkoutEntity.toDomain() = Workout(
    id, routineId, title, notes, startedAtEpochMs, endedAtEpochMs, isInProgress,
    warmupCompleted, cooldownCompleted, warmupSkipped, cooldownSkipped,
    warmupDurationSeconds, cooldownDurationSeconds, avgHeartRateBpm, maxHeartRateBpm,
    activeCaloriesKcal, totalCaloriesKcal, healthConnectRecordId, originDevice, updatedAtEpochMs,
)
fun Workout.toEntity() = WorkoutEntity(
    id, routineId, title, notes, startedAtEpochMs, endedAtEpochMs, isInProgress,
    warmupCompleted, cooldownCompleted, warmupSkipped, cooldownSkipped,
    warmupDurationSeconds, cooldownDurationSeconds, avgHeartRateBpm, maxHeartRateBpm,
    activeCaloriesKcal, totalCaloriesKcal, healthConnectRecordId, originDevice, updatedAtEpochMs,
)

fun WorkoutExerciseEntity.toDomain() = WorkoutExercise(id, workoutId, exerciseId, phase, sortOrder, supersetGroupId, restSeconds, note, unitOverride, updatedAtEpochMs)
fun WorkoutExercise.toEntity() = WorkoutExerciseEntity(id, workoutId, exerciseId, phase, sortOrder, supersetGroupId, restSeconds, note, unitOverride, updatedAtEpochMs)

fun WorkoutSetEntity.toDomain() = WorkoutSet(
    id, workoutExerciseId, setOrder, setType, weightKg, reps, durationSeconds, distanceMeters,
    rpe, rir, perSide, targetRepsMin, targetRepsMax, isCompleted, completedAtEpochMs, updatedAtEpochMs,
)
fun WorkoutSet.toEntity() = WorkoutSetEntity(
    id, workoutExerciseId, setOrder, setType, weightKg, reps, durationSeconds, distanceMeters,
    rpe, rir, perSide, targetRepsMin, targetRepsMax, isCompleted, completedAtEpochMs, updatedAtEpochMs,
)

fun HeartRateSampleEntity.toDomain() = HeartRateSample(id, workoutId, timestampEpochMs, bpm)
fun HeartRateSample.toEntity() = HeartRateSampleEntity(id, workoutId, timestampEpochMs, bpm)

fun WorkoutWithDetailsRelation.toDomain() = WorkoutWithDetails(
    workout = workout.toDomain(),
    exercises = exercises
        .sortedWith(compareBy({ it.workoutExercise.phase.ordinal }, { it.workoutExercise.sortOrder }))
        .map { rel ->
            WorkoutExerciseWithSets(
                workoutExercise = rel.workoutExercise.toDomain(),
                exercise = rel.exercise.toDomain(),
                sets = rel.sets.sortedBy { it.setOrder }.map { it.toDomain() },
            )
        },
    heartRateSamples = heartRateSamples.sortedBy { it.timestampEpochMs }.map { it.toDomain() },
)

fun PersonalRecordEntity.toDomain() = PersonalRecord(id, exerciseId, workoutId, setId, prType, value, weightKg, reps, achievedAtEpochMs)
fun PersonalRecord.toEntity() = PersonalRecordEntity(id, exerciseId, workoutId, setId, prType, value, weightKg, reps, achievedAtEpochMs)

fun MuscleWeeklyTargetEntity.toDomain() = MuscleWeeklyTarget(muscle, minSetsPerWeek, maxSetsPerWeek)
fun MuscleWeeklyTarget.toEntity() = MuscleWeeklyTargetEntity(muscle, minSetsPerWeek, maxSetsPerWeek)

fun BodyMeasurementEntity.toDomain() = BodyMeasurement(
    id, recordedAtEpochMs, weightKg, bodyFatPercent, leanMassKg, neckCm, shouldersCm, chestCm,
    waistCm, hipsCm, leftBicepCm, rightBicepCm, leftForearmCm, rightForearmCm, leftThighCm,
    rightThighCm, leftCalfCm, rightCalfCm, notes, healthConnectWeightRecordId,
    healthConnectBodyFatRecordId, sourcePackage,
)
fun BodyMeasurement.toEntity() = BodyMeasurementEntity(
    id, recordedAtEpochMs, weightKg, bodyFatPercent, leanMassKg, neckCm, shouldersCm, chestCm,
    waistCm, hipsCm, leftBicepCm, rightBicepCm, leftForearmCm, rightForearmCm, leftThighCm,
    rightThighCm, leftCalfCm, rightCalfCm, notes, healthConnectWeightRecordId,
    healthConnectBodyFatRecordId, sourcePackage,
)

fun ProgressPhotoEntity.toDomain() = ProgressPhoto(id, recordedAtEpochMs, relativeFilePath, poseTag, weightKgSnapshot, notes)
fun ProgressPhoto.toEntity() = ProgressPhotoEntity(id, recordedAtEpochMs, relativeFilePath, poseTag, weightKgSnapshot, notes)
