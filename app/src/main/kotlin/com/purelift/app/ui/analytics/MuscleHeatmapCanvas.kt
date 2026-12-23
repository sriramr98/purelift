package com.purelift.app.ui.analytics

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.purelift.app.ui.theme.PureLiftColors
import com.purelift.core.model.MuscleGroup
import com.purelift.core.model.MuscleVolumeSummary

private data class MuscleRegion(
    val muscle: MuscleGroup,
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
    val radius: Float = 0.04f,
)

private val frontRegions = listOf(
    MuscleRegion(MuscleGroup.TRAPS, 0.36f, 0.14f, 0.28f, 0.05f),
    MuscleRegion(MuscleGroup.FRONT_DELTS, 0.22f, 0.19f, 0.12f, 0.09f),
    MuscleRegion(MuscleGroup.FRONT_DELTS, 0.66f, 0.19f, 0.12f, 0.09f),
    MuscleRegion(MuscleGroup.SIDE_DELTS, 0.16f, 0.22f, 0.07f, 0.07f),
    MuscleRegion(MuscleGroup.SIDE_DELTS, 0.77f, 0.22f, 0.07f, 0.07f),
    MuscleRegion(MuscleGroup.CHEST, 0.34f, 0.20f, 0.32f, 0.11f),
    MuscleRegion(MuscleGroup.BICEPS, 0.17f, 0.31f, 0.09f, 0.12f),
    MuscleRegion(MuscleGroup.BICEPS, 0.74f, 0.31f, 0.09f, 0.12f),
    MuscleRegion(MuscleGroup.FOREARMS, 0.13f, 0.45f, 0.08f, 0.13f),
    MuscleRegion(MuscleGroup.FOREARMS, 0.79f, 0.45f, 0.08f, 0.13f),
    MuscleRegion(MuscleGroup.ABS, 0.40f, 0.32f, 0.20f, 0.17f),
    MuscleRegion(MuscleGroup.OBLIQUES, 0.32f, 0.33f, 0.07f, 0.15f),
    MuscleRegion(MuscleGroup.OBLIQUES, 0.61f, 0.33f, 0.07f, 0.15f),
    MuscleRegion(MuscleGroup.ADDUCTORS, 0.43f, 0.53f, 0.14f, 0.15f),
    MuscleRegion(MuscleGroup.QUADS, 0.31f, 0.52f, 0.12f, 0.20f),
    MuscleRegion(MuscleGroup.QUADS, 0.57f, 0.52f, 0.12f, 0.20f),
    MuscleRegion(MuscleGroup.CALVES, 0.32f, 0.75f, 0.10f, 0.18f),
    MuscleRegion(MuscleGroup.CALVES, 0.58f, 0.75f, 0.10f, 0.18f),
)

private val backRegions = listOf(
    MuscleRegion(MuscleGroup.TRAPS, 0.34f, 0.14f, 0.32f, 0.09f),
    MuscleRegion(MuscleGroup.REAR_DELTS, 0.20f, 0.19f, 0.12f, 0.08f),
    MuscleRegion(MuscleGroup.REAR_DELTS, 0.68f, 0.19f, 0.12f, 0.08f),
    MuscleRegion(MuscleGroup.UPPER_BACK, 0.34f, 0.23f, 0.32f, 0.10f),
    MuscleRegion(MuscleGroup.LATS, 0.31f, 0.31f, 0.14f, 0.14f),
    MuscleRegion(MuscleGroup.LATS, 0.55f, 0.31f, 0.14f, 0.14f),
    MuscleRegion(MuscleGroup.LOWER_BACK, 0.40f, 0.39f, 0.20f, 0.10f),
    MuscleRegion(MuscleGroup.TRICEPS, 0.17f, 0.29f, 0.09f, 0.14f),
    MuscleRegion(MuscleGroup.TRICEPS, 0.74f, 0.29f, 0.09f, 0.14f),
    MuscleRegion(MuscleGroup.FOREARMS, 0.13f, 0.45f, 0.08f, 0.13f),
    MuscleRegion(MuscleGroup.FOREARMS, 0.79f, 0.45f, 0.08f, 0.13f),
    MuscleRegion(MuscleGroup.GLUTES, 0.32f, 0.49f, 0.36f, 0.10f),
    MuscleRegion(MuscleGroup.ABDUCTORS, 0.28f, 0.51f, 0.05f, 0.09f),
    MuscleRegion(MuscleGroup.ABDUCTORS, 0.67f, 0.51f, 0.05f, 0.09f),
    MuscleRegion(MuscleGroup.HAMSTRINGS, 0.32f, 0.60f, 0.15f, 0.14f),
    MuscleRegion(MuscleGroup.HAMSTRINGS, 0.53f, 0.60f, 0.15f, 0.14f),
    MuscleRegion(MuscleGroup.CALVES, 0.33f, 0.76f, 0.11f, 0.17f),
    MuscleRegion(MuscleGroup.CALVES, 0.56f, 0.76f, 0.11f, 0.17f),
)

@Composable
fun MuscleHeatmapCanvas(
    isFront: Boolean,
    summaries: List<MuscleVolumeSummary>,
    selectedMuscle: MuscleGroup?,
    onSelectMuscle: (MuscleGroup) -> Unit,
    modifier: Modifier = Modifier,
) {
    val regions = if (isFront) frontRegions else backRegions
    val heatMap = summaries.associateBy { it.muscle }

    Canvas(
        modifier = modifier
            .height(270.dp)
            .fillMaxWidth()
            .pointerInput(isFront, summaries) {
                detectTapGestures { offset ->
                    val nx = offset.x / size.width
                    val ny = offset.y / size.height
                    val hit = regions.firstOrNull { r ->
                        nx in r.x..(r.x + r.w) && ny in r.y..(r.y + r.h)
                    }
                    hit?.let { onSelectMuscle(it.muscle) }
                }
            },
    ) {
        val w = size.width
        val h = size.height

        // Head silhouette
        drawCircle(
            color = Color(0xFF1F2733),
            radius = minOf(w, h) * 0.068f,
            center = Offset(w * 0.5f, h * 0.075f),
        )

        regions.forEach { region ->
            val summary = heatMap[region.muscle]
            val heat = summary?.heatIntensity ?: 0f
            val baseColor = if (heat <= 0.01f) {
                Color(0xFF1D2430)
            } else if (heat < 0.65f) {
                lerp(Color(0xFF1B3A6B), PureLiftColors.ElectricBlue, heat / 0.65f)
            } else {
                lerp(PureLiftColors.ElectricBlue, PureLiftColors.Amber, (heat - 0.65f) / 0.35f)
            }

            drawRoundRect(
                color = baseColor,
                topLeft = Offset(region.x * w, region.y * h),
                size = Size(region.w * w, region.h * h),
                cornerRadius = CornerRadius(region.radius * minOf(w, h), region.radius * minOf(w, h)),
            )

            if (selectedMuscle == region.muscle) {
                drawRoundRect(
                    color = Color.White,
                    topLeft = Offset(region.x * w, region.y * h),
                    size = Size(region.w * w, region.h * h),
                    cornerRadius = CornerRadius(region.radius * minOf(w, h), region.radius * minOf(w, h)),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3f),
                )
            }
        }
    }
}
