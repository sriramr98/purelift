package com.purelift.app.ui.analytics

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.purelift.app.ui.theme.LocalIsDarkTheme
import com.purelift.app.ui.theme.PureLiftColors
import com.purelift.core.model.MuscleGroup
import com.purelift.core.model.MuscleVolumeSummary
import kotlin.math.hypot

private const val PANEL_W = 200f
private const val DUAL_W = 416f
private const val BACK_OFFSET_X = 216f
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

private val leftSilhouetteHalf = listOf(
    100f to 52f,
    92f to 53f,
    86f to 62f,
    66f to 69f,
    54f to 76f,
    47f to 92f,
    44f to 112f,
    40f to 132f,
    33f to 156f,
    26f to 180f,
    20f to 198f,
    24f to 206f,
    32f to 203f,
    36f to 184f,
    45f to 158f,
    52f to 134f,
    58f to 112f,
    64f to 99f,
    67f to 116f,
    70f to 142f,
    72f to 164f,
    65f to 184f,
    63f to 206f,
    64f to 236f,
    69f to 264f,
    67f to 290f,
    67f to 316f,
    72f to 348f,
    69f to 364f,
    82f to 368f,
    88f to 362f,
    86f to 346f,
    87f to 314f,
    86f to 284f,
    90f to 252f,
    95f to 220f,
    100f to 208f,
)

private val bodySilhouettePoints: List<Pair<Float, Float>> =
    leftSilhouetteHalf + mirrorX(leftSilhouetteHalf.drop(1).dropLast(1).reversed())

private val frontMusclePolygons: List<MusclePolygon> = buildList {
    addAll(symmetricPair(MuscleGroup.TRAPS, listOf(95f to 56f, 89f to 62f, 70f to 70f, 75f to 75f, 94f to 71f)))
    addAll(symmetricPair(MuscleGroup.FRONT_DELTS, listOf(71f to 74f, 60f to 76f, 54f to 87f, 57f to 98f, 66f to 93f, 73f to 82f)))
    addAll(symmetricPair(MuscleGroup.SIDE_DELTS, listOf(59f to 76f, 50f to 82f, 47f to 96f, 51f to 105f, 56f to 98f, 54f to 86f)))
    addAll(symmetricPair(MuscleGroup.CHEST, listOf(97f to 77f, 84f to 75f, 72f to 79f, 67f to 91f, 71f to 103f, 86f to 107f, 97f to 104f)))
    addAll(symmetricPair(MuscleGroup.BICEPS, listOf(58f to 102f, 50f to 106f, 46f to 120f, 48f to 133f, 55f to 131f, 60f to 116f)))
    addAll(symmetricPair(MuscleGroup.FOREARMS, listOf(47f to 138f, 40f to 140f, 34f to 156f, 29f to 176f, 36f to 178f, 44f to 159f, 50f to 143f)))
    add(MusclePolygon(MuscleGroup.ABS, listOf(90f to 110f, 99f to 110f, 99f to 125f, 89f to 125f)))
    add(MusclePolygon(MuscleGroup.ABS, listOf(101f to 110f, 110f to 110f, 111f to 125f, 101f to 125f)))
    add(MusclePolygon(MuscleGroup.ABS, listOf(89f to 128f, 99f to 128f, 99f to 144f, 89f to 144f)))
    add(MusclePolygon(MuscleGroup.ABS, listOf(101f to 128f, 111f to 128f, 111f to 144f, 101f to 144f)))
    add(MusclePolygon(MuscleGroup.ABS, listOf(89f to 147f, 99f to 147f, 99f to 168f, 91f to 170f)))
    add(MusclePolygon(MuscleGroup.ABS, listOf(101f to 147f, 111f to 147f, 109f to 170f, 101f to 168f)))
    addAll(symmetricPair(MuscleGroup.OBLIQUES, listOf(84f to 112f, 70f to 110f, 71f to 138f, 73f to 162f, 85f to 168f, 87f to 144f, 86f to 125f)))
    addAll(symmetricPair(MuscleGroup.QUADS, listOf(79f to 184f, 68f to 190f, 65f to 216f, 67f to 244f, 72f to 264f, 82f to 262f, 84f to 238f, 85f to 210f)))
    addAll(symmetricPair(MuscleGroup.ADDUCTORS, listOf(91f to 194f, 84f to 196f, 86f to 224f, 88f to 248f, 93f to 232f, 95f to 209f)))
    addAll(symmetricPair(MuscleGroup.CALVES, listOf(74f to 276f, 68f to 292f, 69f to 318f, 74f to 342f, 81f to 342f, 85f to 318f, 84f to 290f)))
}

