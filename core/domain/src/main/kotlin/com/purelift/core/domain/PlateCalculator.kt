package com.purelift.core.domain

import com.purelift.core.model.WeightUnit
import kotlin.math.abs

data class PlateBreakdown(
    val targetWeight: Double,
    val barWeight: Double,
    val unit: WeightUnit,
    val platesPerSide: List<Double>,
    val achievedWeight: Double,
    val delta: Double,
)

object PlateCalculator {

    fun calculate(
        targetWeight: Double,
        barWeight: Double,
        availablePlates: List<Double>,
        unit: WeightUnit,
    ): PlateBreakdown {
        if (targetWeight <= barWeight) {
            return PlateBreakdown(
                targetWeight = targetWeight,
                barWeight = barWeight,
                unit = unit,
                platesPerSide = emptyList(),
                achievedWeight = barWeight,
                delta = barWeight - targetWeight,
            )
        }

        val sortedPlates = availablePlates.filter { it > 0.0 }.sortedDescending()
        var remainingPerSide = (targetWeight - barWeight) / 2.0
        val platesPerSide = mutableListOf<Double>()

        for (plate in sortedPlates) {
            while (remainingPerSide + 1e-6 >= plate) {
                platesPerSide.add(plate)
                remainingPerSide -= plate
            }
        }

        val achieved = barWeight + platesPerSide.sum() * 2.0
        val delta = if (abs(achieved - targetWeight) < 1e-4) 0.0 else achieved - targetWeight
        return PlateBreakdown(
            targetWeight = targetWeight,
            barWeight = barWeight,
            unit = unit,
            platesPerSide = platesPerSide,
            achievedWeight = achieved,
            delta = delta,
        )
    }
}
