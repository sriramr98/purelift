package com.purelift.core.sync

/**
 * Deterministic per-set Last-Write-Wins (LWW) merger for concurrent S25 Ultra and Watch Ultra edits.
 * Preserves ad-hoc exercises added on either device and reconciles rest timer and HR telemetry.
 */
object SessionMerger {

    fun merge(local: ActiveSessionSyncState, incoming: ActiveSessionSyncState): ActiveSessionSyncState {
        if (local.workoutId != incoming.workoutId) {
            return if (incoming.updatedAtEpochMs >= local.updatedAtEpochMs) incoming else local
        }

        val mergedExercisesMap = linkedMapOf<String, SyncedExerciseState>()
        local.exercises.forEach { mergedExercisesMap[it.workoutExerciseId] = it }

        for (incEx in incoming.exercises) {
            val locEx = mergedExercisesMap[incEx.workoutExerciseId]
            if (locEx == null) {
                mergedExercisesMap[incEx.workoutExerciseId] = incEx
            } else {
                val mergedSetsMap = linkedMapOf<String, SyncedSetState>()
                locEx.sets.forEach { mergedSetsMap[it.setId] = it }
                for (incSet in incEx.sets) {
                    val locSet = mergedSetsMap[incSet.setId]
                    if (locSet == null || incSet.updatedAtEpochMs > locSet.updatedAtEpochMs ||
                        (incSet.updatedAtEpochMs == locSet.updatedAtEpochMs && incSet.isCompleted && !locSet.isCompleted)
                    ) {
                        mergedSetsMap[incSet.setId] = incSet
                    }
                }
                val winnerHeader = if (incEx.updatedAtEpochMs >= locEx.updatedAtEpochMs) incEx else locEx
                mergedExercisesMap[incEx.workoutExerciseId] = winnerHeader.copy(
                    sets = mergedSetsMap.values.sortedBy { it.setOrder },
                )
            }
        }

        val newer = if (incoming.updatedAtEpochMs >= local.updatedAtEpochMs) incoming else local
        val older = if (newer === incoming) local else incoming

        return newer.copy(
            exercises = mergedExercisesMap.values.sortedWith(compareBy({ it.phase.ordinal }, { it.sortOrder })),
            restEndEpochMs = newer.restEndEpochMs,
            restDurationSeconds = newer.restDurationSeconds,
            liveHeartRateBpm = incoming.liveHeartRateBpm ?: local.liveHeartRateBpm,
            activeCaloriesKcal = maxOfNullable(local.activeCaloriesKcal, incoming.activeCaloriesKcal),
            totalCaloriesKcal = maxOfNullable(local.totalCaloriesKcal, incoming.totalCaloriesKcal),
            isInProgress = local.isInProgress && incoming.isInProgress,
            updatedAtEpochMs = maxOf(newer.updatedAtEpochMs, older.updatedAtEpochMs),
        )
    }

    private fun maxOfNullable(a: Double?, b: Double?): Double? = when {
        a == null -> b
        b == null -> a
        else -> maxOf(a, b)
    }
}
