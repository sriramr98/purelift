package com.purelift.app.ui.analytics

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.purelift.app.ui.theme.PureLiftColors
import com.purelift.core.model.MuscleGroup
import com.purelift.core.model.MuscleVolumeSummary
import com.purelift.core.model.TargetStatus
import kotlin.math.hypot

private const val LOGICAL_W = 200f
private const val LOGICAL_H = 380f
private const val CENTER_X = 100f

private data class MusclePolygon(
    val muscle: MuscleGroup,
    val points: List<Pair<Float, Float>>,
)

private fun mirrorX(points: List<Pair<Float, Float>>): List<Pair<Float, Float>> =
    points.map { (x, y) -> (CENTER_X * 2f - x) to y }

private fun symmetricPair(muscle: MuscleGroup, leftPoints: List<Pair<Float, Float>>): List<MusclePolygon> = listOf(
    MusclePolygon(muscle, leftPoints),
    MusclePolygon(muscle, mirrorX(leftPoints)),
)

/**
 * Athletic full-body outer silhouette contour (logical 200 x 380 space), mirrored symmetrically.
 */
private val leftSilhouetteHalf = listOf(
    100f to 52f,
    92f to 53f,    // neck base
    86f to 62f,    // trap curve
    66f to 69f,    // acromion / shoulder crest
    54f to 76f,    // deltoid curve
    47f to 92f,    // outer delt
    44f to 112f,   // upper arm outer
    40f to 132f,   // elbow
    33f to 156f,   // forearm swell
    26f to 180f,   // wrist outer
    20f to 198f,   // hand outer
    24f to 206f,   // fingertip tip
    32f to 203f,   // palm inner
    36f to 184f,   // wrist inner
    45f to 158f,   // forearm inner
    52f to 134f,   // inner elbow
    58f to 112f,   // inner bicep
    64f to 99f,    // armpit fold
    67f to 116f,   // lat taper
    70f to 142f,   // ribcage
    72f to 164f,   // waist
    65f to 184f,   // hip crest
    63f to 206f,   // outer hip
    64f to 236f,   // outer quad sweep
    69f to 264f,   // knee outer
    67f to 290f,   // upper calf outer
    67f to 316f,   // calf peak outer
    72f to 348f,   // ankle outer
    69f to 364f,   // foot outer
    82f to 368f,   // toes
    88f to 362f,   // inner foot
    86f to 346f,   // inner ankle
    87f to 314f,   // inner calf
    86f to 284f,   // inner knee
    90f to 252f,   // inner thigh
    95f to 220f,   // groin side
    100f to 208f,  // pelvis center
)

private val bodySilhouettePoints: List<Pair<Float, Float>> =
    leftSilhouetteHalf + mirrorX(leftSilhouetteHalf.drop(1).dropLast(1).reversed())

