package com.purelift.core.sync

import com.purelift.core.model.ExerciseCategory
import com.purelift.core.model.SetType
import com.purelift.core.model.WeightUnit
import com.purelift.core.model.WorkoutPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionMergerTest {

    @Test
    fun mergesConcurrentSetEditsAndPreservesAdHocWatchExercise() {
        val baseSet1 = SyncedSetState("s1", 0, SetType.NORMAL, weightKg = 60.0, reps = 8, isCompleted = false, updatedAtEpochMs = 100)
        val baseSet2 = SyncedSetState("s2", 1, SetType.NORMAL, weightKg = 60.0, reps = 8, isCompleted = false, updatedAtEpochMs = 100)
        val ex1 = SyncedExerciseState("we1", "e1", "Bench", ExerciseCategory.WEIGHT_REPS, WorkoutPhase.MAIN, 0, 90, WeightUnit.KG, listOf(baseSet1, baseSet2), 100)
        val phone = ActiveSessionSyncState(
            workoutId = "w1", title = "Push", startedAtEpochMs = 50,
            exercises = listOf(ex1.copy(sets = listOf(baseSet1.copy(weightKg = 65.0, updatedAtEpochMs = 300), baseSet2))),
            updatedAtEpochMs = 300,
        )
        val watchAdHoc = SyncedExerciseState(
            "we2", "e2", "Lateral Raise", ExerciseCategory.WEIGHT_REPS, WorkoutPhase.MAIN, 1, 60, WeightUnit.KG,
            listOf(SyncedSetState("s3", 0, SetType.NORMAL, weightKg = 10.0, reps = 15, isCompleted = true, updatedAtEpochMs = 250)),
            updatedAtEpochMs = 250,
        )
        val watch = ActiveSessionSyncState(
            workoutId = "w1", title = "Push", startedAtEpochMs = 50,
            exercises = listOf(
                ex1.copy(sets = listOf(baseSet1.copy(weightKg = 60.0, updatedAtEpochMs = 150), baseSet2.copy(isCompleted = true, reps = 9, updatedAtEpochMs = 280))),
                watchAdHoc,
            ),
            liveHeartRateBpm = 132,
            activeCaloriesKcal = 180.0,
            updatedAtEpochMs = 280,
        )

        val merged = SessionMerger.merge(phone, watch)
        assertEquals(2, merged.exercises.size)
        val mergedSets = merged.exercises.first { it.workoutExerciseId == "we1" }.sets
        assertEquals(65.0, mergedSets[0].weightKg!!, 1e-4)
        assertTrue(mergedSets[1].isCompleted)
        assertEquals(9, mergedSets[1].reps)
        assertEquals(132, merged.liveHeartRateBpm)
        assertEquals(180.0, merged.activeCaloriesKcal!!, 1e-4)
    }
}
