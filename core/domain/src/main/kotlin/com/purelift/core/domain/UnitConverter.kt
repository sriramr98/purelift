package com.purelift.core.domain

import com.purelift.core.model.Exercise
import com.purelift.core.model.MeasurementUnit
import com.purelift.core.model.UserPreferences
import com.purelift.core.model.WeightUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.round

object UnitConverter {
    const val KG_TO_LB = 2.20462262185
    const val CM_TO_IN = 0.3937007874
    const val M_TO_KM = 0.001
    const val M_TO_MI = 0.00062137119

    fun kgToLb(kg: Double): Double = kg * KG_TO_LB

    fun lbToKg(lb: Double): Double = lb / KG_TO_LB

    fun cmToIn(cm: Double): Double = cm * CM_TO_IN

    fun inToCm(inches: Double): Double = inches / CM_TO_IN

    fun metersToDisplayDistance(meters: Double, unit: WeightUnit): Double =
        if (unit == WeightUnit.KG) meters * M_TO_KM else meters * M_TO_MI

    fun displayDistanceToMeters(distance: Double, unit: WeightUnit): Double =
        if (unit == WeightUnit.KG) distance / M_TO_KM else distance / M_TO_MI

    fun effectiveWeightUnit(exercise: Exercise, prefs: UserPreferences, override: WeightUnit? = null): WeightUnit =
        override ?: exercise.preferredUnit ?: prefs.defaultWeightUnit

    fun weightFromKg(kg: Double, unit: WeightUnit): Double =
        if (unit == WeightUnit.KG) kg else kgToLb(kg)

    fun weightToKg(value: Double, unit: WeightUnit): Double =
        if (unit == WeightUnit.KG) value else lbToKg(value)

    fun measurementFromCm(cm: Double, unit: MeasurementUnit): Double =
        if (unit == MeasurementUnit.CM) cm else cmToIn(cm)

    fun measurementToCm(value: Double, unit: MeasurementUnit): Double =
        if (unit == MeasurementUnit.CM) value else inToCm(value)

    fun formatWeight(kg: Double, unit: WeightUnit, includeUnit: Boolean = false): String {
        val converted = weightFromKg(kg, unit)
        val rounded = round(converted * 100.0) / 100.0
        val text = when {
            abs(rounded - round(rounded)) < 0.01 -> String.format(Locale.US, "%.0f", round(rounded))
            abs(rounded * 10.0 - round(rounded * 10.0)) < 0.05 -> String.format(Locale.US, "%.1f", rounded)
            else -> String.format(Locale.US, "%.2f", rounded)
        }
        return if (includeUnit) "$text ${unit.symbol}" else text
    }

    fun formatVolume(volumeKg: Double, unit: WeightUnit): String {
        val value = if (unit == WeightUnit.KG) volumeKg else kgToLb(volumeKg)
        return when {
            value >= 1000.0 -> String.format(Locale.US, "%,.0f %s", value, unit.symbol)
            else -> String.format(Locale.US, "%.0f %s", value, unit.symbol)
        }
    }

    fun formatDuration(totalSeconds: Int): String {
        val safe = totalSeconds.coerceAtLeast(0)
        val h = safe / 3600
        val m = (safe % 3600) / 60
        val s = safe % 60
        return if (h > 0) {
            String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        } else {
            String.format(Locale.US, "%d:%02d", m, s)
        }
    }

    fun formatMeasurement(cm: Double, unit: MeasurementUnit, includeUnit: Boolean = true): String {
        val v = measurementFromCm(cm, unit)
        val text = String.format(Locale.US, "%.1f", v)
        return if (includeUnit) "$text ${unit.symbol}" else text
    }
}