// Sculpted FRONT anatomical muscle polygons (left half mirrored around x=100)
private val frontMusclePolygons: List<MusclePolygon> = buildList {
    // Traps (neck-to-acromion wedges)
    addAll(
        symmetricPair(
            MuscleGroup.TRAPS,
            listOf(95f to 56f, 89f to 62f, 70f to 70f, 75f to 75f, 94f to 71f),
        ),
    )
    // Front Delts
    addAll(
        symmetricPair(
            MuscleGroup.FRONT_DELTS,
            listOf(71f to 74f, 60f to 76f, 54f to 87f, 57f to 98f, 66f to 93f, 73f to 82f),
        ),
    )
    // Side Delts
    addAll(
        symmetricPair(
            MuscleGroup.SIDE_DELTS,
            listOf(59f to 76f, 50f to 82f, 47f to 96f, 51f to 105f, 56f to 98f, 54f to 86f),
        ),
    )
    // Chest (twin sculpted pectoralis plates split along sternum)
    addAll(
        symmetricPair(
            MuscleGroup.CHEST,
            listOf(97f to 77f, 84f to 75f, 72f to 79f, 67f to 91f, 71f to 103f, 86f to 107f, 97f to 104f),
        ),
    )
    // Biceps
    addAll(
        symmetricPair(
            MuscleGroup.BICEPS,
            listOf(58f to 102f, 50f to 106f, 46f to 120f, 48f to 133f, 55f to 131f, 60f to 116f),
        ),
    )
    // Forearms
    addAll(
        symmetricPair(
            MuscleGroup.FOREARMS,
            listOf(47f to 138f, 40f to 140f, 34f to 156f, 29f to 176f, 36f to 178f, 44f to 159f, 50f to 143f),
        ),
    )
    // Abs (3 sculpted tiers)
    add(MusclePolygon(MuscleGroup.ABS, listOf(90f to 110f, 99f to 110f, 99f to 125f, 89f to 125f)))
    add(MusclePolygon(MuscleGroup.ABS, listOf(101f to 110f, 110f to 110f, 111f to 125f, 101f to 125f)))
    add(MusclePolygon(MuscleGroup.ABS, listOf(89f to 128f, 99f to 128f, 99f to 144f, 89f to 144f)))
    add(MusclePolygon(MuscleGroup.ABS, listOf(101f to 128f, 111f to 128f, 111f to 144f, 101f to 144f)))
    add(MusclePolygon(MuscleGroup.ABS, listOf(89f to 147f, 99f to 147f, 99f to 168f, 91f to 170f)))
    add(MusclePolygon(MuscleGroup.ABS, listOf(101f to 147f, 111f to 147f, 109f to 170f, 101f to 168f)))
    // Obliques
    addAll(
        symmetricPair(
            MuscleGroup.OBLIQUES,
            listOf(84f to 112f, 70f to 110f, 71f to 138f, 73f to 162f, 85f to 168f, 87f to 144f, 86f to 125f),
        ),
    )
    // Quads (sweeping outer & teardrop inner thighs)
    addAll(
        symmetricPair(
            MuscleGroup.QUADS,
            listOf(79f to 184f, 68f to 190f, 65f to 216f, 67f to 244f, 72f to 264f, 82f to 262f, 84f to 238f, 85f to 210f),
        ),
    )
    // Adductors (inner upper thigh)
    addAll(
        symmetricPair(
            MuscleGroup.ADDUCTORS,
            listOf(91f to 194f, 84f to 196f, 86f to 224f, 88f to 248f, 93f to 232f, 95f to 209f),
        ),
    )
    // Calves (lower leg)
    addAll(
        symmetricPair(
            MuscleGroup.CALVES,
            listOf(74f to 276f, 68f to 292f, 69f to 318f, 74f to 342f, 81f to 342f, 85f to 318f, 84f to 290f),
        ),
    )
}

// Sculpted BACK anatomical muscle polygons
private val backMusclePolygons: List<MusclePolygon> = buildList {
    // Upper/mid diamond Traps hood
    add(
        MusclePolygon(
            MuscleGroup.TRAPS,
            listOf(100f to 55f, 88f to 62f, 73f to 72f, 80f to 88f, 100f to 106f, 120f to 88f, 127f to 72f, 112f to 62f),
        ),
    )
    // Rear Delts
    addAll(
        symmetricPair(
            MuscleGroup.REAR_DELTS,
            listOf(71f to 74f, 56f to 78f, 49f to 92f, 54f to 104f, 65f to 98f, 73f to 86f),
        ),
    )
    // Upper Back (rhomboids/teres)
    addAll(
        symmetricPair(
            MuscleGroup.UPPER_BACK,
            listOf(92f to 101f, 76f to 91f, 66f to 99f, 71f to 114f, 89f to 118f, 97f to 112f),
        ),
    )
    // Lats (sweeping V-taper wings)
    addAll(
        symmetricPair(
            MuscleGroup.LATS,
            listOf(93f to 120f, 69f to 114f, 66f to 128f, 71f to 148f, 84f to 156f, 93f to 144f),
        ),
    )
    // Lower Back (twin erector pillars)
    addAll(
        symmetricPair(
            MuscleGroup.LOWER_BACK,
            listOf(98f to 140f, 89f to 144f, 85f to 160f, 87f to 176f, 98f to 174f),
        ),
    )
    // Triceps
    addAll(
        symmetricPair(
            MuscleGroup.TRICEPS,
            listOf(57f to 102f, 49f to 104f, 45f to 120f, 47f to 135f, 56f to 133f, 61f to 117f),
        ),
    )
    // Forearms
    addAll(
        symmetricPair(
            MuscleGroup.FOREARMS,
            listOf(47f to 139f, 40f to 141f, 34f to 158f, 29f to 177f, 36f to 179f, 44f to 160f, 50f to 144f),
        ),
    )
    // Glutes (twin sculpted maximus plates)
    addAll(
        symmetricPair(
            MuscleGroup.GLUTES,
            listOf(98f to 176f, 82f to 176f, 70f to 186f, 68f to 206f, 78f to 217f, 94f to 214f, 99f to 198f),
        ),
    )
    // Abductors (lateral hip cap)
    addAll(
        symmetricPair(
            MuscleGroup.ABDUCTORS,
            listOf(71f to 182f, 64f to 188f, 63f to 206f, 68f to 212f, 71f to 196f),
        ),
    )
    // Hamstrings
    addAll(
        symmetricPair(
            MuscleGroup.HAMSTRINGS,
            listOf(93f to 218f, 76f to 218f, 68f to 234f, 69f to 258f, 75f to 270f, 86f to 268f, 92f to 246f),
        ),
    )
    // Calves (gastrocnemius twin-diamond)
    addAll(
        symmetricPair(
            MuscleGroup.CALVES,
            listOf(77f to 276f, 69f to 292f, 70f to 316f, 76f to 342f, 82f to 342f, 87f to 316f, 85f to 290f),
        ),
    )
}

