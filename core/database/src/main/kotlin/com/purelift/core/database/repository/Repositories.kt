package com.purelift.core.database.repository

import androidx.room.withTransaction
import com.purelift.core.database.*
import com.purelift.core.domain.PrCalculator
import com.purelift.core.domain.RecommendedDrill
import com.purelift.core.domain.SmartMobilityRecommender
import com.purelift.core.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.UUID

class ExerciseRepository(private val db: PureLiftDatabase) {
    private val dao = db.exerciseDao()

    fun observeAll(): Flow<List<Exercise>> = dao.observeAll().map { list -> list.map { it.toDomain() } }

    suspend fun getAll(): List<Exercise> = withContext(Dispatchers.IO) { dao.getAll().map { it.toDomain() } }

    suspend fun getById(id: String): Exercise? = withContext(Dispatchers.IO) { dao.getById(id)?.toDomain() }

    suspend fun upsert(exercise: Exercise) = withContext(Dispatchers.IO) { dao.upsert(exercise.toEntity()) }

    suspend fun upsertAll(exercises: List<Exercise>) = withContext(Dispatchers.IO) {
        dao.upsertAll(exercises.map { it.toEntity() })
    }

    suspend fun setFavorite(id: String, favorite: Boolean) = withContext(Dispatchers.IO) {
        dao.setFavorite(id, favorite)
    }

    suspend fun setPinnedNote(id: String, note: String) = withContext(Dispatchers.IO) {
        dao.setPinnedNote(id, note)
    }

    suspend fun setPreferredUnit(id: String, unit: WeightUnit?) = withContext(Dispatchers.IO) {
        dao.setPreferredUnit(id, unit)
    }

    suspend fun deleteCustom(id: String) = withContext(Dispatchers.IO) {
        dao.deleteCustom(id)
    }
}

class RoutineRepository(private val db: PureLiftDatabase) {
    private val routineDao = db.routineDao()
    private val mobilityDao = db.mobilityPresetDao()

    fun observeFolders(): Flow<List<RoutineFolder>> = routineDao.observeFolders().map { it.map { f -> f.toDomain() } }
    fun observeRoutines(): Flow<List<RoutineWithDetails>> =
        routineDao.observeRoutinesWithDetails().map { it.map { r -> r.toDomain() } }
    fun observeRoutine(id: String): Flow<RoutineWithDetails?> =
        routineDao.observeRoutineWithDetails(id).map { it?.toDomain() }
    fun observeMobilityPresets(): Flow<List<MobilityPresetWithItems>> =
        mobilityDao.observePresetsWithItems().map { it.map { p -> p.toDomain() } }

    suspend fun getFolders(): List<RoutineFolder> = withContext(Dispatchers.IO) { routineDao.getFolders().map { it.toDomain() } }
    suspend fun getRoutines(): List<RoutineWithDetails> = withContext(Dispatchers.IO) { routineDao.getRoutinesWithDetails().map { it.toDomain() } }
    suspend fun getRoutine(id: String): RoutineWithDetails? = withContext(Dispatchers.IO) { routineDao.getRoutineWithDetails(id)?.toDomain() }
    suspend fun getMobilityPresets(): List<MobilityPresetWithItems> = withContext(Dispatchers.IO) { mobilityDao.getPresetsWithItems().map { it.toDomain() } }

    suspend fun saveFolder(folder: RoutineFolder) = withContext(Dispatchers.IO) { routineDao.upsertFolder(folder.toEntity()) }
    suspend fun deleteFolder(id: String) = withContext(Dispatchers.IO) { routineDao.deleteFolder(id) }
    suspend fun setFolderCollapsed(id: String, collapsed: Boolean) = withContext(Dispatchers.IO) {
        routineDao.setFolderCollapsed(id, collapsed)
    }

    suspend fun setRoutineFavorite(id: String, favorite: Boolean) = withContext(Dispatchers.IO) {
        routineDao.setRoutineFavorite(id, favorite)
    }

    suspend fun deleteRoutine(id: String) = withContext(Dispatchers.IO) { routineDao.deleteRoutine(id) }

    suspend fun saveRoutine(details: RoutineWithDetails) = withContext(Dispatchers.IO) {
        val exercises = details.exercises.map { it.routineExercise.toEntity() }
        val sets = details.exercises.flatMap { ex -> ex.sets.map { it.toEntity() } }
        routineDao.replaceRoutineGraph(details.routine.toEntity(), exercises, sets)
    }

