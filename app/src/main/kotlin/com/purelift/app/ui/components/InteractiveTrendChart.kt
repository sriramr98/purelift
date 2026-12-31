package com.purelift.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.purelift.app.ui.theme.PureLiftColors
import kotlin.math.roundToInt

data class ChartPoint(
    val value: Float,
    val label: String,
)

/**
 * Minimalist Swiss Editorial spline chart with crisp stroke, optional whisper-soft fill,
 * monospace axis readouts, and vermilion interactive scrub dot.
 */
@Composable
fun InteractiveTrendChart(
    points: List<ChartPoint>,
    unitSuffix: String,
    accentColor: Color = MaterialTheme.colorScheme.onBackground,
    modifier: Modifier = Modifier,
    chartHeight: Dp = 152.dp,
    showYAxis: Boolean = true,
    showFill: Boolean = false,
    formatValue: (Float) -> String = { if (it >= 100f) String.format("%.0f", it) else String.format("%.1f", it) },
) {
    var selectedIdx by remember(points) { mutableStateOf<Int?>(null) }

    if (points.isEmpty()) return

    val rawMin = points.minOf { it.value }
    val rawMax = points.maxOf { it.value }
    val span = (rawMax - rawMin).coerceAtLeast(1f)
    val minV = (rawMin - span * 0.14f).coerceAtLeast(0f)
    val maxV = rawMax + span * 0.14f
    val midV = (minV + maxV) / 2f

    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val surfaceBg = MaterialTheme.colorScheme.surfaceContainer

    val activeIdx = selectedIdx ?: points.lastIndex
    val activePoint = points.getOrNull(activeIdx)

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (activePoint != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = activePoint.label.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = labelColor,
                )
                Text(
                    text = "${formatValue(activePoint.value)} ${unitSuffix.uppercase()}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (selectedIdx != null) PureLiftColors.Vermilion else accentColor,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().height(chartHeight),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showYAxis) {
                Column(
                    modifier = Modifier.width(44.dp).fillMaxHeight().padding(vertical = 4.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(formatValue(maxV), style = MaterialTheme.typography.labelSmall, color = labelColor, maxLines = 1)
                    Text(formatValue(midV), style = MaterialTheme.typography.labelSmall, color = labelColor, maxLines = 1)
                    Text(formatValue(minV), style = MaterialTheme.typography.labelSmall, color = labelColor, maxLines = 1)
                }
                Spacer(Modifier.width(4.dp))
            }

            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .pointerInput(points) {
                        detectTapGestures { offset ->
                            if (points.size == 1) {
                                selectedIdx = 0
                            } else {
                                val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                selectedIdx = (frac * (points.size - 1)).roundToInt().coerceIn(0, points.lastIndex)
                            }
                        }
                    }
                    .pointerInput(points) {
                        detectHorizontalDragGestures(
                            onDragEnd = { selectedIdx = null },
                            onDragCancel = { selectedIdx = null },
                            onHorizontalDrag = { change, _ ->
                                change.consume()
                                if (points.size == 1) {
                                    selectedIdx = 0
                                } else {
                                    val frac = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                    selectedIdx = (frac * (points.size - 1)).roundToInt().coerceIn(0, points.lastIndex)
                                }
                            },
                        )
                    },
            ) {
                val w = size.width
                val h = size.height
                val topPad = 8.dp.toPx()
                val bottomPad = 8.dp.toPx()
                val chartH = (h - topPad - bottomPad).coerceAtLeast(1f)

                // Hairline baseline rule
                drawLine(
                    color = gridColor,
                    start = Offset(0f, topPad + chartH),
                    end = Offset(w, topPad + chartH),
                    strokeWidth = 1.dp.toPx(),
                )
                if (showYAxis) {
                    val dashEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                    listOf(0f, 0.5f).forEach { f ->
                        val gy = topPad + chartH * f
                        drawLine(gridColor, Offset(0f, gy), Offset(w, gy), strokeWidth = 1.dp.toPx(), pathEffect = dashEffect)
                    }
                }

                val coords = points.mapIndexed { idx, p ->
                    val x = if (points.size == 1) w / 2f else (idx.toFloat() / (points.size - 1)) * w
                    val normY = ((p.value - minV) / (maxV - minV).coerceAtLeast(0.01f)).coerceIn(0f, 1f)
                    val y = topPad + chartH * (1f - normY)
                    Offset(x, y)
                }

                if (coords.size > 1) {
                    val linePath = Path().apply {
                        moveTo(coords.first().x, coords.first().y)
                        for (i in 0 until coords.lastIndex) {
                            val p0 = coords[i]
                            val p1 = coords[i + 1]
                            val cx = (p0.x + p1.x) / 2f
                            cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
                        }
                    }
                    if (showFill) {
                        val fillPath = Path().apply {
                            addPath(linePath)
                            lineTo(coords.last().x, topPad + chartH)
                            lineTo(coords.first().x, topPad + chartH)
                            close()
                        }
                        drawPath(
                            path = fillPath,
                            brush = Brush.verticalGradient(
                                listOf(accentColor.copy(alpha = 0.14f), Color.Transparent),
                                startY = topPad,
                                endY = topPad + chartH,
                            ),
                        )
                    }
                    drawPath(
                        path = linePath,
                        color = accentColor,
                        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                }

                selectedIdx?.let { idx ->
                    coords.getOrNull(idx)?.let { pt ->
                        drawLine(
                            color = PureLiftColors.Vermilion.copy(alpha = 0.45f),
                            start = Offset(pt.x, topPad),
                            end = Offset(pt.x, topPad + chartH),
                            strokeWidth = 1.dp.toPx(),
                        )
                    }
                }

                val pt = coords.getOrNull(activeIdx)
                if (pt != null) {
                    val dotColor = if (selectedIdx != null) PureLiftColors.Vermilion else accentColor
                    drawCircle(color = surfaceBg, radius = 5.5.dp.toPx(), center = pt)
                    drawCircle(color = dotColor, radius = 3.6.dp.toPx(), center = pt)
                }
            }
        }

        if (points.size >= 2) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = if (showYAxis) 48.dp else 0.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(points.first().label.uppercase(), style = MaterialTheme.typography.labelSmall, color = labelColor)
                Text(
                    if (selectedIdx == null) "DRAG TO SCRUB" else "${activeIdx + 1} / ${points.size}",
                    style = MaterialTheme.typography.labelSmall,
                    color = labelColor.copy(alpha = 0.7f),
                )
                Text(points.last().label.uppercase(), style = MaterialTheme.typography.labelSmall, color = labelColor)
            }
        }
    }
}