private fun buildSmoothClosedPath(
    pts: List<Pair<Float, Float>>,
    scale: Float,
    offsetX: Float,
    offsetY: Float,
): Path {
    val path = Path()
    if (pts.size < 3) return path
    val n = pts.size
    fun tx(p: Pair<Float, Float>) = offsetX + p.first * scale
    fun ty(p: Pair<Float, Float>) = offsetY + p.second * scale

    // Smooth closed quadratic Bezier path through midpoints of consecutive vertices
    val startMidX = (tx(pts[n - 1]) + tx(pts[0])) / 2f
    val startMidY = (ty(pts[n - 1]) + ty(pts[0])) / 2f
    path.moveTo(startMidX, startMidY)
    for (i in 0 until n) {
        val curr = pts[i]
        val next = pts[(i + 1) % n]
        val midX = (tx(curr) + tx(next)) / 2f
        val midY = (ty(curr) + ty(next)) / 2f
        path.quadraticTo(tx(curr), ty(curr), midX, midY)
    }
    path.close()
    return path
}

private fun pointInPolygon(x: Float, y: Float, pts: List<Pair<Float, Float>>): Boolean {
    var inside = false
    var j = pts.lastIndex
    for (i in pts.indices) {
        val (xi, yi) = pts[i]
        val (xj, yj) = pts[j]
        val intersects = ((yi > y) != (yj > y)) &&
            (x < (xj - xi) * (y - yi) / ((yj - yi).takeIf { it != 0f } ?: 0.0001f) + xi)
        if (intersects) inside = !inside
        j = i
    }
    return inside
}

