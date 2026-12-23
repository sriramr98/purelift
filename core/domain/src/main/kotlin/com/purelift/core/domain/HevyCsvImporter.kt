package com.purelift.core.domain

import com.purelift.core.model.EquipmentType
import com.purelift.core.model.Exercise
import com.purelift.core.model.ExerciseCategory
import com.purelift.core.model.MuscleGroup
import com.purelift.core.model.OriginDevice
import com.purelift.core.model.SetType
import com.purelift.core.model.Workout
import com.purelift.core.model.WorkoutExercise
import com.purelift.core.model.WorkoutExerciseWithSets
import com.purelift.core.model.WorkoutPhase
import com.purelift.core.model.WorkoutSet
import com.purelift.core.model.WorkoutWithDetails
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

data class HevyImportResult(
    val workouts: List<WorkoutWithDetails>,
    val newCustomExercises: List<Exercise>,
    val skippedRows: Int,
)

object HevyCsvImporter {

    private val dateFormats = listOf(
        DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("MMM d, yyyy, HH:mm", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.ENGLISH),
    )

    fun importCsv(
        csvContent: String,
        existingExercises: List<Exercise>,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): HevyImportResult {
        val rows = parseRfc4180Csv(csvContent)
        if (rows.size < 2) return HevyImportResult(emptyList(), emptyList(), 0)

        val headers = rows.first().map { it.trim().lowercase(Locale.ROOT) }
        val col = headers.withIndex().associate { (i, name) -> name to i }

        fun get(row: List<String>, vararg keys: String): String {
            for (k in keys) {
                val idx = col[k] ?: continue
                if (idx < row.size) return row[idx].trim()
            }
            return ""
        }

        val lookup = mutableMapOf<String, Exercise>()
        for (ex in existingExercises) {
            lookup[normalize(ex.name)] = ex
            for (alias in ex.hevyAliases) {
                lookup[normalize(alias)] = ex
            }
        }

        val createdExercises = mutableListOf<Exercise>()
        var skipped = 0

        data class RawRow(
            val title: String,
            val startMs: Long,
            val endMs: Long,
            val description: String,
            val exerciseTitle: String,
            val supersetId: Int?,
            val exerciseNotes: String,
            val setIndex: Int,
            val setType: SetType,
            val weightKg: Double?,
            val reps: Int?,
            val distanceMeters: Double?,
            val durationSeconds: Int?,
            val rpe: Float?,
        )

        val grouped = linkedMapOf<String, MutableList<RawRow>>()

        for (row in rows.drop(1)) {
            if (row.all { it.isBlank() }) continue
            val title = get(row, "title").ifBlank { "Imported Workout" }
            val startRaw = get(row, "start_time")
            val endRaw = get(row, "end_time")
            val exerciseTitle = get(row, "exercise_title")
            if (exerciseTitle.isBlank() || startRaw.isBlank()) {
                skipped++
                continue
            }

            val startMs = parseTimestampMs(startRaw, zoneId)
            if (startMs == null) {
                skipped++
                continue
            }
            val endMs = parseTimestampMs(endRaw, zoneId) ?: (startMs + 3600_000L)

            val weightKg = get(row, "weight_kg").toDoubleOrNull()
                ?: get(row, "weight_lbs").toDoubleOrNull()?.let { UnitConverter.lbToKg(it) }

            val distanceMeters = get(row, "distance_km").toDoubleOrNull()?.let { it * 1000.0 }
                ?: get(row, "distance_miles").toDoubleOrNull()?.let { it * 1609.344 }
                ?: get(row, "distance_meters").toDoubleOrNull()

            val setTypeStr = get(row, "set_type").lowercase(Locale.ROOT)
            val setType = when {
                setTypeStr.contains("warmup") || setTypeStr.contains("warm") -> SetType.WARMUP
                setTypeStr.contains("drop") -> SetType.DROP
                setTypeStr.contains("failure") -> SetType.FAILURE
                else -> SetType.NORMAL
            }

            val raw = RawRow(
                title = title,
                startMs = startMs,
                endMs = maxOf(endMs, startMs),
                description = get(row, "description"),
                exerciseTitle = exerciseTitle,
                supersetId = get(row, "superset_id").toIntOrNull(),
                exerciseNotes = get(row, "exercise_notes"),
                setIndex = get(row, "set_index").toIntOrNull() ?: 0,
                setType = setType,
                weightKg = weightKg,
                reps = get(row, "reps").toIntOrNull(),
                distanceMeters = distanceMeters,
                durationSeconds = get(row, "duration_seconds").toIntOrNull(),
                rpe = get(row, "rpe").toFloatOrNull(),
            )
            grouped.getOrPut("$title|$startMs") { mutableListOf() }.add(raw)
        }

        val workouts = grouped.entries.map { (groupKey, items) ->
            val first = items.first()
            val workoutId = UUID.nameUUIDFromBytes("hevy_w_$groupKey".toByteArray()).toString()
            val workout = Workout(
                id = workoutId,
                routineId = null,
                title = first.title,
                notes = first.description,
                startedAtEpochMs = first.startMs,
                endedAtEpochMs = first.endMs,
                isInProgress = false,
                originDevice = OriginDevice.PHONE,
                updatedAtEpochMs = first.endMs,
            )

            // Preserve exercise order as encountered in CSV (grouped consecutively by title + superset)
            val exerciseBlocks = mutableListOf<Pair<String, MutableList<RawRow>>>()
            for (item in items) {
                val last = exerciseBlocks.lastOrNull()
                if (last != null && normalize(last.first) == normalize(item.exerciseTitle) &&
                    last.second.last().supersetId == item.supersetId
                ) {
                    last.second.add(item)
                } else {
                    exerciseBlocks.add(item.exerciseTitle to mutableListOf(item))
                }
            }

            val workoutExercises = exerciseBlocks.mapIndexed { exIdx, (exTitle, rowsForEx) ->
                val normKey = normalize(exTitle)
                val exercise = lookup[normKey] ?: run {
                    val custom = Exercise(
                        id = UUID.nameUUIDFromBytes("custom_hevy_$normKey".toByteArray()).toString(),
                        name = exTitle,
                        hevyAliases = listOf(exTitle),
                        primaryMuscle = inferMuscle(exTitle),
                        secondaryMuscles = emptyList(),
                        equipment = inferEquipment(exTitle),
                        category = if (rowsForEx.any { it.distanceMeters != null }) {
                            ExerciseCategory.DISTANCE_DURATION
                        } else if (rowsForEx.any { it.weightKg == null && it.durationSeconds != null }) {
                            ExerciseCategory.DURATION
                        } else {
                            ExerciseCategory.WEIGHT_REPS
                        },
                        defaultPhase = WorkoutPhase.MAIN,
                        isCustom = true,
                        createdAtEpochMs = first.startMs,
                    )
                    lookup[normKey] = custom
                    createdExercises.add(custom)
                    custom
                }

                val weId = UUID.nameUUIDFromBytes("hevy_we_${workoutId}_$exIdx".toByteArray()).toString()
                val we = WorkoutExercise(
                    id = weId,
                    workoutId = workoutId,
                    exerciseId = exercise.id,
                    phase = WorkoutPhase.MAIN,
                    sortOrder = exIdx,
                    supersetGroupId = rowsForEx.first().supersetId,
                    note = rowsForEx.firstOrNull { it.exerciseNotes.isNotBlank() }?.exerciseNotes.orEmpty(),
                    updatedAtEpochMs = first.endMs,
                )

                val sets = rowsForEx.sortedBy { it.setIndex }.mapIndexed { setIdx, r ->
                    WorkoutSet(
                        id = UUID.nameUUIDFromBytes("hevy_s_${weId}_$setIdx".toByteArray()).toString(),
                        workoutExerciseId = weId,
                        setOrder = setIdx,
                        setType = r.setType,
                        weightKg = r.weightKg,
                        reps = r.reps,
                        durationSeconds = r.durationSeconds,
                        distanceMeters = r.distanceMeters,
                        rpe = r.rpe,
                        isCompleted = true,
                        completedAtEpochMs = first.endMs,
                        updatedAtEpochMs = first.endMs,
                    )
                }

                WorkoutExerciseWithSets(we, exercise, sets)
            }

            WorkoutWithDetails(workout, workoutExercises)
        }

        return HevyImportResult(workouts, createdExercises, skipped)
    }

