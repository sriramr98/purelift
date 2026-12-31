package com.purelift.core.model

import kotlinx.serialization.Serializable

@Serializable
data class UserPreferences(
    val defaultWeightUnit: WeightUnit = WeightUnit.KG,
    val defaultMeasurementUnit: MeasurementUnit = MeasurementUnit.CM,
    val effortMetric: EffortMetric = EffortMetric.RPE,
    val themeMode: ThemeMode = ThemeMode.LIGHT,
    val defaultRestSeconds: Int = 90,
    val autoStartRestTimer: Boolean = true,
    val restSoundEnabled: Boolean = true,
    val restVibrateEnabled: Boolean = true,
    val barWeightKg: Double = 20.0,
    val availablePlatesKg: List<Double> = listOf(25.0, 20.0, 15.0, 10.0, 5.0, 2.5, 1.25),
    val barWeightLb: Double = 45.0,
    val availablePlatesLb: List<Double> = listOf(45.0, 35.0, 25.0, 10.0, 5.0, 2.5),
    val watchWeightStepKg: Double = 2.5,
    val watchWeightStepLb: Double = 5.0,
    val weeklyWorkoutGoal: Int = 4,
    val biometricLockPhotos: Boolean = false,
    val healthConnectAutoSync: Boolean = true,
    val autoSuggestMobility: Boolean = true,
    val hasCompletedOnboarding: Boolean = false,
    val swissThemeApplied: Boolean = false,
)
