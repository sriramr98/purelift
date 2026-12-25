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
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

data class ChartPoint(
    val value: Float,
    val label: String,
)

/**
 * Smooth interactive cubic-Bezier area chart with dashed horizontal gridlines,
 * Y-axis numeric labels, vertical gradient fill, and touch/drag scrub tooltip.
 */
@Composable
fun InteractiveTrendChart(
    points: List<ChartPoint>,
    unitSuffix: String,
    accentColor: Color,
    modifier: Modifier = Modifier,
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
                    text = activePoint.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = labelColor,
                )
                PureLiftPillBadge(
                    text = "${formatValue(activePoint.value)} $unitSuffix",
                    color = accentColor,
                    containerColor = accentColor.copy(alpha = 0.14f),
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().height(172.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Left Y-axis numeric labels
            Column(
                modifier = Modifier.width(46.dp).fillMaxHeight().padding(vertical = 4.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(formatValue(maxV), style = MaterialTheme.typography.labelSmall, color = labelColor, maxLines = 1)
                Text(formatValue(midV), style = MaterialTheme.typography.labelSmall, color = labelColor, maxLines = 1)
                Text(formatValue(minV), style = MaterialTheme.typography.labelSmall, color = labelColor, maxLines = 1)
            }

            Spacer(Modifier.width(4.dp))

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
                val topPad = 10.dp.toPx()
                val bottomPad = 10.dp.toPx()
                val chartH = (h - topPad - bottomPad).coerceAtLeast(1f)
                val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)

                // 3 dashed horizontal gridlines
                listOf(0f, 0.5f, 1f).forEach { f ->
                    val gy = topPad + chartH * f
                    drawLine(
                        color = gridColor,
                        start = Offset(0f, gy),
                        end = Offset(w, gy),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = dashEffect,
                    )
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
                    val fillPath = Path().apply {
                        addPath(linePath)
                        lineTo(coords.last().x, topPad + chartH)
                        lineTo(coords.first().x, topPad + chartH)
                        close()
                    }
                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(accentColor.copy(alpha = 0.28f), Color.Transparent),
                            startY = topPad,
                            endY = topPad + chartH,
                        ),
                    )
                    drawPath(
                        path = linePath,
                        color = accentColor,
                        style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                }

                // Vertical indicator line for scrubbed point
                selectedIdx?.let { idx ->
                    coords.getOrNull(idx)?.let { pt ->
                        drawLine(
                            color = accentColor.copy(alpha = 0.5f),
                            start = Offset(pt.x, topPad),
                            end = Offset(pt.x, topPad + chartH),
                            strokeWidth = 1.5.dp.toPx(),
                            pathEffect = dashEffect,
                        )
                    }
                }

                // Draw dots (highlight active point)
                val showAllDots = coords.size <= 16
                coords.forEachIndexed { idx, pt ->
                    val isCurrent = idx == activeIdx
                    if (showAllDots || isCurrent) {
                        if (isCurrent) {
                            drawCircle(color = accentColor.copy(alpha = 0.24f), radius = 10.dp.toPx(), center = pt)
                            drawCircle(color = surfaceBg, radius = 6.dp.toPx(), center = pt)
                            drawCircle(color = accentColor, radius = 4.2.dp.toPx(), center = pt)
                        } else {
                            drawCircle(color = accentColor, radius = 3.dp.toPx(), center = pt)
                        }
                    }
                }
            }
        }

        if (points.size >= 2) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 50.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(points.first().label, style = MaterialTheme.typography.labelSmall, color = labelColor)
                Text(
                    if (selectedIdx == null) "Drag to scrub" else "${activeIdx + 1} / ${points.size}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = labelColor.copy(alpha = 0.7f),
                )
                Text(points.last().label, style = MaterialTheme.typography.labelSmall, color = labelColor)
            }
        }
    }
}