    suspend fun updateRoutineFromWorkout(routineId: String, workout: WorkoutWithDetails) = withContext(Dispatchers.IO) {
        val existing = routineDao.getRoutineWithDetails(routineId)?.toDomain() ?: return@withContext
        val now = System.currentTimeMillis()
        val updatedRoutine = existing.routine.copy(
            lastPerformedEpochMs = workout.workout.endedAtEpochMs ?: now,
            updatedAtEpochMs = now,
        )
        val newExercises = mutableListOf<RoutineExerciseWithSets>()
        for (phase in WorkoutPhase.entries) {
            workout.exercises
                .filter { it.workoutExercise.phase == phase }
                .sortedBy { it.workoutExercise.sortOrder }
                .forEachIndexed { idx, wEx ->
                    val reId = UUID.randomUUID().toString()
                    val re = RoutineExercise(
                        id = reId,
                        routineId = routineId,
                        exerciseId = wEx.exercise.id,
                        phase = phase,
                        sortOrder = idx,
                        supersetGroupId = wEx.workoutExercise.supersetGroupId,
                        restSeconds = wEx.workoutExercise.restSeconds,
                        note = wEx.workoutExercise.note,
                    )
                    val sets = wEx.sets.sortedBy { it.setOrder }.mapIndexed { sIdx, ws ->
                        RoutineSet(
                            id = UUID.randomUUID().toString(),
                            routineExerciseId = reId,
                            setOrder = sIdx,
                            setType = ws.setType,
                            targetWeightKg = ws.weightKg,
                            targetRepsMin = ws.targetRepsMin ?: ws.reps,
                            targetRepsMax = ws.targetRepsMax ?: ws.reps,
                            targetDurationSeconds = ws.durationSeconds,
                            targetDistanceMeters = ws.distanceMeters,
                            targetRpe = ws.rpe,
                            targetRir = ws.rir,
                            perSide = ws.perSide,
                        )
                    }
                    newExercises.add(RoutineExerciseWithSets(re, wEx.exercise, sets))
                }
        }
        saveRoutine(RoutineWithDetails(updatedRoutine, newExercises))
    }

    suspend fun saveMobilityPreset(preset: MobilityPreset, items: List<MobilityPresetItem>) = withContext(Dispatchers.IO) {
        mobilityDao.replacePresetGraph(preset.toEntity(), items.map { it.toEntity() })
    }

    suspend fun deleteMobilityPreset(id: String) = withContext(Dispatchers.IO) { mobilityDao.deletePreset(id) }
}

