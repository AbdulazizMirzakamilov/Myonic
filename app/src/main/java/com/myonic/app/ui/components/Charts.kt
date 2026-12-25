package com.myonic.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.myonic.app.core.format.Formatters
import com.myonic.app.core.time.DateTimeUtils
import com.myonic.app.domain.model.WeeklyVolumePoint
import com.myonic.app.domain.model.WeightDataPoint
import com.myonic.app.ui.theme.MyonicTheme
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun WeeklyVolumeBarChart(
    points: List<WeeklyVolumePoint>,
    modifier: Modifier = Modifier,
    height: Dp = 180.dp,
) {
    val semantic = MyonicTheme.semantic
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val primaryColor = semantic.chartPrimary
    val accentColor = semantic.chartAccent
    var selectedIdx by remember(points) { mutableStateOf<Int?>(null) }

    if (points.isEmpty()) {
        ChartEmptyPlaceholder("Нет данных для графика объёма", height, modifier)
        return
    }

    val maxVol = max(1.0, points.maxOf { it.volumeKg })
    val peakIdx = points.indices.maxByOrNull { points[it].volumeKg } ?: -1
    val progress by animateFloatAsState(
        targetValue = 1f,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 260f),
        label = "volumeBarAnim",
    )

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val activePoint = selectedIdx?.let { points.getOrNull(it) } ?: points.getOrNull(peakIdx)
        if (activePoint != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (selectedIdx != null) "Неделя ${activePoint.label}" else "Пик: ${activePoint.label}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = Formatters.volume(activePoint.volumeKg),
                    style = MaterialTheme.typography.titleSmall,
                    color = if (selectedIdx == peakIdx || selectedIdx == null) accentColor else primaryColor,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .pointerInput(points) {
                    detectTapGestures { offset ->
                        val slotWidth = size.width.toFloat() / points.size.coerceAtLeast(1)
                        val idx = (offset.x / slotWidth).toInt().coerceIn(0, points.lastIndex)
                        selectedIdx = if (selectedIdx == idx) null else idx
                    }
                },
        ) {
            val slot = size.width / points.size.coerceAtLeast(1)
            val barWidth = (slot * 0.56f).coerceIn(8f, 44f)
            val topPad = 12f
            val bottomPad = 6f
            val usableH = (size.height - topPad - bottomPad).coerceAtLeast(10f)

            points.forEachIndexed { idx, p ->
                val x = idx * slot + (slot - barWidth) / 2f
                val ratio = (p.volumeKg / maxVol).toFloat().coerceIn(0f, 1f) * progress
                val h = if (p.volumeKg <= 0.0) 8f else max(12f, usableH * ratio)
                val color = when {
                    p.volumeKg <= 0.0 -> trackColor
                    selectedIdx == idx -> accentColor
                    idx == peakIdx -> accentColor
                    else -> primaryColor
                }.copy(alpha = if (selectedIdx == null || selectedIdx == idx) 1f else 0.45f)

                drawRoundRect(
                    color = color,
                    topLeft = Offset(x, size.height - bottomPad - h),
                    size = Size(barWidth, h),
                    cornerRadius = CornerRadius(12f, 12f),
                )
            }
        }

        // X-axis decimated labels
        val step = when {
            points.size <= 6 -> 1
            points.size <= 10 -> 2
            else -> 3
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            points.forEachIndexed { idx, p ->
                if (idx % step == 0 || idx == points.lastIndex) {
                    Text(
                        text = p.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selectedIdx == idx) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
fun WeeklyFrequencyChart(
    points: List<WeeklyVolumePoint>,
    avgPerWeek: Double,
    modifier: Modifier = Modifier,
    height: Dp = 150.dp,
) {
    val semantic = MyonicTheme.semantic
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val barColor = semantic.chartAccent
    val avgLineColor = semantic.chartPrimary
    var selectedIdx by remember(points) { mutableStateOf<Int?>(null) }

    if (points.isEmpty()) {
        ChartEmptyPlaceholder("Нет данных по частоте", height, modifier)
        return
    }

    val yMax = max(4, points.maxOf { it.workoutsCount }).toFloat()
    val progress by animateFloatAsState(
        targetValue = 1f,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 260f),
        label = "freqBarAnim",
    )

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val active = selectedIdx?.let { points.getOrNull(it) }
            Text(
                text = if (active != null) "Неделя ${active.label}: ${active.workoutsCount} тр." else "Среднее",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "${Formatters.numberCompact(avgPerWeek)} / нед",
                style = MaterialTheme.typography.titleSmall,
                color = avgLineColor,
                fontWeight = FontWeight.Bold,
            )
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .pointerInput(points) {
                    detectTapGestures { offset ->
                        val slotWidth = size.width.toFloat() / points.size.coerceAtLeast(1)
                        val idx = (offset.x / slotWidth).toInt().coerceIn(0, points.lastIndex)
                        selectedIdx = if (selectedIdx == idx) null else idx
                    }
                },
        ) {
            val slot = size.width / points.size.coerceAtLeast(1)
            val barWidth = (slot * 0.56f).coerceIn(8f, 40f)
            val topPad = 12f
            val bottomPad = 6f
            val usableH = (size.height - topPad - bottomPad).coerceAtLeast(10f)

            points.forEachIndexed { idx, p ->
                val x = idx * slot + (slot - barWidth) / 2f
                val ratio = (p.workoutsCount / yMax).coerceIn(0f, 1f) * progress
                val h = if (p.workoutsCount == 0) 8f else max(12f, usableH * ratio)
                drawRoundRect(
                    color = (if (p.workoutsCount == 0) trackColor else barColor)
                        .copy(alpha = if (selectedIdx == null || selectedIdx == idx) 1f else 0.45f),
                    topLeft = Offset(x, size.height - bottomPad - h),
                    size = Size(barWidth, h),
                    cornerRadius = CornerRadius(10f, 10f),
                )
            }

            if (avgPerWeek > 0.0) {
                val avgY = size.height - bottomPad - (avgPerWeek.toFloat() / yMax).coerceIn(0f, 1f) * usableH
                drawLine(
                    color = avgLineColor,
                    start = Offset(0f, avgY),
                    end = Offset(size.width, avgY),
                    strokeWidth = 3f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f)),
                )
            }
        }
    }
}

