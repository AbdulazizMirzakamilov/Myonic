package com.myonic.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.myonic.app.R
import com.myonic.app.core.format.Formatters
import com.myonic.app.core.time.DateTimeUtils
import com.myonic.app.domain.model.WeeklyVolumePoint
import com.myonic.app.domain.model.WeightDataPoint
import com.myonic.app.ui.theme.MyonicTheme
import kotlin.math.abs
import kotlin.math.max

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
        ChartEmptyPlaceholder(stringResource(R.string.wk_chart_volume_empty), height, modifier)
        return
    }

    val maxVol = max(1.0, points.maxOf { it.volumeKg })
    val peakIdx = points.indices.maxByOrNull { points[it].volumeKg } ?: -1
    val progress = remember(points) { Animatable(0f) }
    LaunchedEffect(points) {
        progress.snapTo(0f)
        progress.animateTo(1f, spring(dampingRatio = 0.86f, stiffness = 240f))
    }

    val summaryDesc = stringResource(R.string.wk_chart_volume_desc, Formatters.volume(points[peakIdx].volumeKg))

    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = summaryDesc },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val activePoint = selectedIdx?.let { points.getOrNull(it) } ?: points.getOrNull(peakIdx)
        if (activePoint != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (selectedIdx != null) {
                        stringResource(R.string.wk_chart_week_label, activePoint.label)
                    } else {
                        stringResource(R.string.wk_chart_peak_label, activePoint.label)
                    },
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
            val minBar = 4.dp.toPx()
            val maxBar = 28.dp.toPx()
            val barWidth = (slot * 0.56f).coerceIn(minBar, maxBar)
            val topPad = 6.dp.toPx()
            val bottomPad = 3.dp.toPx()
            val corner = 6.dp.toPx()
            val emptyH = 4.dp.toPx()
            val minFilledH = 6.dp.toPx()
            val usableH = (size.height - topPad - bottomPad).coerceAtLeast(8.dp.toPx())
            val pVal = progress.value

            points.forEachIndexed { idx, p ->
                val x = idx * slot + (slot - barWidth) / 2f
                val ratio = (p.volumeKg / maxVol).toFloat().coerceIn(0f, 1f) * pVal
                val h = if (p.volumeKg <= 0.0) emptyH else max(minFilledH, usableH * ratio)
                val color = when {
                    p.volumeKg <= 0.0 -> trackColor
                    selectedIdx == idx || idx == peakIdx -> accentColor
                    else -> primaryColor
                }.copy(alpha = if (selectedIdx == null || selectedIdx == idx) 1f else 0.45f)

                drawRoundRect(
                    color = color,
                    topLeft = Offset(x, size.height - bottomPad - h),
                    size = Size(barWidth, h),
                    cornerRadius = CornerRadius(corner, corner),
                )
            }
        }

        WeekAxisLabels(points = points, selectedIdx = selectedIdx)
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
        ChartEmptyPlaceholder(stringResource(R.string.wk_chart_freq_empty), height, modifier)
        return
    }

    val yMax = max(4, points.maxOf { it.workoutsCount }).toFloat()
    val progress = remember(points) { Animatable(0f) }
    LaunchedEffect(points) {
        progress.snapTo(0f)
        progress.animateTo(1f, spring(dampingRatio = 0.86f, stiffness = 240f))
    }

    val freqDesc = stringResource(R.string.wk_chart_freq_desc, Formatters.numberCompact(avgPerWeek))

    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = freqDesc
            },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val active = selectedIdx?.let { points.getOrNull(it) }
            Text(
                text = if (active != null) {
                    stringResource(R.string.wk_chart_freq_week, active.label, active.workoutsCount)
                } else {
                    stringResource(R.string.wk_chart_freq_avg)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(R.string.wk_chart_freq_per_week, Formatters.numberCompact(avgPerWeek)),
                style = MaterialTheme.typography.titleSmall,
                color = avgLineColor,
                fontWeight = FontWeight.Bold,
            )
        }

        val avgDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(18f, 12f)) }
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
            val barWidth = (slot * 0.56f).coerceIn(4.dp.toPx(), 24.dp.toPx())
            val topPad = 6.dp.toPx()
            val bottomPad = 3.dp.toPx()
            val corner = 5.dp.toPx()
            val emptyH = 4.dp.toPx()
            val minFilledH = 6.dp.toPx()
            val usableH = (size.height - topPad - bottomPad).coerceAtLeast(8.dp.toPx())
            val pVal = progress.value

            points.forEachIndexed { idx, p ->
                val x = idx * slot + (slot - barWidth) / 2f
                val ratio = (p.workoutsCount / yMax).coerceIn(0f, 1f) * pVal
                val h = if (p.workoutsCount == 0) emptyH else max(minFilledH, usableH * ratio)
                drawRoundRect(
                    color = (if (p.workoutsCount == 0) trackColor else barColor)
                        .copy(alpha = if (selectedIdx == null || selectedIdx == idx) 1f else 0.45f),
                    topLeft = Offset(x, size.height - bottomPad - h),
                    size = Size(barWidth, h),
                    cornerRadius = CornerRadius(corner, corner),
                )
            }

            if (avgPerWeek > 0.0) {
                val avgY = size.height - bottomPad - (avgPerWeek.toFloat() / yMax).coerceIn(0f, 1f) * usableH
                drawLine(
                    color = avgLineColor,
                    start = Offset(0f, avgY),
                    end = Offset(size.width, avgY),
                    strokeWidth = 1.5.dp.toPx(),
                    pathEffect = avgDashEffect,
                )
            }
        }

        WeekAxisLabels(points = points, selectedIdx = selectedIdx)
    }
}

