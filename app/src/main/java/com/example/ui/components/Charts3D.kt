package com.example.ui.components

import android.graphics.Paint
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.BpRecord
import com.example.data.HealthAnalytics
import com.example.ui.theme.ClinicalBlue
import com.example.ui.theme.ClinicalGreen
import com.example.ui.theme.ClinicalRed
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalClinicalColors
import kotlin.math.max

data class ChartPoint(val label: String, val value: Double)

private fun buildSmoothPath(points: List<Offset>): Path {
    val path = Path()
    if (points.isEmpty()) return path
    path.moveTo(points.first().x, points.first().y)
    for (i in 1 until points.size) {
        val prev = points[i - 1]
        val curr = points[i]
        val ctrlX = (prev.x + curr.x) / 2f
        path.cubicTo(ctrlX, prev.y, ctrlX, curr.y, curr.x, curr.y)
    }
    return path
}

private fun DrawScope.drawGlossySeries(
    points: List<Offset>,
    color: Color,
    bottomY: Float,
    fillGradient: Boolean = true,
) {
    if (points.isEmpty()) return
    val linePath = buildSmoothPath(points)
    if (points.size >= 2 && fillGradient) {
        val fillPath = Path().apply {
            addPath(linePath)
            lineTo(points.last().x, bottomY)
            lineTo(points.first().x, bottomY)
            close()
        }
        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(color.copy(alpha = 0.24f), Color.Transparent),
                startY = points.minOf { it.y },
                endY = bottomY,
            ),
        )
    }
    if (points.size >= 2) {
        // Soft drop glow underneath curve
        drawPath(
            path = linePath,
            color = color.copy(alpha = 0.28f),
            style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round),
        )
        drawPath(
            path = linePath,
            color = color,
            style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round),
        )
    }
    // 3D sphere dots with white specular center
    val showAll = points.size <= 18
    points.forEachIndexed { idx, p ->
        if (showAll || idx == 0 || idx == points.lastIndex || idx % 3 == 0) {
            drawCircle(color = color.copy(alpha = 0.25f), radius = 6.5.dp.toPx(), center = p)
            drawCircle(color = color, radius = 3.8.dp.toPx(), center = p)
            drawCircle(color = Color.White, radius = 1.6.dp.toPx(), center = Offset(p.x - 0.7f, p.y - 0.7f))
        }
    }
}

