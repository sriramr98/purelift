package com.purelift.core.domain

import com.purelift.core.model.SetType
import com.purelift.core.model.WeightUnit
import kotlin.math.round

data class GeneratedWarmupSet(
    val setType: SetType = SetType.WARMUP,
    val weightKg: Double,
    val reps: Int,
    val percentLabel: String,
)

object WarmupSetGenerator {

    fun generate(
        workingWeightKg: Double,
        unit: WeightUnit = WeightUnit.KG,
        barWeightKg: Double = 20.0,
        barWeightLb: Double = 45.0,
    ): List<GeneratedWarmupSet> {
        if (workingWeightKg <= 0.0) return emptyList()

        val barDisplay = if (unit == WeightUnit.KG) barWeightKg else barWeightLb
        val workingDisplay = UnitConverter.weightFromKg(workingWeightKg, unit)
        val step = if (unit == WeightUnit.KG) 2.5 else 5.0

        fun roundToStep(value: Double): Double =
            (round(value / step) * step).coerceAtLeast(barDisplay)

        fun toKg(display: Double): Double = UnitConverter.weightToKg(display, unit)

        if (workingDisplay <= barDisplay * 1.15) {
            return listOf(
                GeneratedWarmupSet(weightKg = toKg(barDisplay), reps = 10, percentLabel = "Bar"),
            )
        }

        val sets = mutableListOf<GeneratedWarmupSet>()
        sets.add(GeneratedWarmupSet(weightKg = toKg(barDisplay), reps = 10, percentLabel = "Bar"))

        val pct50 = roundToStep(workingDisplay * 0.50)
        if (pct50 > barDisplay + 0.1 && pct50 < workingDisplay - 0.1) {
            sets.add(GeneratedWarmupSet(weightKg = toKg(pct50), reps = 6, percentLabel = "50%"))
        }

        val pct70 = roundToStep(workingDisplay * 0.70)
        if (pct70 > (sets.last().let { UnitConverter.weightFromKg(it.weightKg, unit) }) + 0.1 && pct70 < workingDisplay - 0.1) {
            sets.add(GeneratedWarmupSet(weightKg = toKg(pct70), reps = 3, percentLabel = "70%"))
        }

        val pct85 = roundToStep(workingDisplay * 0.85)
        if (pct85 > (sets.last().let { UnitConverter.weightFromKg(it.weightKg, unit) }) + 0.1 && pct85 < workingDisplay - 0.1) {
            sets.add(GeneratedWarmupSet(weightKg = toKg(pct85), reps = 1, percentLabel = "85%"))
        }

        return sets
    }
}