@Composable
private fun WeekAxisLabels(
    points: List<WeeklyVolumePoint>,
    selectedIdx: Int?,
) {
    val step = when {
        points.size <= 6 -> 1
        points.size <= 10 -> 2
        else -> 3
    }
    Row(modifier = Modifier.fillMaxWidth()) {
        points.forEachIndexed { idx, p ->
            val showLabel = idx % step == 0 || idx == points.lastIndex || selectedIdx == idx
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                if (showLabel) {
                    Text(
                        text = p.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selectedIdx == idx) MaterialTheme.colorScheme.onSurface
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Clip,
                    )
                }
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
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
    var selectedIdx by remember(points) { mutableStateOf<Int?>(null) }

    if (points.isEmpty()) {
        ChartEmptyPlaceholder(stringResource(R.string.wk_chart_weight_empty), height, modifier)
        return
    }

    val minVal = points.minOf { it.weightKg }
    val maxVal = points.maxOf { it.weightKg }
    val padRange = ((maxVal - minVal) * 0.18).coerceAtLeast(0.5)
    val lo = minVal - padRange
    val hi = maxVal + padRange

    val minDay = points.first().date.toEpochDay()
    val maxDay = points.last().date.toEpochDay()
    val daySpan = (maxDay - minDay).coerceAtLeast(1L)

    fun xFraction(idx: Int): Float {
        if (points.size == 1) return 0.5f
        return if (maxDay > minDay) {
            ((points[idx].date.toEpochDay() - minDay).toFloat() / daySpan.toFloat()).coerceIn(0f, 1f)
        } else {
            idx.toFloat() / points.lastIndex.toFloat()
        }
    }

    val progress = remember(points) { Animatable(0f) }
    LaunchedEffect(points) {
        progress.snapTo(0f)
        progress.animateTo(1f, spring(dampingRatio = 0.88f, stiffness = 220f))
    }

    val weightDesc = stringResource(
        R.string.wk_chart_weight_desc,
        Formatters.weight(minVal),
        Formatters.weight(maxVal),
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = weightDesc
            },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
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

        val linePath = remember(points) { Path() }
        val areaPath = remember(points) { Path() }
        val areaColors = remember(accentColor) {
            listOf(accentColor.copy(alpha = 0.25f), accentColor.copy(alpha = 0.02f))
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
                            val padX = 10.dp.toPx()
                            val usableW = (size.width - padX * 2).coerceAtLeast(1f)
                            val frac = ((offset.x - padX) / usableW).coerceIn(0f, 1f)
                            val nearest = points.indices.minByOrNull { abs(xFraction(it) - frac) } ?: 0
                            selectedIdx = if (selectedIdx == nearest) null else nearest
                        }
                    }
                },
        ) {
            val padX = 10.dp.toPx()
            val padY = 12.dp.toPx()
            val gridStroke = 1.dp.toPx()
            val lineStroke = 2.5.dp.toPx()
            val haloRadius = 8.dp.toPx()
            val dotRadius = 3.5.dp.toPx()
            val selectedDotRadius = 5.dp.toPx()
            val innerDotRadius = 1.75.dp.toPx()
            val selectedInnerRadius = 2.25.dp.toPx()
            val usableW = (size.width - padX * 2).coerceAtLeast(1f)
            val usableH = (size.height - padY * 2).coerceAtLeast(1f)
            val pVal = progress.value

            drawLine(gridColor, Offset(padX, padY), Offset(size.width - padX, padY), strokeWidth = gridStroke)
            drawLine(
                gridColor,
                Offset(padX, size.height - padY),
                Offset(size.width - padX, size.height - padY),
                strokeWidth = gridStroke,
            )

            val coords = points.mapIndexed { idx, p ->
                val x = if (points.size == 1) size.width / 2f else padX + usableW * xFraction(idx)
                val yNorm = ((p.weightKg - lo) / (hi - lo)).toFloat().coerceIn(0f, 1f)
                val baseY = size.height - padY
                val targetY = baseY - yNorm * usableH
                val y = baseY - (baseY - targetY) * pVal
                Offset(x, y)
            }

            if (coords.size > 1) {
                linePath.reset()
                linePath.moveTo(coords.first().x, coords.first().y)
                for (i in 1 until coords.size) {
                    val prev = coords[i - 1]
                    val curr = coords[i]
                    val midX = (prev.x + curr.x) / 2f
                    linePath.cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
                }
                areaPath.reset()
                areaPath.addPath(linePath)
                areaPath.lineTo(coords.last().x, size.height - padY)
                areaPath.lineTo(coords.first().x, size.height - padY)
                areaPath.close()
                drawPath(
                    path = areaPath,
                    brush = Brush.verticalGradient(
                        colors = areaColors,
                        startY = padY,
                        endY = size.height - padY,
                    ),
                )
                drawPath(
                    path = linePath,
                    color = lineColor,
                    style = Stroke(width = lineStroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }

            coords.forEachIndexed { idx, c ->
                val isSelected = selectedIdx == idx || (selectedIdx == null && idx == coords.lastIndex)
                if (isSelected) {
                    drawCircle(color = accentColor.copy(alpha = 0.25f), radius = haloRadius, center = c)
                }
                drawCircle(
                    color = if (isSelected) accentColor else lineColor,
                    radius = if (isSelected) selectedDotRadius else dotRadius,
                    center = c,
                )
                drawCircle(
                    color = dotFill,
                    radius = if (isSelected) selectedInnerRadius else innerDotRadius,
                    center = c,
                )
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                text = stringResource(R.string.wk_chart_min, Formatters.weight(minVal)),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(R.string.wk_chart_max, Formatters.weight(maxVal)),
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
        val pad = 4.dp.toPx()
        val stroke = 2.dp.toPx()
        val endRadius = 3.dp.toPx()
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
            style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        val lastX = pad + usableW
        val lastY = size.height - pad - ((values.last() - minV) / span).toFloat() * usableH
        drawCircle(color = lineColor, radius = endRadius, center = Offset(lastX, lastY))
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
