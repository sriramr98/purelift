package com.purelift.core.domain

import com.purelift.core.model.MuscleGroup
import com.purelift.core.model.WorkoutPhase
import org.junit.Assert.assertTrue
import org.junit.Test

class ExerciseCatalogTest {

    @Test
    fun catalogLoadsWithExpectedCountsAndUniqueIds() {
        val catalog = ExerciseCatalogLoader.loadDefaultCatalog()
        val ids = catalog.map { it.id }.toSet()
        assertTrue("Expected unique IDs", ids.size == catalog.size)

        val mainCount = catalog.count { it.defaultPhase == WorkoutPhase.MAIN }
        val warmupCount = catalog.count { it.defaultPhase == WorkoutPhase.WARMUP }
        val cooldownCount = catalog.count { it.defaultPhase == WorkoutPhase.COOLDOWN }

        assertTrue("Expected >= 340 main exercises, got $mainCount", mainCount >= 340)
        assertTrue("Expected >= 30 warmup drills, got $warmupCount", warmupCount >= 30)
        assertTrue("Expected >= 30 cooldown drills, got $cooldownCount", cooldownCount >= 30)

        // Ensure core muscle groups have representation in both main and mobility phases
        val coveredWarmup = catalog.filter { it.defaultPhase == WorkoutPhase.WARMUP }
            .flatMap { listOf(it.primaryMuscle) + it.secondaryMuscles }.toSet()
        val coveredCooldown = catalog.filter { it.defaultPhase == WorkoutPhase.COOLDOWN }
            .flatMap { listOf(it.primaryMuscle) + it.secondaryMuscles }.toSet()
        assertTrue(MuscleGroup.QUADS in coveredWarmup && MuscleGroup.FRONT_DELTS in coveredWarmup)
        assertTrue(MuscleGroup.HAMSTRINGS in coveredCooldown && MuscleGroup.CHEST in coveredCooldown)
    }
}
