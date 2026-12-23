package com.purelift.core.domain

import com.purelift.core.model.SetType
import com.purelift.core.model.WorkoutPhase
import com.purelift.core.model.WorkoutWithDetails
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object HevyCsvExporter {

    private val formatter = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.ENGLISH)

    fun exportCsv(
        workouts: List<WorkoutWithDetails>,
        zoneId: ZoneId = ZoneId.systemDefault(),
        includeMobilityPhases: Boolean = false,
    ): String {
        val sb = StringBuilder()
        sb.appendLine(
            "title,start_time,end_time,description,exercise_title,superset_id,exercise_notes," +
                "set_index,set_type,weight_kg,reps,distance_km,duration_seconds,rpe,phase",
        )

        for (w in workouts.filter { !it.workout.isInProgress }.sortedByDescending { it.workout.startedAtEpochMs }) {
            val startText = Instant.ofEpochMilli(w.workout.startedAtEpochMs).atZone(zoneId).format(formatter)
            val endText = Instant.ofEpochMilli(w.workout.endedAtEpochMs ?: w.workout.startedAtEpochMs).atZone(zoneId).format(formatter)

            for (ex in w.exercises) {
                if (!includeMobilityPhases && ex.workoutExercise.phase != WorkoutPhase.MAIN) continue
                ex.sets.filter { it.isCompleted }.sortedBy { it.setOrder }.forEachIndexed { idx, set ->
                    val setTypeText = when (set.setType) {
                        SetType.WARMUP -> "warmup"
                        SetType.DROP -> "dropset"
                        SetType.FAILURE -> "failure"
                        SetType.NORMAL -> "normal"
                    }
                    val fields = listOf(
                        w.workout.title,
                        startText,
                        endText,
                        w.workout.notes,
                        ex.exercise.name,
                        ex.workoutExercise.supersetGroupId?.toString().orEmpty(),
                        ex.workoutExercise.note,
                        idx.toString(),
                        setTypeText,
                        set.weightKg?.let { String.format(Locale.US, "%.2f", it) }.orEmpty(),
                        set.reps?.toString().orEmpty(),
                        set.distanceMeters?.let { String.format(Locale.US, "%.3f", it / 1000.0) }.orEmpty(),
                        set.durationSeconds?.toString().orEmpty(),
                        set.rpe?.let { String.format(Locale.US, "%.1f", it) }.orEmpty(),
                        ex.workoutExercise.phase.name,
                    )
                    sb.appendLine(fields.joinToString(",") { escapeCsv(it) })
                }
            }
        }
        return sb.toString()
    }

    private fun escapeCsv(value: String): String {
        return if (value.contains(',') || value.contains('"') || value.contains('\n') || value.contains('\r')) {
            "\"${value.replace("\"", "\"\"")}\""
        } else {
            value
        }
    }
}
