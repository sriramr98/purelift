package com.purelift.core.database.entity

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.purelift.core.model.EquipmentType
import com.purelift.core.model.ExerciseCategory
import com.purelift.core.model.MuscleGroup
import com.purelift.core.model.OriginDevice
import com.purelift.core.model.PoseTag
import com.purelift.core.model.PrType
import com.purelift.core.model.SetType
import com.purelift.core.model.SideMode
import com.purelift.core.model.WeightUnit
import com.purelift.core.model.WorkoutPhase

@Entity(
    tableName = "exercises",
    indices = [Index("primaryMuscle"), Index("defaultPhase"), Index("name")],
)
data class ExerciseEntity(
    @PrimaryKey val id: String,
    val name: String,
    val hevyAliases: List<String>,
    val primaryMuscle: MuscleGroup,
    val secondaryMuscles: List<MuscleGroup>,
    val equipment: EquipmentType,
    val category: ExerciseCategory,
    val defaultPhase: WorkoutPhase,
    val sideMode: SideMode,
    val defaultRestSeconds: Int,
    val preferredUnit: WeightUnit?,
    val pinnedNote: String,
    val isCustom: Boolean,
    val isFavorite: Boolean,
    val instructions: String,
    val createdAtEpochMs: Long,
)

@Entity(tableName = "routine_folders")
data class RoutineFolderEntity(
    @PrimaryKey val id: String,
    val name: String,
    val sortOrder: Int,
    val isCollapsed: Boolean,
)