@Composable
fun MuscleHeatmapCanvas(
    isFront: Boolean,
    summaries: List<MuscleVolumeSummary>,
    selectedMuscle: MuscleGroup?,
    onSelectMuscle: (MuscleGroup) -> Unit,
    modifier: Modifier = Modifier,
) {
    val polygons = if (isFront) frontMusclePolygons else backMusclePolygons
    val heatMap = summaries.associateBy { it.muscle }

    val isDark = MaterialTheme.colorScheme.background.red < 0.5f
    val silhouetteFill = if (isDark) Color(0xFF0C121D) else Color(0xFFE9EFF8)
    val silhouetteStroke = if (isDark) Color(0xFF28364C) else Color(0xFFB6C4D8)
    val idleMuscleFill = if (isDark) Color(0xFF1A2434) else Color(0xFFD5DFEE)
    val idleMuscleStroke = if (isDark) Color(0xFF2A3950) else Color(0xFFB2C1D6)
    val selectionStroke = if (isDark) Color.White else Color(0xFF0F172A)

    Canvas(
        modifier = modifier
            .height(300.dp)
            .fillMaxWidth()
            .pointerInput(isFront, summaries) {
                detectTapGestures { offset ->
                    val scale = minOf(size.width / LOGICAL_W, size.height / LOGICAL_H)
                    val ox = (size.width - LOGICAL_W * scale) / 2f
                    val oy = (size.height - LOGICAL_H * scale) / 2f
                    val lx = (offset.x - ox) / scale
                    val ly = (offset.y - oy) / scale

                    val directHit = polygons.firstOrNull { pointInPolygon(lx, ly, it.points) }
                    if (directHit != null) {
                        onSelectMuscle(directHit.muscle)
                    } else {
                        // Small nearest-centroid fallback for slim muscles (rear delts, forearms, adductors)
                        val nearest = polygons.minByOrNull { poly ->
                            val cx = poly.points.map { it.first }.average().toFloat()
                            val cy = poly.points.map { it.second }.average().toFloat()
                            hypot(lx - cx, ly - cy)
                        }
                        if (nearest != null) {
                            val cx = nearest.points.map { it.first }.average().toFloat()
                            val cy = nearest.points.map { it.second }.average().toFloat()
                            if (hypot(lx - cx, ly - cy) <= 16f) {
                                onSelectMuscle(nearest.muscle)
                            }
                        }
                    }
                }
            },
    ) {
        val scale = minOf(size.width / LOGICAL_W, size.height / LOGICAL_H)
        val ox = (size.width - LOGICAL_W * scale) / 2f
        val oy = (size.height - LOGICAL_H * scale) / 2f

        // Layer 1: Head & Full-Body Anatomical Silhouette
        drawOval(
            color = silhouetteFill,
            topLeft = Offset(ox + 85.5f * scale, oy + 10f * scale),
            size = Size(29f * scale, 41f * scale),
        )
        drawOval(
            color = silhouetteStroke,
            topLeft = Offset(ox + 85.5f * scale, oy + 10f * scale),
            size = Size(29f * scale, 41f * scale),
            style = Stroke(width = 1.4.dp.toPx()),
        )

        val bodyPath = buildSmoothClosedPath(bodySilhouettePoints, scale, ox, oy)
        drawPath(path = bodyPath, color = silhouetteFill)
        drawPath(
            path = bodyPath,
            color = silhouetteStroke,
            style = Stroke(width = 1.3.dp.toPx(), join = StrokeJoin.Round),
        )

        // Subtle center anatomical spine/sternum guide line
        drawLine(
            color = silhouetteStroke.copy(alpha = 0.35f),
            start = Offset(ox + CENTER_X * scale, oy + 62f * scale),
            end = Offset(ox + CENTER_X * scale, oy + 178f * scale),
            strokeWidth = 0.8.dp.toPx(),
        )

        // Layer 2: Sculpted Muscle Groups
        polygons.forEach { poly ->
            val summary = heatMap[poly.muscle]
            val heat = summary?.heatIntensity ?: 0f
            val isSelected = selectedMuscle == poly.muscle

            val baseFill = when {
                heat <= 0.01f -> idleMuscleFill
                heat < 0.65f -> lerp(Color(0xFF1D3E78), PureLiftColors.ElectricBlue, heat / 0.65f)
                summary?.status == TargetStatus.OVER -> lerp(PureLiftColors.ElectricBlue, PureLiftColors.Amber, ((heat - 0.65f) / 0.35f).coerceIn(0f, 1f))
                else -> lerp(PureLiftColors.ElectricBlue, PureLiftColors.Emerald, ((heat - 0.65f) / 0.35f).coerceIn(0f, 1f))
            }
            val finalFill = if (isSelected) lerp(baseFill, selectionStroke, 0.18f) else baseFill
            val path = buildSmoothClosedPath(poly.points, scale, ox, oy)

            drawPath(path = path, color = finalFill)
            drawPath(
                path = path,
                color = if (isSelected) selectionStroke else idleMuscleStroke.copy(alpha = if (heat > 0.01f) 0.45f else 0.9f),
                style = Stroke(
                    width = if (isSelected) 2.2.dp.toPx() else 0.85.dp.toPx(),
                    join = StrokeJoin.Round,
                ),
            )
        }
    }
}