class WorkoutRepository(
    private val db: PureLiftDatabase,
    private val analyticsRepository: AnalyticsRepository,
) {
    private val workoutDao = db.workoutDao()
    private val routineDao = db.routineDao()

    fun observeActiveWorkout(): Flow<WorkoutWithDetails?> =
        workoutDao.observeActiveWorkout().map { it?.toDomain() }

    fun observeCompletedWorkouts(): Flow<List<WorkoutWithDetails>> =
        workoutDao.observeCompletedWorkouts().map { it.map { w -> w.toDomain() } }

    fun observeWorkoutById(id: String): Flow<WorkoutWithDetails?> =
        workoutDao.observeWorkoutById(id).map { it?.toDomain() }

    suspend fun getActiveWorkout(): WorkoutWithDetails? = withContext(Dispatchers.IO) {
        workoutDao.getActiveWorkout()?.toDomain()
    }

    suspend fun getCompletedWorkouts(): List<WorkoutWithDetails> = withContext(Dispatchers.IO) {
        workoutDao.getCompletedWorkouts().map { it.toDomain() }
    }

    suspend fun getAllWorkouts(): List<WorkoutWithDetails> = withContext(Dispatchers.IO) {
        workoutDao.getAllWorkouts().map { it.toDomain() }
    }

    suspend fun getWorkoutById(id: String): WorkoutWithDetails? = withContext(Dispatchers.IO) {
        workoutDao.getWorkoutById(id)?.toDomain()
    }

    suspend fun getLastCompletedSets(exerciseId: String): List<WorkoutSet> = withContext(Dispatchers.IO) {
        workoutDao.getLastCompletedSetsForExercise(exerciseId).map { it.toDomain() }
    }

    suspend fun getRecentExerciseIds(limit: Int = 25): List<String> = withContext(Dispatchers.IO) {
        workoutDao.getRecentExerciseIds(limit)
    }

    suspend fun startEmptyWorkout(title: String = "Quick Workout"): WorkoutWithDetails = withContext(Dispatchers.IO) {
        val existing = workoutDao.getActiveWorkout()?.toDomain()
        if (existing != null) return@withContext existing
        val now = System.currentTimeMillis()
        val workout = Workout(
            id = UUID.randomUUID().toString(),
            routineId = null,
            title = title,
            startedAtEpochMs = now,
            isInProgress = true,
            originDevice = OriginDevice.PHONE,
            updatedAtEpochMs = now,
        )
        workoutDao.upsertWorkout(workout.toEntity())
        WorkoutWithDetails(workout, emptyList())
    }

    suspend fun startWorkoutFromRoutine(
        routine: RoutineWithDetails,
        autoSuggestMobility: Boolean,
        catalog: List<Exercise>,
    ): WorkoutWithDetails = withContext(Dispatchers.IO) {
        val existing = workoutDao.getActiveWorkout()?.toDomain()
        if (existing != null) return@withContext existing

        val now = System.currentTimeMillis()
        val workoutId = UUID.randomUUID().toString()
        val workout = Workout(
            id = workoutId,
            routineId = routine.routine.id,
            title = routine.routine.name,
            notes = routine.routine.notes,
            startedAtEpochMs = now,
            isInProgress = true,
            originDevice = OriginDevice.PHONE,
            updatedAtEpochMs = now,
        )

        val weEntities = mutableListOf<com.purelift.core.database.entity.WorkoutExerciseEntity>()
        val setEntities = mutableListOf<com.purelift.core.database.entity.WorkoutSetEntity>()

        fun addFromRoutine(items: List<RoutineExerciseWithSets>, phase: WorkoutPhase) {
            items.sortedBy { it.routineExercise.sortOrder }.forEachIndexed { idx, re ->
                val weId = UUID.randomUUID().toString()
                weEntities.add(
                    WorkoutExercise(
                        id = weId,
                        workoutId = workoutId,
                        exerciseId = re.exercise.id,
                        phase = phase,
                        sortOrder = idx,
                        supersetGroupId = re.routineExercise.supersetGroupId,
                        restSeconds = re.routineExercise.restSeconds ?: re.exercise.defaultRestSeconds,
                        note = re.routineExercise.note,
                        unitOverride = re.exercise.preferredUnit,
                        updatedAtEpochMs = now,
                    ).toEntity(),
                )
                re.sets.sortedBy { it.setOrder }.forEachIndexed { sIdx, rs ->
                    setEntities.add(
                        WorkoutSet(
                            id = UUID.randomUUID().toString(),
                            workoutExerciseId = weId,
                            setOrder = sIdx,
                            setType = rs.setType,
                            weightKg = rs.targetWeightKg,
                            reps = rs.targetRepsMin,
                            durationSeconds = rs.targetDurationSeconds,
                            distanceMeters = rs.targetDistanceMeters,
                            rpe = rs.targetRpe,
                            rir = rs.targetRir,
                            perSide = rs.perSide || re.exercise.sideMode == SideMode.PER_SIDE,
                            targetRepsMin = rs.targetRepsMin,
                            targetRepsMax = rs.targetRepsMax,
                            isCompleted = false,
                            updatedAtEpochMs = now,
                        ).toEntity(),
                    )
                }
            }
        }

        val warmups = routine.warmupExercises
        val mains = routine.mainExercises
        val cooldowns = routine.cooldownExercises

        if (autoSuggestMobility && (warmups.isEmpty() || cooldowns.isEmpty()) && mains.isNotEmpty()) {
            val suggestion = SmartMobilityRecommender.recommend(mains.map { it.exercise }, catalog)
            if (warmups.isEmpty()) {
                appendRecommendedDrills(workoutId, suggestion.warmups, now, weEntities, setEntities)
            } else {
                addFromRoutine(warmups, WorkoutPhase.WARMUP)
            }
            addFromRoutine(mains, WorkoutPhase.MAIN)
            if (cooldowns.isEmpty()) {
                appendRecommendedDrills(workoutId, suggestion.cooldowns, now, weEntities, setEntities)
            } else {
                addFromRoutine(cooldowns, WorkoutPhase.COOLDOWN)
            }
        } else {
            addFromRoutine(warmups, WorkoutPhase.WARMUP)
            addFromRoutine(mains, WorkoutPhase.MAIN)
            addFromRoutine(cooldowns, WorkoutPhase.COOLDOWN)
        }

        workoutDao.replaceWorkoutGraph(workout.toEntity(), weEntities, setEntities, emptyList())
        workoutDao.getWorkoutById(workoutId)!!.toDomain()
    }

    private fun appendRecommendedDrills(
        workoutId: String,
        drills: List<RecommendedDrill>,
        now: Long,
        weOut: MutableList<com.purelift.core.database.entity.WorkoutExerciseEntity>,
        setOut: MutableList<com.purelift.core.database.entity.WorkoutSetEntity>,
    ) {
        drills.forEachIndexed { idx, d ->
            val weId = UUID.randomUUID().toString()
            weOut.add(
                WorkoutExercise(
                    id = weId,
                    workoutId = workoutId,
                    exerciseId = d.exercise.id,
                    phase = d.phase,
                    sortOrder = idx,
                    restSeconds = 20,
                    updatedAtEpochMs = now,
                ).toEntity(),
            )
            repeat(d.sets) { sIdx ->
                setOut.add(
                    WorkoutSet(
                        id = UUID.randomUUID().toString(),
                        workoutExerciseId = weId,
                        setOrder = sIdx,
                        setType = SetType.NORMAL,
                        reps = d.reps,
                        durationSeconds = d.durationSeconds,
                        perSide = d.perSide,
                        isCompleted = false,
                        updatedAtEpochMs = now,
                    ).toEntity(),
                )
            }
        }
    }

    suspend fun saveFullWorkout(details: WorkoutWithDetails, recalculatePrs: Boolean = false) = withContext(Dispatchers.IO) {
        val exercises = details.exercises.map { it.workoutExercise.toEntity() }
        val sets = details.exercises.flatMap { it.sets.map { s -> s.toEntity() } }
        val hr = details.heartRateSamples.map { it.toEntity() }
        workoutDao.replaceWorkoutGraph(details.workout.toEntity(), exercises, sets, hr)
        if (recalculatePrs) {
            analyticsRepository.recalculateAllPrs()
        }
    }

    suspend fun upsertWorkoutHeader(workout: Workout) = withContext(Dispatchers.IO) {
        workoutDao.upsertWorkout(workout.copy(updatedAtEpochMs = System.currentTimeMillis()).toEntity())
    }

    suspend fun upsertWorkoutExercise(we: WorkoutExercise) = withContext(Dispatchers.IO) {
        workoutDao.upsertWorkoutExercise(we.copy(updatedAtEpochMs = System.currentTimeMillis()).toEntity())
    }

    suspend fun upsertWorkoutSet(set: WorkoutSet) = withContext(Dispatchers.IO) {
        workoutDao.upsertWorkoutSet(set.copy(updatedAtEpochMs = System.currentTimeMillis()).toEntity())
    }

    suspend fun upsertWorkoutSets(sets: List<WorkoutSet>) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        workoutDao.upsertWorkoutSets(sets.map { it.copy(updatedAtEpochMs = now).toEntity() })
    }

    suspend fun deleteWorkoutExercise(workoutExerciseId: String) = withContext(Dispatchers.IO) {
        workoutDao.deleteWorkoutExercise(workoutExerciseId)
    }

    suspend fun deleteWorkoutSet(setId: String) = withContext(Dispatchers.IO) {
        workoutDao.deleteWorkoutSet(setId)
    }

    suspend fun addExerciseToWorkout(
        workoutId: String,
        exercise: Exercise,
        phase: WorkoutPhase,
        defaultSetsCount: Int = 3,
    ): String = withContext(Dispatchers.IO) {
        val current = workoutDao.getWorkoutById(workoutId)?.toDomain() ?: return@withContext ""
        val maxSort = current.exercises.filter { it.workoutExercise.phase == phase }
            .maxOfOrNull { it.workoutExercise.sortOrder } ?: -1
        val now = System.currentTimeMillis()
        val weId = UUID.randomUUID().toString()
        val lastSets = if (phase == WorkoutPhase.MAIN) getLastCompletedSets(exercise.id) else emptyList()

        val we = WorkoutExercise(
            id = weId,
            workoutId = workoutId,
            exerciseId = exercise.id,
            phase = phase,
            sortOrder = maxSort + 1,
            restSeconds = if (phase == WorkoutPhase.MAIN) exercise.defaultRestSeconds else 20,
            unitOverride = exercise.preferredUnit,
            updatedAtEpochMs = now,
        )
        val count = if (lastSets.isNotEmpty()) lastSets.size else defaultSetsCount
        val sets = List(count) { idx ->
            val prev = lastSets.getOrNull(idx)
            val isDuration = exercise.category == ExerciseCategory.DURATION
            WorkoutSet(
                id = UUID.randomUUID().toString(),
                workoutExerciseId = weId,
                setOrder = idx,
                setType = prev?.setType ?: SetType.NORMAL,
                weightKg = prev?.weightKg,
                reps = prev?.reps ?: if (isDuration) null else if (phase == WorkoutPhase.MAIN) 10 else 12,
                durationSeconds = prev?.durationSeconds ?: if (isDuration) {
                    if (phase == WorkoutPhase.COOLDOWN) 45 else 30
                } else null,
                perSide = exercise.sideMode == SideMode.PER_SIDE,
                isCompleted = false,
                updatedAtEpochMs = now,
            )
        }
        workoutDao.upsertWorkoutExercise(we.toEntity())
        workoutDao.upsertWorkoutSets(sets.map { it.toEntity() })
        weId
    }

    suspend fun replacePhaseDrills(
        workoutId: String,
        phase: WorkoutPhase,
        drills: List<RecommendedDrill>,
    ) = withContext(Dispatchers.IO) {
        val current = workoutDao.getWorkoutById(workoutId)?.toDomain() ?: return@withContext
        val now = System.currentTimeMillis()
        db.withTransaction {
            current.exercises.filter { it.workoutExercise.phase == phase }.forEach {
                workoutDao.deleteWorkoutExercise(it.workoutExercise.id)
            }
            val weList = mutableListOf<com.purelift.core.database.entity.WorkoutExerciseEntity>()
            val setList = mutableListOf<com.purelift.core.database.entity.WorkoutSetEntity>()
            appendRecommendedDrills(workoutId, drills, now, weList, setList)
            if (weList.isNotEmpty()) workoutDao.upsertWorkoutExercises(weList)
            if (setList.isNotEmpty()) workoutDao.upsertWorkoutSets(setList)
        }
    }

    suspend fun applyMobilityPresetToWorkout(workoutId: String, preset: MobilityPresetWithItems) = withContext(Dispatchers.IO) {
        val drills = preset.items.map {
            RecommendedDrill(
                exercise = it.exercise,
                phase = preset.preset.phase,
                sets = it.item.defaultSets,
                reps = it.item.defaultReps,
                durationSeconds = it.item.defaultDurationSeconds,
                perSide = it.item.perSide,
                score = 1.0,
            )
        }
        replacePhaseDrills(workoutId, preset.preset.phase, drills)
    }

    suspend fun finishWorkout(workoutId: String, note: String? = null): Pair<WorkoutWithDetails, List<WorkoutPrHit>> =
        withContext(Dispatchers.IO) {
            val current = workoutDao.getWorkoutById(workoutId)?.toDomain()
                ?: error("Workout $workoutId not found")
            val now = System.currentTimeMillis()
            val warmupDone = current.warmupExercises.any { ex -> ex.sets.any { it.isCompleted } }
            val cooldownDone = current.cooldownExercises.any { ex -> ex.sets.any { it.isCompleted } }

            // Compute PR hits against previous historical records
            val historicalBest = analyticsRepository.getPersonalRecords()
                .associate { (it.exerciseId to it.prType) to it.value }

            val finishedWorkout = current.workout.copy(
                notes = note ?: current.workout.notes,
                endedAtEpochMs = now,
                isInProgress = false,
                warmupCompleted = warmupDone,
                cooldownCompleted = cooldownDone,
                updatedAtEpochMs = now,
            )
            val finishedDetails = current.copy(workout = finishedWorkout)
            val prHits = PrCalculator.detectWorkoutPrs(finishedDetails, historicalBest)

            workoutDao.upsertWorkout(finishedWorkout.toEntity())
            finishedWorkout.routineId?.let { routineDao.setLastPerformed(it, now) }
            analyticsRepository.recalculateAllPrs()

            finishedDetails to prHits
        }

    suspend fun discardWorkout(workoutId: String) = withContext(Dispatchers.IO) {
        workoutDao.deleteWorkout(workoutId)
    }

    suspend fun deleteCompletedWorkout(workoutId: String) = withContext(Dispatchers.IO) {
        workoutDao.deleteWorkout(workoutId)
        analyticsRepository.recalculateAllPrs()
    }

    suspend fun setHealthConnectRecordId(workoutId: String, recordId: String) = withContext(Dispatchers.IO) {
        workoutDao.setHealthConnectRecordId(workoutId, recordId)
    }

    suspend fun importWorkouts(
        workouts: List<WorkoutWithDetails>,
        newCustomExercises: List<Exercise>,
    ) = withContext(Dispatchers.IO) {
        db.withTransaction {
            if (newCustomExercises.isNotEmpty()) {
                db.exerciseDao().insertAllIgnore(newCustomExercises.map { it.toEntity() })
            }
            for (w in workouts) {
                workoutDao.replaceWorkoutGraph(
                    w.workout.toEntity(),
                    w.exercises.map { it.workoutExercise.toEntity() },
                    w.exercises.flatMap { ex -> ex.sets.map { it.toEntity() } },
                    w.heartRateSamples.map { it.toEntity() },
                )
            }
        }
        analyticsRepository.recalculateAllPrs()
    }
}