    private fun parseTimestampMs(raw: String, zoneId: ZoneId): Long? {
        runCatching { return Instant.parse(raw).toEpochMilli() }
        for (fmt in dateFormats) {
            runCatching {
                return LocalDateTime.parse(raw, fmt).atZone(zoneId).toInstant().toEpochMilli()
            }
        }
        return null
    }

    private fun normalize(value: String): String =
        value.trim().lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), " ").trim()

    private fun inferEquipment(title: String): EquipmentType {
        val t = title.lowercase(Locale.ROOT)
        return when {
            "barbell" in t -> EquipmentType.BARBELL
            "dumbbell" in t -> EquipmentType.DUMBBELL
            "cable" in t -> EquipmentType.CABLE
            "machine" in t -> EquipmentType.MACHINE
            "smith" in t -> EquipmentType.SMITH_MACHINE
            "ez bar" in t -> EquipmentType.EZ_BAR
            "kettlebell" in t -> EquipmentType.KETTLEBELL
            "band" in t -> EquipmentType.RESISTANCE_BAND
            "bodyweight" in t || "pull up" in t || "push up" in t -> EquipmentType.BODYWEIGHT
            else -> EquipmentType.OTHER
        }
    }

    private fun inferMuscle(title: String): MuscleGroup {
        val t = title.lowercase(Locale.ROOT)
        return when {
            "bench" in t || "chest" in t || "fly" in t || "pec" in t -> MuscleGroup.CHEST
            "pulldown" in t || "pull up" in t || "chin up" in t || "lat" in t -> MuscleGroup.LATS
            "row" in t || "face pull" in t -> MuscleGroup.UPPER_BACK
            "deadlift" in t && "romanian" !in t -> MuscleGroup.LOWER_BACK
            "rdl" in t || "romanian" in t || "hamstring" in t || "leg curl" in t -> MuscleGroup.HAMSTRINGS
            "squat" in t || "leg press" in t || "leg extension" in t || "lunge" in t -> MuscleGroup.QUADS
            "hip thrust" in t || "glute" in t -> MuscleGroup.GLUTES
            "calf" in t -> MuscleGroup.CALVES
            "lateral raise" in t -> MuscleGroup.SIDE_DELTS
            "overhead press" in t || "shoulder press" in t || "front raise" in t -> MuscleGroup.FRONT_DELTS
            "curl" in t -> MuscleGroup.BICEPS
            "tricep" in t || "pushdown" in t || "skullcrusher" in t -> MuscleGroup.TRICEPS
            "crunch" in t || "plank" in t || "leg raise" in t -> MuscleGroup.ABS
            "shrug" in t -> MuscleGroup.TRAPS
            else -> MuscleGroup.FULL_BODY
        }
    }

    /**
     * Full RFC-4180 CSV parser supporting quoted commas, escaped quotes (""), and embedded newlines.
     */
    internal fun parseRfc4180Csv(input: String): List<List<String>> {
        val clean = input.removePrefix("\uFEFF")
        val rows = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < clean.length) {
            val c = clean[i]
            when {
                inQuotes -> {
                    if (c == '"') {
                        if (i + 1 < clean.length && clean[i + 1] == '"') {
                            field.append('"')
                            i++
                        } else {
                            inQuotes = false
                        }
                    } else {
                        field.append(c)
                    }
                }
                c == '"' -> inQuotes = true
                c == ',' -> {
                    currentRow.add(field.toString())
                    field.setLength(0)
                }
                c == '\n' -> {
                    currentRow.add(field.toString())
                    field.setLength(0)
                    rows.add(currentRow.toList())
                    currentRow.clear()
                }
                c == '\r' -> Unit
                else -> field.append(c)
            }
            i++
        }
        if (field.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(field.toString())
            rows.add(currentRow.toList())
        }
        return rows
    }
}
