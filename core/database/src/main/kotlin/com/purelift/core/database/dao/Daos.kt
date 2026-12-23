package com.purelift.core.database.dao

import androidx.room.*
import com.purelift.core.database.entity.*
import com.purelift.core.model.MuscleGroup
import com.purelift.core.model.WeightUnit
import com.purelift.core.model.WorkoutPhase
import kotlinx.coroutines.flow.Flow

@Dao
interface ExerciseDao {
    @Query("SELECT * FROM exercises ORDER BY isFavorite DESC, name ASC")
    fun observeAll(): Flow<List<ExerciseEntity>>

    @Query("SELECT * FROM exercises ORDER BY name ASC")
    suspend fun getAll(): List<ExerciseEntity>

    @Query("SELECT * FROM exercises WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ExerciseEntity?

    @Query("SELECT COUNT(*) FROM exercises")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(exercise: ExerciseEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(exercises: List<ExerciseEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(exercises: List<ExerciseEntity>)

    @Query("UPDATE exercises SET isFavorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: String, favorite: Boolean)

    @Query("UPDATE exercises SET pinnedNote = :note WHERE id = :id")
    suspend fun setPinnedNote(id: String, note: String)

    @Query("UPDATE exercises SET preferredUnit = :unit WHERE id = :id")
    suspend fun setPreferredUnit(id: String, unit: WeightUnit?)

    @Query("DELETE FROM exercises WHERE id = :id AND isCustom = 1")
    suspend fun deleteCustom(id: String)
}

@Dao
interface RoutineDao {
    @Query("SELECT * FROM routine_folders ORDER BY sortOrder ASC, name ASC")
    fun observeFolders(): Flow<List<RoutineFolderEntity>>

    @Query("SELECT * FROM routine_folders ORDER BY sortOrder ASC")
    suspend fun getFolders(): List<RoutineFolderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFolder(folder: RoutineFolderEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFolders(folders: List<RoutineFolderEntity>)

    @Query("DELETE FROM routine_folders WHERE id = :id")
    suspend fun deleteFolder(id: String)

    @Query("UPDATE routine_folders SET isCollapsed = :collapsed WHERE id = :id")
    suspend fun setFolderCollapsed(id: String, collapsed: Boolean)

    @Transaction
    @Query("SELECT * FROM routines ORDER BY isFavorite DESC, sortOrder ASC, name ASC")
    fun observeRoutinesWithDetails(): Flow<List<RoutineWithDetailsRelation>>

    @Transaction
    @Query("SELECT * FROM routines ORDER BY isFavorite DESC, sortOrder ASC, name ASC")
    suspend fun getRoutinesWithDetails(): List<RoutineWithDetailsRelation>

    @Transaction
    @Query("SELECT * FROM routines WHERE id = :id LIMIT 1")
    suspend fun getRoutineWithDetails(id: String): RoutineWithDetailsRelation?

    @Transaction
    @Query("SELECT * FROM routines WHERE id = :id LIMIT 1")
    fun observeRoutineWithDetails(id: String): Flow<RoutineWithDetailsRelation?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRoutine(routine: RoutineEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRoutineExercises(exercises: List<RoutineExerciseEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRoutineSets(sets: List<RoutineSetEntity>)

    @Query("DELETE FROM routine_exercises WHERE routineId = :routineId")
    suspend fun deleteExercisesForRoutine(routineId: String)

    @Query("DELETE FROM routines WHERE id = :id")
    suspend fun deleteRoutine(id: String)

    @Query("UPDATE routines SET isFavorite = :favorite WHERE id = :id")
    suspend fun setRoutineFavorite(id: String, favorite: Boolean)

    @Query("UPDATE routines SET lastPerformedEpochMs = :epochMs WHERE id = :id")
    suspend fun setLastPerformed(id: String, epochMs: Long)

    @Transaction
    suspend fun replaceRoutineGraph(
        routine: RoutineEntity,
        exercises: List<RoutineExerciseEntity>,
        sets: List<RoutineSetEntity>,
    ) {
        upsertRoutine(routine)
        deleteExercisesForRoutine(routine.id)
        if (exercises.isNotEmpty()) upsertRoutineExercises(exercises)
        if (sets.isNotEmpty()) upsertRoutineSets(sets)
    }
}

@Dao
interface MobilityPresetDao {
    @Transaction
    @Query("SELECT * FROM mobility_presets ORDER BY phase ASC, name ASC")
    fun observePresetsWithItems(): Flow<List<MobilityPresetWithItemsRelation>>

    @Transaction
    @Query("SELECT * FROM mobility_presets ORDER BY phase ASC, name ASC")
    suspend fun getPresetsWithItems(): List<MobilityPresetWithItemsRelation>

    @Query("SELECT COUNT(*) FROM mobility_presets")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPreset(preset: MobilityPresetEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertItems(items: List<MobilityPresetItemEntity>)

    @Query("DELETE FROM mobility_preset_items WHERE presetId = :presetId")
    suspend fun deleteItemsForPreset(presetId: String)

    @Query("DELETE FROM mobility_presets WHERE id = :id")
    suspend fun deletePreset(id: String)

    @Transaction
    suspend fun replacePresetGraph(preset: MobilityPresetEntity, items: List<MobilityPresetItemEntity>) {
        upsertPreset(preset)
        deleteItemsForPreset(preset.id)
        if (items.isNotEmpty()) upsertItems(items)
    }
}

@Dao
interface WorkoutDao {
    @Transaction
    @Query("SELECT * FROM workouts WHERE isInProgress = 1 ORDER BY startedAtEpochMs DESC LIMIT 1")
    fun observeActiveWorkout(): Flow<WorkoutWithDetailsRelation?>

    @Transaction
    @Query("SELECT * FROM workouts WHERE isInProgress = 1 ORDER BY startedAtEpochMs DESC LIMIT 1")
    suspend fun getActiveWorkout(): WorkoutWithDetailsRelation?

    @Transaction
    @Query("SELECT * FROM workouts WHERE isInProgress = 0 ORDER BY startedAtEpochMs DESC")
    fun observeCompletedWorkouts(): Flow<List<WorkoutWithDetailsRelation>>

    @Transaction
    @Query("SELECT * FROM workouts WHERE isInProgress = 0 ORDER BY startedAtEpochMs DESC")
    suspend fun getCompletedWorkouts(): List<WorkoutWithDetailsRelation>

    @Transaction
    @Query("SELECT * FROM workouts ORDER BY startedAtEpochMs DESC")
    suspend fun getAllWorkouts(): List<WorkoutWithDetailsRelation>

    @Transaction
    @Query("SELECT * FROM workouts WHERE id = :id LIMIT 1")
    suspend fun getWorkoutById(id: String): WorkoutWithDetailsRelation?

    @Transaction
    @Query("SELECT * FROM workouts WHERE id = :id LIMIT 1")
    fun observeWorkoutById(id: String): Flow<WorkoutWithDetailsRelation?>

    @Query(
        """
        SELECT ws.* FROM workout_sets ws
        INNER JOIN workout_exercises we ON ws.workoutExerciseId = we.id
        INNER JOIN workouts w ON we.workoutId = w.id
        WHERE we.exerciseId = :exerciseId
          AND w.isInProgress = 0
          AND ws.isCompleted = 1
          AND we.id = (
              SELECT we2.id FROM workout_exercises we2
              INNER JOIN workouts w2 ON we2.workoutId = w2.id
              WHERE we2.exerciseId = :exerciseId AND w2.isInProgress = 0
              ORDER BY w2.startedAtEpochMs DESC
              LIMIT 1
          )
        ORDER BY ws.setOrder ASC
        """,
    )
    suspend fun getLastCompletedSetsForExercise(exerciseId: String): List<WorkoutSetEntity>

    @Query(
        """
        SELECT DISTINCT we.exerciseId FROM workout_exercises we
        INNER JOIN workouts w ON we.workoutId = w.id
        WHERE w.isInProgress = 0
        ORDER BY w.startedAtEpochMs DESC
        LIMIT :limit
        """,
    )
    suspend fun getRecentExerciseIds(limit: Int = 25): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWorkout(workout: WorkoutEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWorkoutExercise(exercise: WorkoutExerciseEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWorkoutExercises(exercises: List<WorkoutExerciseEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWorkoutSet(set: WorkoutSetEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWorkoutSets(sets: List<WorkoutSetEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHeartRateSamples(samples: List<HeartRateSampleEntity>)

    @Query("DELETE FROM workout_exercises WHERE workoutId = :workoutId")
    suspend fun deleteExercisesForWorkout(workoutId: String)

    @Query("DELETE FROM workout_exercises WHERE id = :workoutExerciseId")
    suspend fun deleteWorkoutExercise(workoutExerciseId: String)

    @Query("DELETE FROM workout_sets WHERE id = :setId")
    suspend fun deleteWorkoutSet(setId: String)

    @Query("DELETE FROM heart_rate_samples WHERE workoutId = :workoutId")
    suspend fun deleteHeartRateForWorkout(workoutId: String)

    @Query("DELETE FROM workouts WHERE id = :workoutId")
    suspend fun deleteWorkout(workoutId: String)

    @Query("UPDATE workouts SET healthConnectRecordId = :recordId WHERE id = :workoutId")
    suspend fun setHealthConnectRecordId(workoutId: String, recordId: String)

    @Query("UPDATE workout_exercises SET phase = :phase, sortOrder = :sortOrder, updatedAtEpochMs = :now WHERE id = :id")
    suspend fun updateExerciseOrder(id: String, phase: WorkoutPhase, sortOrder: Int, now: Long)

    @Transaction
    suspend fun replaceWorkoutGraph(
        workout: WorkoutEntity,
        exercises: List<WorkoutExerciseEntity>,
        sets: List<WorkoutSetEntity>,
        hrSamples: List<HeartRateSampleEntity>,
    ) {
        upsertWorkout(workout)
        deleteExercisesForWorkout(workout.id)
        if (exercises.isNotEmpty()) upsertWorkoutExercises(exercises)
        if (sets.isNotEmpty()) upsertWorkoutSets(sets)
        if (hrSamples.isNotEmpty()) {
            deleteHeartRateForWorkout(workout.id)
            upsertHeartRateSamples(hrSamples)
        }
    }
}

@Dao
interface AnalyticsDao {
    @Query("SELECT * FROM personal_records")
    fun observePersonalRecords(): Flow<List<PersonalRecordEntity>>

    @Query("SELECT * FROM personal_records")
    suspend fun getPersonalRecords(): List<PersonalRecordEntity>

    @Query("SELECT * FROM personal_records WHERE exerciseId = :exerciseId")
    suspend fun getPersonalRecordsForExercise(exerciseId: String): List<PersonalRecordEntity>

    @Query("DELETE FROM personal_records")
    suspend fun clearPersonalRecords()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPersonalRecords(records: List<PersonalRecordEntity>)

    @Transaction
    suspend fun replaceAllPersonalRecords(records: List<PersonalRecordEntity>) {
        clearPersonalRecords()
        if (records.isNotEmpty()) upsertPersonalRecords(records)
    }

    @Query("SELECT * FROM muscle_weekly_targets")
    fun observeMuscleTargets(): Flow<List<MuscleWeeklyTargetEntity>>

    @Query("SELECT * FROM muscle_weekly_targets")
    suspend fun getMuscleTargets(): List<MuscleWeeklyTargetEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMuscleTarget(target: MuscleWeeklyTargetEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMuscleTargetsIgnore(targets: List<MuscleWeeklyTargetEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMuscleTargets(targets: List<MuscleWeeklyTargetEntity>)

    @Query("SELECT * FROM muscle_weekly_targets WHERE muscle = :muscle LIMIT 1")
    suspend fun getMuscleTarget(muscle: MuscleGroup): MuscleWeeklyTargetEntity?
}

@Dao
interface BodyDao {
    @Query("SELECT * FROM body_measurements ORDER BY recordedAtEpochMs DESC")
    fun observeMeasurements(): Flow<List<BodyMeasurementEntity>>

    @Query("SELECT * FROM body_measurements ORDER BY recordedAtEpochMs DESC")
    suspend fun getMeasurements(): List<BodyMeasurementEntity>

    @Query("SELECT * FROM body_measurements WHERE healthConnectWeightRecordId = :hcId LIMIT 1")
    suspend fun findByHealthConnectWeightId(hcId: String): BodyMeasurementEntity?

    @Query("SELECT * FROM body_measurements WHERE healthConnectBodyFatRecordId = :hcId LIMIT 1")
    suspend fun findByHealthConnectBodyFatId(hcId: String): BodyMeasurementEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMeasurement(entity: BodyMeasurementEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMeasurements(entities: List<BodyMeasurementEntity>)

    @Query("DELETE FROM body_measurements WHERE id = :id")
    suspend fun deleteMeasurement(id: String)

    @Query("SELECT * FROM progress_photos ORDER BY recordedAtEpochMs DESC")
    fun observePhotos(): Flow<List<ProgressPhotoEntity>>

    @Query("SELECT * FROM progress_photos ORDER BY recordedAtEpochMs DESC")
    suspend fun getPhotos(): List<ProgressPhotoEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPhoto(entity: ProgressPhotoEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPhotos(entities: List<ProgressPhotoEntity>)

    @Query("DELETE FROM progress_photos WHERE id = :id")
    suspend fun deletePhoto(id: String)
}