class AnalyticsRepository(private val db: PureLiftDatabase) {
    private val analyticsDao = db.analyticsDao()
    private val workoutDao = db.workoutDao()

    fun observePersonalRecords(): Flow<List<PersonalRecord>> =
        analyticsDao.observePersonalRecords().map { it.map { pr -> pr.toDomain() } }

    fun observeMuscleTargets(): Flow<List<MuscleWeeklyTarget>> =
        analyticsDao.observeMuscleTargets().map { it.map { t -> t.toDomain() } }

    suspend fun getPersonalRecords(): List<PersonalRecord> = withContext(Dispatchers.IO) {
        analyticsDao.getPersonalRecords().map { it.toDomain() }
    }

    suspend fun getMuscleTargets(): List<MuscleWeeklyTarget> = withContext(Dispatchers.IO) {
        analyticsDao.getMuscleTargets().map { it.toDomain() }
    }

    suspend fun updateMuscleTarget(target: MuscleWeeklyTarget) = withContext(Dispatchers.IO) {
        analyticsDao.upsertMuscleTarget(target.toEntity())
    }

    suspend fun recalculateAllPrs() = withContext(Dispatchers.IO) {
        val completed = workoutDao.getCompletedWorkouts().map { it.toDomain() }
        val recomputed = PrCalculator.recalculateAllPrs(completed)
        analyticsDao.replaceAllPersonalRecords(recomputed.map { it.toEntity() })
    }
}