@Composable
fun BpChart3D(
    records: List<BpRecord>,
    modifier: Modifier = Modifier,
    height: Dp = 210.dp,
) {
    val c = LocalClinicalColors.current
    val recent = remember(records) { records.sortedBy { it.date + it.timeLabel }.takeLast(30) }
    val progress = remember(recent.size) { Animatable(0f) }
    LaunchedEffect(recent.size) {
        progress.snapTo(0f)
        progress.animateTo(1f, tween(durationMillis = 650, easing = FastOutSlowInEasing))
    }

    if (recent.isEmpty()) {
        Text(
            "Chưa có dữ liệu huyết áp để vẽ biểu đồ.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }

    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant.toArgb()
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LegendDot("Tâm thu", ClinicalRed)
            LegendDot("Tâm trương", ClinicalBlue)
            LegendDot("Nhịp tim", ClinicalGreen)
        }
        Spacer(Modifier.height(10.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
        ) {
            val leftPad = 36.dp.toPx()
            val rightPad = 10.dp.toPx()
            val topPad = 12.dp.toPx()
            val bottomPad = 24.dp.toPx()
            val chartW = size.width - leftPad - rightPad
            val chartH = size.height - topPad - bottomPad
            val bottomY = topPad + chartH

            val allVals = buildList {
                recent.forEach {
                    add(it.systolic.toDouble())
                    add(it.diastolic.toDouble())
                    it.pulse?.let { p -> add(p.toDouble()) }
                }
                add(135.0)
                add(80.0)
            }
            val rawMin = allVals.minOrNull() ?: 50.0
            val rawMax = allVals.maxOrNull() ?: 160.0
            val minV = max(35.0, rawMin - 8.0)
            val maxV = rawMax + 8.0
            val range = max(1.0, maxV - minV)

            fun yFor(v: Double) = topPad + chartH - ((v - minV) / range * chartH).toFloat()
            fun xFor(i: Int) = if (recent.size == 1) leftPad + chartW / 2f else leftPad + i * chartW / (recent.size - 1)

            val textPaint = Paint().apply {
                isAntiAlias = true
                color = labelColor
                textSize = 10.dp.toPx()
            }

            // Grid lines + Y labels
            val gridSteps = listOf(135.0, 120.0, 85.0, 60.0).filter { it in minV..maxV }
            val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
            gridSteps.forEach { g ->
                val y = yFor(g)
                val lineCol = when (g) {
                    135.0 -> ClinicalRed.copy(alpha = 0.35f)
                    120.0 -> ClinicalGreen.copy(alpha = 0.30f)
                    else -> (if (c.isDark) Color.White else Color.Black).copy(alpha = 0.12f)
                }
                drawLine(lineCol, Offset(leftPad, y), Offset(size.width - rightPad, y), strokeWidth = 1.dp.toPx(), pathEffect = dash)
                drawContext.canvas.nativeCanvas.drawText("${g.toInt()}", 2.dp.toPx(), y + 3.5.dp.toPx(), textPaint)
            }

            // Curves clipped by animation progress
            clipRect(right = leftPad + chartW * progress.value + 10.dp.toPx()) {
                val sysPts = recent.mapIndexed { i, r -> Offset(xFor(i), yFor(r.systolic.toDouble())) }
                val diaPts = recent.mapIndexed { i, r -> Offset(xFor(i), yFor(r.diastolic.toDouble())) }
                val pulsePts = recent.mapIndexedNotNull { i, r ->
                    r.pulse?.let { Offset(xFor(i), yFor(it.toDouble())) }
                }
                drawGlossySeries(pulsePts, ClinicalGreen, bottomY, fillGradient = false)
                drawGlossySeries(diaPts, ClinicalBlue, bottomY, fillGradient = true)
                drawGlossySeries(sysPts, ClinicalRed, bottomY, fillGradient = true)
            }

            // X start / end dates
            val startTxt = HealthAnalytics.formatShortVnDate(recent.first().date)
            val endTxt = HealthAnalytics.formatShortVnDate(recent.last().date)
            drawContext.canvas.nativeCanvas.drawText(startTxt, leftPad, size.height - 4.dp.toPx(), textPaint)
            val endW = textPaint.measureText(endTxt)
            drawContext.canvas.nativeCanvas.drawText(endTxt, size.width - rightPad - endW, size.height - 4.dp.toPx(), textPaint)
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.width(5.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun MetricTrendChart3D(
    points: List<ChartPoint>,
    lineColor: Color = MaterialTheme.colorScheme.primary,
    height: Dp = 135.dp,
    modifier: Modifier = Modifier,
) {
    if (points.isEmpty()) return
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant.toArgb()
    val anim = remember(points.size) { Animatable(0f) }
    LaunchedEffect(points.size) {
        anim.snapTo(0f)
        anim.animateTo(1f, tween(550, easing = FastOutSlowInEasing))
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
        val leftPad = 38.dp.toPx()
        val rightPad = 10.dp.toPx()
        val topPad = 12.dp.toPx()
        val bottomPad = 22.dp.toPx()
        val chartW = size.width - leftPad - rightPad
        val chartH = size.height - topPad - bottomPad
        val bottomY = topPad + chartH

        val lo = points.minOf { it.value }
        val hi = points.maxOf { it.value }
        val pad = max(0.5, (hi - lo) * 0.16)
        val minV = lo - pad
        val maxV = hi + pad
        val range = max(0.1, maxV - minV)

        val textPaint = Paint().apply {
            isAntiAlias = true
            color = labelColor
            textSize = 10.dp.toPx()
        }
        val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
        drawLine(Color.Gray.copy(alpha = 0.22f), Offset(leftPad, topPad), Offset(size.width - rightPad, topPad), 1.dp.toPx(), pathEffect = dash)
        drawLine(Color.Gray.copy(alpha = 0.22f), Offset(leftPad, bottomY), Offset(size.width - rightPad, bottomY), 1.dp.toPx(), pathEffect = dash)
        drawContext.canvas.nativeCanvas.drawText(HealthAnalytics.formatDecimal(hi), 2.dp.toPx(), topPad + 4.dp.toPx(), textPaint)
        drawContext.canvas.nativeCanvas.drawText(HealthAnalytics.formatDecimal(lo), 2.dp.toPx(), bottomY + 3.dp.toPx(), textPaint)

        clipRect(right = leftPad + chartW * anim.value + 10.dp.toPx()) {
            val offsets = points.mapIndexed { i, pt ->
                val x = if (points.size == 1) leftPad + chartW / 2f else leftPad + i * chartW / (points.size - 1)
                val y = topPad + chartH - ((pt.value - minV) / range * chartH).toFloat()
                Offset(x, y)
            }
            drawGlossySeries(offsets, lineColor, bottomY, fillGradient = true)
        }

        val firstLbl = points.first().label
        val lastLbl = points.last().label
        drawContext.canvas.nativeCanvas.drawText(firstLbl, leftPad, size.height - 3.dp.toPx(), textPaint)
        if (points.size > 1) {
            val w = textPaint.measureText(lastLbl)
            drawContext.canvas.nativeCanvas.drawText(lastLbl, size.width - rightPad - w, size.height - 3.dp.toPx(), textPaint)
        }
    }
}

@Composable
fun CostDonutChart3D(
    bhyt: Long,
    selfPay: Long,
    modifier: Modifier = Modifier,
    size: Dp = 148.dp,
) {
    val total = (bhyt + selfPay).coerceAtLeast(0L)
    val c = LocalClinicalColors.current
    val anim = remember(total, bhyt, selfPay) { Animatable(0f) }
    LaunchedEffect(total, bhyt, selfPay) {
        anim.snapTo(0f)
        anim.animateTo(1f, tween(700, easing = FastOutSlowInEasing))
    }

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val stroke = 20.dp.toPx()
            val inset = stroke / 2f + 4.dp.toPx()
            val arcSize = Size(this.size.width - inset * 2, this.size.height - inset * 2)
            val topLeft = Offset(inset, inset)

            // Base track with subtle shadow
            drawArc(
                color = (if (c.isDark) Color.White else Color.Black).copy(alpha = 0.08f),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
            if (total > 0L) {
                val slices = listOf(
                    bhyt to ClinicalGreen,
                    selfPay to ClinicalRed,
                ).filter { it.first > 0L }
                var start = -90f
                val gap = if (slices.size > 1) 4f else 0f
                slices.forEach { (amt, col) ->
                    val sweep = ((amt.toFloat() / total.toFloat()) * 360f * anim.value - gap).coerceAtLeast(1f)
                    drawArc(
                        color = col.copy(alpha = 0.25f),
                        startAngle = start,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = Offset(topLeft.x, topLeft.y + 3.dp.toPx()),
                        size = arcSize,
                        style = Stroke(width = stroke, cap = StrokeCap.Round),
                    )
                    drawArc(
                        color = col,
                        startAngle = start,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = stroke, cap = StrokeCap.Round),
                    )
                    start += (amt.toFloat() / total.toFloat()) * 360f * anim.value
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "Tổng KCB",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val shortMoney = if (total >= 1_000_000L) {
                "${HealthAnalytics.formatDecimal(total / 1_000_000.0, 2)} tr"
            } else "${total / 1000}k"
            Text(
                text = if (total == 0L) "0 đ" else shortMoney,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold,
                ),
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}
