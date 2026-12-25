package com.purelift.core.database

import android.content.Context
import com.purelift.core.database.entity.MobilityPresetEntity
import com.purelift.core.database.entity.MobilityPresetItemEntity
import com.purelift.core.domain.ExerciseCatalogLoader
import com.purelift.core.domain.MuscleVolumeCalculator
import com.purelift.core.model.ExerciseCategory
import com.purelift.core.model.SideMode
import com.purelift.core.model.WorkoutPhase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class DatabaseSeeder(
    private val db: PureLiftDatabase,
    private val appContext: Context? = null,
) {

    suspend fun ensureSeeded() = withContext(Dispatchers.IO) {
        val catalog = ExerciseCatalogLoader.loadDefaultCatalog {
            runCatching { appContext?.assets?.open("exercises_catalog.json") }.getOrNull()
        }
        db.exerciseDao().insertAllIgnore(catalog.map { it.toEntity() })
        db.analyticsDao().insertMuscleTargetsIgnore(MuscleVolumeCalculator.defaultWeeklyTargets().map { it.toEntity() })

        if (db.mobilityPresetDao().count() == 0) {
            val byName = catalog.associateBy { it.name }
            val now = System.currentTimeMillis()

            suspend fun seedPreset(
                id: String,
                name: String,
                phase: WorkoutPhase,
                desc: String,
                drillNames: List<String>,
            ) {
                val items = drillNames.mapNotNull { drillName ->
                    val ex = byName[drillName] ?: return@mapNotNull null
                    MobilityPresetItemEntity(
                        id = "${id}_${ex.id}",
                        presetId = id,
                        exerciseId = ex.id,
                        sortOrder = drillNames.indexOf(drillName),
                        defaultSets = if (phase == WorkoutPhase.WARMUP) 2 else 1,
                        defaultReps = if (ex.category == ExerciseCategory.DURATION) null else 12,
                        defaultDurationSeconds = if (ex.category == ExerciseCategory.DURATION) {
                            if (phase == WorkoutPhase.WARMUP) 30 else 45
                        } else null,
                        perSide = ex.sideMode == SideMode.PER_SIDE,
                    )
                }
                if (items.isNotEmpty()) {
                    db.mobilityPresetDao().replacePresetGraph(
                        MobilityPresetEntity(id, name, phase, desc, now),
                        items,
                    )
                }
            }

            seedPreset(
                id = "preset_upper_push_wu",
                name = "Upper Push Warm-up",
                phase = WorkoutPhase.WARMUP,
                desc = "Shoulders, chest, T-spine & scapular prep before pressing",
                drillNames = listOf(
                    "Band Dislocates (Pass-Throughs)",
                    "Band Pull-Aparts",
                    "Scapular Push-Ups",
                    "Thoracic Open Books",
                    "Wrist Circles & Rocks",
                ),
            )
            seedPreset(
                id = "preset_upper_pull_wu",
                name = "Upper Pull Warm-up",
                phase = WorkoutPhase.WARMUP,
                desc = "Lats, rear delts & upper back activation before pulling",
                drillNames = listOf(
                    "Arm Circles (Dynamic)",
                    "Band Lat Pulldown Activation",
                    "Scapular Hang Shrugs",
                    "Prone Y-T-W Raises",
                    "External Rotation Band Warm-Up",
                ),
            )
            seedPreset(
                id = "preset_lower_wu",
                name = "Lower Body Warm-up",
                phase = WorkoutPhase.WARMUP,
                desc = "Hips, glutes, adductors & ankle prep before squats/hinges",
                drillNames = listOf(
                    "World's Greatest Stretch",
                    "90/90 Hip Switches",
                    "Leg Swings - Front to Back",
                    "Glute Bridge Activation",
                    "Ankle Dorsiflexion Knee-to-Wall",
                ),
            )
            seedPreset(
                id = "preset_full_body_cd",
                name = "Full-Body Static Cool-down",
                phase = WorkoutPhase.COOLDOWN,
                desc = "Calm down nervous system and restore resting muscle length",
                drillNames = listOf(
                    "Child's Pose Lat Stretch",
                    "Doorway Pec Stretch",
                    "Pigeon Pose",
                    "Seated Hamstring Stretch",
                    "Box Breathing Decompression",
                ),
            )
        }
    }
}