@Entity(
    tableName = "routines",
    indices = [Index("folderId")],
    foreignKeys = [
        ForeignKey(
            entity = RoutineFolderEntity::class,
            parentColumns = ["id"],
            childColumns = ["folderId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
)
data class RoutineEntity(
    @PrimaryKey val id: String,
    val folderId: String?,
    val name: String,
    val notes: String,
    val isFavorite: Boolean,
    val sortOrder: Int,
    val lastPerformedEpochMs: Long?,
    val updatedAtEpochMs: Long,
)

@Entity(
    tableName = "routine_exercises",
    indices = [Index("routineId"), Index("exerciseId")],
    foreignKeys = [
        ForeignKey(
            entity = RoutineEntity::class,
            parentColumns = ["id"],
            childColumns = ["routineId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = ExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["exerciseId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class RoutineExerciseEntity(
    @PrimaryKey val id: String,
    val routineId: String,
    val exerciseId: String,
    val phase: WorkoutPhase,
    val sortOrder: Int,
    val supersetGroupId: Int?,
    val restSeconds: Int?,
    val note: String,
)

@Entity(
    tableName = "routine_sets",
    indices = [Index("routineExerciseId")],
    foreignKeys = [
        ForeignKey(
            entity = RoutineExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["routineExerciseId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class RoutineSetEntity(
    @PrimaryKey val id: String,
    val routineExerciseId: String,
    val setOrder: Int,
    val setType: SetType,
    val targetWeightKg: Double?,
    val targetRepsMin: Int?,
    val targetRepsMax: Int?,
    val targetDurationSeconds: Int?,
    val targetDistanceMeters: Double?,
    val targetRpe: Float?,
    val targetRir: Int?,
    val perSide: Boolean,
)

data class RoutineExerciseRelation(
    @Embedded val routineExercise: RoutineExerciseEntity,
    @Relation(parentColumn = "exerciseId", entityColumn = "id")
    val exercise: ExerciseEntity,
    @Relation(parentColumn = "id", entityColumn = "routineExerciseId")
    val sets: List<RoutineSetEntity>,
)

data class RoutineWithDetailsRelation(
    @Embedded val routine: RoutineEntity,
    @Relation(entity = RoutineExerciseEntity::class, parentColumn = "id", entityColumn = "routineId")
    val exercises: List<RoutineExerciseRelation>,
)

@Entity(tableName = "mobility_presets")
data class MobilityPresetEntity(
    @PrimaryKey val id: String,
    val name: String,
    val phase: WorkoutPhase,
    val description: String,
    val createdAtEpochMs: Long,
)

@Entity(
    tableName = "mobility_preset_items",
    indices = [Index("presetId"), Index("exerciseId")],
    foreignKeys = [
        ForeignKey(
            entity = MobilityPresetEntity::class,
            parentColumns = ["id"],
            childColumns = ["presetId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = ExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["exerciseId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class MobilityPresetItemEntity(
    @PrimaryKey val id: String,
    val presetId: String,
    val exerciseId: String,
    val sortOrder: Int,
    val defaultSets: Int,
    val defaultReps: Int?,
    val defaultDurationSeconds: Int?,
    val perSide: Boolean,
)

data class MobilityPresetItemRelation(
    @Embedded val item: MobilityPresetItemEntity,
    @Relation(parentColumn = "exerciseId", entityColumn = "id")
    val exercise: ExerciseEntity,
)

data class MobilityPresetWithItemsRelation(
    @Embedded val preset: MobilityPresetEntity,
    @Relation(entity = MobilityPresetItemEntity::class, parentColumn = "id", entityColumn = "presetId")
    val items: List<MobilityPresetItemRelation>,
)

@Entity(
    tableName = "workouts",
    indices = [Index("startedAtEpochMs"), Index("isInProgress"), Index("routineId")],
)
data class WorkoutEntity(
    @PrimaryKey val id: String,
    val routineId: String?,
    val title: String,
    val notes: String,
    val startedAtEpochMs: Long,
    val endedAtEpochMs: Long?,
    val isInProgress: Boolean,
    val warmupCompleted: Boolean,
    val cooldownCompleted: Boolean,
    val warmupSkipped: Boolean,
    val cooldownSkipped: Boolean,
    val warmupDurationSeconds: Int,
    val cooldownDurationSeconds: Int,
    val avgHeartRateBpm: Int?,
    val maxHeartRateBpm: Int?,
    val activeCaloriesKcal: Double?,
    val totalCaloriesKcal: Double?,
    val healthConnectRecordId: String?,
    val originDevice: OriginDevice,
    val updatedAtEpochMs: Long,
)

@Entity(
    tableName = "workout_exercises",
    indices = [Index("workoutId"), Index("exerciseId")],
    foreignKeys = [
        ForeignKey(
            entity = WorkoutEntity::class,
            parentColumns = ["id"],
            childColumns = ["workoutId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = ExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["exerciseId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class WorkoutExerciseEntity(
    @PrimaryKey val id: String,
    val workoutId: String,
    val exerciseId: String,
    val phase: WorkoutPhase,
    val sortOrder: Int,
    val supersetGroupId: Int?,
    val restSeconds: Int?,
    val note: String,
    val unitOverride: WeightUnit?,
    val updatedAtEpochMs: Long,
)

@Entity(
    tableName = "workout_sets",
    indices = [Index("workoutExerciseId")],
    foreignKeys = [
        ForeignKey(
            entity = WorkoutExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["workoutExerciseId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class WorkoutSetEntity(
    @PrimaryKey val id: String,
    val workoutExerciseId: String,
    val setOrder: Int,
    val setType: SetType,
    val weightKg: Double?,
    val reps: Int?,
    val durationSeconds: Int?,
    val distanceMeters: Double?,
    val rpe: Float?,
    val rir: Int?,
    val perSide: Boolean,
    val targetRepsMin: Int?,
    val targetRepsMax: Int?,
    val isCompleted: Boolean,
    val completedAtEpochMs: Long?,
    val updatedAtEpochMs: Long,
)

@Entity(
    tableName = "heart_rate_samples",
    indices = [Index("workoutId"), Index("timestampEpochMs")],
    foreignKeys = [
        ForeignKey(
            entity = WorkoutEntity::class,
            parentColumns = ["id"],
            childColumns = ["workoutId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class HeartRateSampleEntity(
    @PrimaryKey val id: String,
    val workoutId: String,
    val timestampEpochMs: Long,
    val bpm: Int,
)

data class WorkoutExerciseRelation(
    @Embedded val workoutExercise: WorkoutExerciseEntity,
    @Relation(parentColumn = "exerciseId", entityColumn = "id")
    val exercise: ExerciseEntity,
    @Relation(parentColumn = "id", entityColumn = "workoutExerciseId")
    val sets: List<WorkoutSetEntity>,
)

data class WorkoutWithDetailsRelation(
    @Embedded val workout: WorkoutEntity,
    @Relation(entity = WorkoutExerciseEntity::class, parentColumn = "id", entityColumn = "workoutId")
    val exercises: List<WorkoutExerciseRelation>,
    @Relation(parentColumn = "id", entityColumn = "workoutId")
    val heartRateSamples: List<HeartRateSampleEntity>,
)

@Entity(
    tableName = "personal_records",
    indices = [Index("exerciseId"), Index("workoutId")],
)
data class PersonalRecordEntity(
    @PrimaryKey val id: String,
    val exerciseId: String,
    val workoutId: String,
    val setId: String?,
    val prType: PrType,
    val value: Double,
    val weightKg: Double?,
    val reps: Int?,
    val achievedAtEpochMs: Long,
)

@Entity(tableName = "muscle_weekly_targets")
data class MuscleWeeklyTargetEntity(
    @PrimaryKey val muscle: MuscleGroup,
    val minSetsPerWeek: Float,
    val maxSetsPerWeek: Float,
)

@Entity(
    tableName = "body_measurements",
    indices = [Index("recordedAtEpochMs"), Index("healthConnectWeightRecordId")],
)
data class BodyMeasurementEntity(
    @PrimaryKey val id: String,
    val recordedAtEpochMs: Long,
    val weightKg: Double?,
    val bodyFatPercent: Double?,
    val leanMassKg: Double?,
    val neckCm: Double?,
    val shouldersCm: Double?,
    val chestCm: Double?,
    val waistCm: Double?,
    val hipsCm: Double?,
    val leftBicepCm: Double?,
    val rightBicepCm: Double?,
    val leftForearmCm: Double?,
    val rightForearmCm: Double?,
    val leftThighCm: Double?,
    val rightThighCm: Double?,
    val leftCalfCm: Double?,
    val rightCalfCm: Double?,
    val notes: String,
    val healthConnectWeightRecordId: String?,
    val healthConnectBodyFatRecordId: String?,
    val sourcePackage: String?,
)

@Entity(
    tableName = "progress_photos",
    indices = [Index("recordedAtEpochMs")],
)
data class ProgressPhotoEntity(
    @PrimaryKey val id: String,
    val recordedAtEpochMs: Long,
    val relativeFilePath: String,
    val poseTag: PoseTag,
    val weightKgSnapshot: Double?,
    val notes: String,
)
