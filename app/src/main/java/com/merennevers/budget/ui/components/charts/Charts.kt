package com.merennevers.budget.ui.components.charts

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
fun RingProgress(
    progress: Float,
    color: Color,
    modifier: Modifier = Modifier,
    strokeWidth: Float = 12f,
    label: String = "",
) {
    val animated by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 600),
        label = "ring",
    )
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            drawArc(
                color = color.copy(alpha = 0.15f),
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                style = stroke,
                size = Size(size.width, size.height),
            )
            drawArc(
                color = color,
                startAngle = -90f,
                sweepAngle = 360f * animated,
                useCenter = false,
                style = stroke,
                size = Size(size.width, size.height),
            )
        }
        if (label.isNotEmpty()) {
            Text(text = label, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
        }
    }
}

@Composable
fun ComparisonBars(
    data: List<Triple<String, Float, Float>>,
    colorA: Color,
    colorB: Color,
    modifier: Modifier = Modifier,
    height: Int = 180,
) {
    val max = (data.flatMap { listOf(it.second, it.third) }.maxOrNull() ?: 1f).coerceAtLeast(1f)
    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(modifier = Modifier
            .fillMaxWidth()
            .height(height.dp)) {
            val groupWidth = size.width / data.size.coerceAtLeast(1)
            val barWidth = groupWidth * 0.3f
            data.forEachIndexed { index, (_, a, b) ->
                val centerX = groupWidth * (index + 0.5f)
                val hA = (a / max) * size.height * 0.9f
                val hB = (b / max) * size.height * 0.9f
                drawRect(
                    color = colorA,
                    topLeft = Offset(centerX - barWidth - 2f, size.height - hA),
                    size = Size(barWidth, hA),
                )
                drawRect(
                    color = colorB,
                    topLeft = Offset(centerX + 2f, size.height - hB),
                    size = Size(barWidth, hB),
                )
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            data.forEach { (label, _, _) ->
                Text(
                    text = label.take(8),
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
fun TrendLine(
    points: List<Float>,
    color: Color,
    modifier: Modifier = Modifier,
    height: Int = 160,
    fill: Boolean = true,
) {
    if (points.isEmpty()) return
    val progress by animateFloatAsState(targetValue = 1f, animationSpec = tween(600), label = "lineProgress")
    val animatedPoints = points.map { it * progress }
    val max = (animatedPoints.maxOrNull() ?: 1f).coerceAtLeast(1f)
    val min = (animatedPoints.minOrNull() ?: 0f)
    val range = (max - min).coerceAtLeast(1f)
    Canvas(modifier = modifier
        .fillMaxWidth()
        .height(height.dp)) {
        val stepX = if (animatedPoints.size > 1) size.width / (animatedPoints.size - 1) else size.width
        val offsets = animatedPoints.mapIndexed { i, v ->
            Offset(i * stepX, size.height - ((v - min) / range) * size.height * 0.9f - size.height * 0.05f)
        }
        if (fill && offsets.size > 1) {
            val path = Path().apply {
                moveTo(offsets.first().x, size.height)
                offsets.forEach { lineTo(it.x, it.y) }
                lineTo(offsets.last().x, size.height)
                close()
            }
            drawPath(path, color.copy(alpha = 0.12f))
        }
        if (offsets.size > 1) {
            val line = Path().apply {
                moveTo(offsets.first().x, offsets.first().y)
                offsets.forEach { lineTo(it.x, it.y) }
            }
            drawPath(line, color, style = Stroke(width = 4f, cap = StrokeCap.Round))
        }
        offsets.forEach { drawCircle(color, radius = 5f, center = it) }
    }
}

@Composable
fun Waterfall(
    steps: List<Pair<String, Float>>,
    colors: List<Color>,
    modifier: Modifier = Modifier,
    height: Int = 180,
) {
    if (steps.isEmpty()) return
    var cumulative = 0f
    val maxAbs = steps.maxOf { kotlin.math.abs(it.second) }.coerceAtLeast(1f)
    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(modifier = Modifier
            .fillMaxWidth()
            .height(height.dp)) {
            val groupWidth = size.width / steps.size
            val barWidth = groupWidth * 0.55f
            steps.forEachIndexed { index, (label, value) ->
                val centerX = groupWidth * (index + 0.5f)
                val h = (kotlin.math.abs(value) / maxAbs) * size.height * 0.45f
                val top = if (value >= 0) size.height * 0.5f - h else size.height * 0.5f
                drawRect(
                    color = colors[index % colors.size],
                    topLeft = Offset(centerX - barWidth / 2, top),
                    size = Size(barWidth, h.coerceAtLeast(2f)),
                )
                cumulative += value
            }
            drawLine(
                color = Color.Gray.copy(alpha = 0.4f),
                start = Offset(0f, size.height * 0.5f),
                end = Offset(size.width, size.height * 0.5f),
                strokeWidth = 2f,
            )
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            steps.forEach { (label, _) ->
                Text(
                    text = label.take(8),
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DonutChart(
    data: List<Pair<String, Float>>,
    colors: List<Color>,
    modifier: Modifier = Modifier,
    size: Int = 160,
) {
    val total = data.sumOf { it.second.toDouble() }.toFloat()
    Column(modifier = modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(modifier = Modifier.size(size.dp)) {
            if (total > 0f) {
                var startAngle = -90f
                data.forEachIndexed { index, (_, value) ->
                    val sweep = (value / total * 360f).coerceAtLeast(0f)
                    val gap = if (data.size > 1) 1.5f else 0f
                    drawArc(
                        color = colors[index % colors.size],
                        startAngle = startAngle + gap / 2f,
                        sweepAngle = (sweep - gap).coerceAtLeast(0f),
                        useCenter = true,
                    )
                    startAngle += sweep
                }
            } else {
                drawArc(
                    color = Color.Gray.copy(alpha = 0.2f),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = true,
                )
            }
        }
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            data.forEachIndexed { index, (label, value) ->
                val pct = if (total > 0f) value / total * 100f else 0f
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .background(colors[index % colors.size], CircleShape)
                    )
                    Text(
                        text = "$label ${String.format(java.util.Locale.FRANCE, "%.0f", pct)} %",
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StackedBars(
    series: Map<String, List<Float>>,
    colors: List<Color>,
    labels: List<String>,
    modifier: Modifier = Modifier,
    height: Int = 200,
) {
    val keys = series.keys.toList()
    val count = labels.size.coerceAtLeast(1)
    if (keys.isEmpty()) return
    val totals = List(count) { i -> keys.sumOf { (series[it]?.getOrNull(i) ?: 0f).toDouble() }.toFloat() }
    val max = totals.maxOrNull()?.coerceAtLeast(1f) ?: 1f
    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(modifier = Modifier
            .fillMaxWidth()
            .height(height.dp)
            .padding(vertical = 4.dp)) {
            val groupWidth = size.width / count
            val barWidth = groupWidth * 0.62f
            for (i in 0 until count) {
                var y = size.height
                keys.forEachIndexed { seriesIndex, key ->
                    val v = series[key]?.getOrNull(i) ?: 0f
                    val h = (v / max) * size.height * 0.95f
                    if (h <= 0f) return@forEachIndexed
                    y -= h
                    drawRect(
                        color = colors[seriesIndex % colors.size],
                        topLeft = Offset(i * groupWidth + (groupWidth - barWidth) / 2f, y),
                        size = Size(barWidth, h),
                    )
                }
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            labels.forEach { label ->
                Text(
                    text = label.take(4),
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
            }
        }
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            keys.forEachIndexed { seriesIndex, key ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .background(colors[seriesIndex % colors.size], CircleShape)
                    )
                    Text(
                        text = key,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
            }
        }
    }
}