@Composable
fun WeightTrendChart(
    points: List<WeightDataPoint>,
    modifier: Modifier = Modifier,
    height: Dp = 180.dp,
) {
    val semantic = MyonicTheme.semantic
    val lineColor = semantic.chartPrimary
    val dotFill = MaterialTheme.colorScheme.surfaceContainerLow
    val accentColor = semantic.chartAccent
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    var selectedIdx by remember(points) { mutableStateOf<Int?>(null) }

    if (points.isEmpty()) {
        ChartEmptyPlaceholder("Добавьте первый замер веса", height, modifier)
        return
    }

    val minVal = points.minOf { it.weightKg }
    val maxVal = points.maxOf { it.weightKg }
    val padRange = ((maxVal - minVal) * 0.18).coerceAtLeast(0.5)
    val lo = minVal - padRange
    val hi = maxVal + padRange

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val active = selectedIdx?.let { points.getOrNull(it) } ?: points.last()
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = DateTimeUtils.formatShortDate(active.date),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = Formatters.weight(active.weightKg),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = lineColor,
            )
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .pointerInput(points) {
                    detectTapGestures { offset ->
                        if (points.size == 1) {
                            selectedIdx = 0
                        } else {
                            val padX = 16f
                            val usableW = (size.width - padX * 2).coerceAtLeast(1f)
                            val frac = ((offset.x - padX) / usableW).coerceIn(0f, 1f)
                            val idx = (frac * points.lastIndex).roundToInt().coerceIn(0, points.lastIndex)
                            selectedIdx = if (selectedIdx == idx) null else idx
                        }
                    }
                },
        ) {
            val padX = 16f
            val padY = 18f
            val usableW = (size.width - padX * 2).coerceAtLeast(1f)
            val usableH = (size.height - padY * 2).coerceAtLeast(1f)

            // Horizontal reference lines
            drawLine(gridColor, Offset(padX, padY), Offset(size.width - padX, padY), strokeWidth = 1.5f)
            drawLine(gridColor, Offset(padX, size.height - padY), Offset(size.width - padX, size.height - padY), strokeWidth = 1.5f)

            val coords = points.mapIndexed { idx, p ->
                val x = if (points.size == 1) size.width / 2f else padX + usableW * idx.toFloat() / points.lastIndex.toFloat()
                val yNorm = ((p.weightKg - lo) / (hi - lo)).toFloat().coerceIn(0f, 1f)
                val y = size.height - padY - yNorm * usableH
                Offset(x, y)
            }

            if (coords.size > 1) {
                val linePath = Path().apply {
                    moveTo(coords.first().x, coords.first().y)
                    for (i in 1 until coords.size) {
                        val prev = coords[i - 1]
                        val curr = coords[i]
                        val midX = (prev.x + curr.x) / 2f
                        cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
                    }
                }
                val areaPath = Path().apply {
                    addPath(linePath)
                    lineTo(coords.last().x, size.height - padY)
                    lineTo(coords.first().x, size.height - padY)
                    close()
                }
                drawPath(
                    path = areaPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(accentColor.copy(alpha = 0.28f), accentColor.copy(alpha = 0.02f)),
                        startY = padY,
                        endY = size.height - padY,
                    ),
                )
                drawPath(
                    path = linePath,
                    color = lineColor,
                    style = Stroke(width = 6f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }

            coords.forEachIndexed { idx, c ->
                val isSelected = selectedIdx == idx || (selectedIdx == null && idx == coords.lastIndex)
                if (isSelected) {
                    drawCircle(color = accentColor.copy(alpha = 0.25f), radius = 16f, center = c)
                }
                drawCircle(color = if (isSelected) accentColor else lineColor, radius = if (isSelected) 9f else 6f, center = c)
                drawCircle(color = dotFill, radius = if (isSelected) 4f else 3f, center = c)
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                text = "Мин: ${Formatters.weight(minVal)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "Макс: ${Formatters.weight(maxVal)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun SparklineChart(
    values: List<Double>,
    modifier: Modifier = Modifier,
    lineColor: Color = MyonicTheme.semantic.chartAccent,
    height: Dp = 44.dp,
) {
    if (values.size < 2) {
        Box(modifier = modifier.height(height))
        return
    }
    val minV = values.minOrNull() ?: 0.0
    val maxV = values.maxOrNull() ?: 1.0
    val span = (maxV - minV).takeIf { it > 0.001 } ?: 1.0

    Canvas(modifier = modifier.fillMaxWidth().height(height)) {
        val pad = 6f
        val usableW = (size.width - pad * 2).coerceAtLeast(1f)
        val usableH = (size.height - pad * 2).coerceAtLeast(1f)
        val path = Path()
        values.forEachIndexed { i, v ->
            val x = pad + usableW * i / values.lastIndex
            val y = size.height - pad - ((v - minV) / span).toFloat() * usableH
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(
            path = path,
            color = lineColor,
            style = Stroke(width = 5f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        val lastX = pad + usableW
        val lastY = size.height - pad - ((values.last() - minV) / span).toFloat() * usableH
        drawCircle(color = lineColor, radius = 6f, center = Offset(lastX, lastY))
    }
}

@Composable
private fun ChartEmptyPlaceholder(text: String, height: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