class BodyRepository(
    private val db: PureLiftDatabase,
    val photoStorage: ProgressPhotoStorage,
) {
    private val dao = db.bodyDao()

    fun observeMeasurements(): Flow<List<BodyMeasurement>> =
        dao.observeMeasurements().map { it.map { m -> m.toDomain() } }

    fun observePhotos(): Flow<List<ProgressPhoto>> =
        dao.observePhotos().map { it.map { p -> p.toDomain() } }

    suspend fun getMeasurements(): List<BodyMeasurement> = withContext(Dispatchers.IO) {
        dao.getMeasurements().map { it.toDomain() }
    }

    suspend fun getPhotos(): List<ProgressPhoto> = withContext(Dispatchers.IO) {
        dao.getPhotos().map { it.toDomain() }
    }

    suspend fun upsertMeasurement(measurement: BodyMeasurement) = withContext(Dispatchers.IO) {
        dao.upsertMeasurement(measurement.toEntity())
    }

    suspend fun upsertExternalHealthConnectMeasurement(measurement: BodyMeasurement): Boolean = withContext(Dispatchers.IO) {
        val existing = measurement.healthConnectWeightRecordId?.let { dao.findByHealthConnectWeightId(it) }
            ?: measurement.healthConnectBodyFatRecordId?.let { dao.findByHealthConnectBodyFatId(it) }
        if (existing != null) return@withContext false
        dao.upsertMeasurement(measurement.toEntity())
        true
    }

    suspend fun deleteMeasurement(id: String) = withContext(Dispatchers.IO) {
        dao.deleteMeasurement(id)
    }

    suspend fun upsertPhoto(photo: ProgressPhoto) = withContext(Dispatchers.IO) {
        dao.upsertPhoto(photo.toEntity())
    }

    suspend fun deletePhoto(photo: ProgressPhoto) = withContext(Dispatchers.IO) {
        photoStorage.deleteFile(photo.relativeFilePath)
        dao.deletePhoto(photo.id)
    }
}