private val backMusclePolygons: List<MusclePolygon> = buildList {
    add(MusclePolygon(MuscleGroup.TRAPS, listOf(100f to 55f, 88f to 62f, 73f to 72f, 80f to 88f, 100f to 106f, 120f to 88f, 127f to 72f, 112f to 62f)))
    addAll(symmetricPair(MuscleGroup.REAR_DELTS, listOf(71f to 74f, 56f to 78f, 49f to 92f, 54f to 104f, 65f to 98f, 73f to 86f)))
    addAll(symmetricPair(MuscleGroup.UPPER_BACK, listOf(92f to 101f, 76f to 91f, 66f to 99f, 71f to 114f, 89f to 118f, 97f to 112f)))
    addAll(symmetricPair(MuscleGroup.LATS, listOf(93f to 120f, 69f to 114f, 66f to 128f, 71f to 148f, 84f to 156f, 93f to 144f)))
    addAll(symmetricPair(MuscleGroup.LOWER_BACK, listOf(98f to 140f, 89f to 144f, 85f to 160f, 87f to 176f, 98f to 174f)))
    addAll(symmetricPair(MuscleGroup.TRICEPS, listOf(57f to 102f, 49f to 104f, 45f to 120f, 47f to 135f, 56f to 133f, 61f to 117f)))
    addAll(symmetricPair(MuscleGroup.FOREARMS, listOf(47f to 139f, 40f to 141f, 34f to 158f, 29f to 177f, 36f to 179f, 44f to 160f, 50f to 144f)))
    addAll(symmetricPair(MuscleGroup.GLUTES, listOf(98f to 176f, 82f to 176f, 70f to 186f, 68f to 206f, 78f to 217f, 94f to 214f, 99f to 198f)))
    addAll(symmetricPair(MuscleGroup.ABDUCTORS, listOf(71f to 182f, 64f to 188f, 63f to 206f, 68f to 212f, 71f to 196f)))
    addAll(symmetricPair(MuscleGroup.HAMSTRINGS, listOf(93f to 218f, 76f to 218f, 68f to 234f, 69f to 258f, 75f to 270f, 86f to 268f, 92f to 246f)))
    addAll(symmetricPair(MuscleGroup.CALVES, listOf(77f to 276f, 69f to 292f, 70f to 316f, 76f to 342f, 82f to 342f, 87f to 316f, 85f to 290f)))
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
    path.moveTo((tx(pts[n - 1]) + tx(pts[0])) / 2f, (ty(pts[n - 1]) + ty(pts[0])) / 2f)
    for (i in 0 until n) {
        val curr = pts[i]
        val next = pts[(i + 1) % n]
        path.quadraticTo(tx(curr), ty(curr), (tx(curr) + tx(next)) / 2f, (ty(curr) + ty(next)) / 2f)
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

private fun hitTestPanel(lx: Float, ly: Float, polygons: List<MusclePolygon>): MuscleGroup? {
    val direct = polygons.firstOrNull { pointInPolygon(lx, ly, it.points) }
    if (direct != null) return direct.muscle
    val nearest = polygons.minByOrNull { poly ->
        val cx = poly.points.map { it.first }.average().toFloat()
        val cy = poly.points.map { it.second }.average().toFloat()
        hypot(lx - cx, ly - cy)
    } ?: return null
    val cx = nearest.points.map { it.first }.average().toFloat()
    val cy = nearest.points.map { it.second }.average().toFloat()
    return nearest.muscle.takeIf { hypot(lx - cx, ly - cy) <= 16f }
}

private fun DrawScope.drawBodyFigure(
    polygons: List<MusclePolygon>,
    heatMap: Map<MuscleGroup, MuscleVolumeSummary>,
    selectedMuscle: MuscleGroup?,
    isDark: Boolean,
    scale: Float,
    ox: Float,
    oy: Float,
) {
    val silhouetteFill = if (isDark) Color(0xFF131419) else Color(0xFFFAF9F5)
    val silhouetteStroke = if (isDark) Color(0xFF4F535E) else Color(0xFF111214)
    val idleMuscleFill = if (isDark) Color(0xFF23252D) else Color(0xFF202226)
    val muscleGapStroke = if (isDark) Color(0xFF131419) else Color(0xFFFAF9F5)
    val selectedOutline = if (isDark) Color.White else Color(0xFF111214)

    // Head oval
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

    // Body outer silhouette engraving contour
    val bodyPath = buildSmoothClosedPath(bodySilhouettePoints, scale, ox, oy)
    drawPath(path = bodyPath, color = silhouetteFill)
    drawPath(
        path = bodyPath,
        color = silhouetteStroke,
        style = Stroke(width = 1.4.dp.toPx(), join = StrokeJoin.Round),
    )

    // Subtle center sternum / spine axis
    drawLine(
        color = silhouetteStroke.copy(alpha = 0.28f),
        start = Offset(ox + CENTER_X * scale, oy + 62f * scale),
        end = Offset(ox + CENTER_X * scale, oy + 178f * scale),
        strokeWidth = 0.8.dp.toPx(),
    )

    // Anatomical muscle plates with alabaster engraving gaps + vermilion heat scale
    polygons.forEach { poly ->
        val summary = heatMap[poly.muscle]
        val heat = summary?.heatIntensity ?: 0f
        val isSelected = selectedMuscle == poly.muscle

        val baseFill = when {
            heat <= 0.01f -> idleMuscleFill
            heat < 0.45f -> lerp(Color(0xFFFFB29C), Color(0xFFFF7A54), (heat / 0.45f).coerceIn(0f, 1f))
            else -> lerp(Color(0xFFFF7A54), PureLiftColors.Vermilion, ((heat - 0.45f) / 0.55f).coerceIn(0f, 1f))
        }
        val path = buildSmoothClosedPath(poly.points, scale, ox, oy)
        drawPath(path = path, color = baseFill)
        drawPath(
            path = path,
            color = if (isSelected) selectedOutline else muscleGapStroke,
            style = Stroke(
                width = if (isSelected) 2.2.dp.toPx() else 1.15.dp.toPx(),
                join = StrokeJoin.Round,
            ),
        )
    }
}

/**
 * Side-by-side Front & Back Swiss Editorial anatomical muscle engraving heatmap.
 * Charcoal unworked fibers with alabaster spacing gaps and Vermilion heat zones.
 */
@Composable
fun DualMuscleHeatmapCanvas(
    summaries: List<MuscleVolumeSummary>,
    selectedMuscle: MuscleGroup?,
    onSelectMuscle: (MuscleGroup) -> Unit,
    modifier: Modifier = Modifier,
) {
    val heatMap = summaries.associateBy { it.muscle }
    val isDark = LocalIsDarkTheme.current

    Canvas(
        modifier = modifier
            .height(276.dp)
            .fillMaxWidth()
            .pointerInput(summaries) {
                detectTapGestures { offset ->
                    val scale = minOf(size.width / DUAL_W, size.height / LOGICAL_H)
                    val baseOx = (size.width - DUAL_W * scale) / 2f
                    val baseOy = (size.height - LOGICAL_H * scale) / 2f
                    val lx = (offset.x - baseOx) / scale
                    val ly = (offset.y - baseOy) / scale

                    val hit = if (lx < PANEL_W + 8f) {
                        hitTestPanel(lx, ly, frontMusclePolygons)
                    } else {
                        hitTestPanel(lx - BACK_OFFSET_X, ly, backMusclePolygons)
                    }
                    hit?.let(onSelectMuscle)
                }
            },
    ) {
        val scale = minOf(size.width / DUAL_W, size.height / LOGICAL_H)
        val baseOx = (size.width - DUAL_W * scale) / 2f
        val baseOy = (size.height - LOGICAL_H * scale) / 2f

        drawBodyFigure(
            polygons = frontMusclePolygons,
            heatMap = heatMap,
            selectedMuscle = selectedMuscle,
            isDark = isDark,
            scale = scale,
            ox = baseOx,
            oy = baseOy,
        )
        drawBodyFigure(
            polygons = backMusclePolygons,
            heatMap = heatMap,
            selectedMuscle = selectedMuscle,
            isDark = isDark,
            scale = scale,
            ox = baseOx + BACK_OFFSET_X * scale,
            oy = baseOy,
        )
    }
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
    val isDark = LocalIsDarkTheme.current

    Canvas(
        modifier = modifier
            .height(290.dp)
            .fillMaxWidth()
            .pointerInput(isFront, summaries) {
                detectTapGestures { offset ->
                    val scale = minOf(size.width / PANEL_W, size.height / LOGICAL_H)
                    val ox = (size.width - PANEL_W * scale) / 2f
                    val oy = (size.height - LOGICAL_H * scale) / 2f
                    hitTestPanel((offset.x - ox) / scale, (offset.y - oy) / scale, polygons)?.let(onSelectMuscle)
                }
            },
    ) {
        val scale = minOf(size.width / PANEL_W, size.height / LOGICAL_H)
        val ox = (size.width - PANEL_W * scale) / 2f
        val oy = (size.height - LOGICAL_H * scale) / 2f
        drawBodyFigure(polygons, heatMap, selectedMuscle, isDark, scale, ox, oy)
    }
}
