package com.sneakyzippy.powerlab.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.sneakyzippy.powerlab.core.model.ChargeTelemetrySample
import com.sneakyzippy.powerlab.ui.theme.AccentBlue
import com.sneakyzippy.powerlab.ui.theme.CulpritAmber
import com.sneakyzippy.powerlab.ui.theme.DarkSurfaceVariant
import com.sneakyzippy.powerlab.ui.theme.GreenPrimary
import com.sneakyzippy.powerlab.ui.theme.TextPrimary

internal fun ChargeCurveModel.xFor(timestampMs: Long, width: Float): Float {
    val span = (domainEndMs - domainStartMs).coerceAtLeast(1L)
    return ((timestampMs - domainStartMs).toFloat() / span) * width
}

private fun ChargeCurveModel.yWatt(s: ChargeTelemetrySample, h: Float): Float =
    h - (s.wattage / scale.maxWattage).coerceIn(0f, 1f) * h

private fun ChargeCurveModel.yTemp(s: ChargeTelemetrySample, h: Float): Float {
    val range = (scale.maxTemp - scale.minTemp).coerceAtLeast(1f)
    return h - ((s.tempCelsius - scale.minTemp) / range).coerceIn(0f, 1f) * h
}

private fun ChargeCurveModel.yLevel(s: ChargeTelemetrySample, h: Float): Float {
    val range = (scale.maxLevel - scale.minLevel).coerceAtLeast(1)
    return h - ((s.batteryLevel - scale.minLevel).toFloat() / range).coerceIn(0f, 1f) * h
}

internal fun DrawScope.drawGrid(w: Float, h: Float, steps: Int = 3) {
    for (i in 0..steps) {
        val y = h * (i.toFloat() / steps)
        drawLine(
            color = DarkSurfaceVariant.copy(alpha = 0.6f),
            start = Offset(0f, y),
            end = Offset(w, y),
            strokeWidth = 1.dp.toPx()
        )
    }
}

internal fun DrawScope.drawGaps(model: ChargeCurveModel, w: Float, h: Float) {
    model.gaps.forEach { gap ->
        val x0 = model.xFor(gap.startMs, w)
        val x1 = model.xFor(gap.endMs, w)
        drawRect(
            color = DarkSurfaceVariant.copy(alpha = 0.35f),
            topLeft = Offset(x0, 0f),
            size = Size((x1 - x0).coerceAtLeast(0f), h)
        )
    }
}

/** Dashed battery-level bridge across recording gaps, so the level trend stays readable. */
internal fun DrawScope.drawBatteryBridges(model: ChargeCurveModel, w: Float, h: Float) {
    for (i in 1 until model.segments.size) {
        val from = model.segments[i - 1].last()
        val to = model.segments[i].first()
        drawLine(
            color = AccentBlue.copy(alpha = 0.5f),
            start = Offset(model.xFor(from.timestampMs, w), model.yLevel(from, h)),
            end = Offset(model.xFor(to.timestampMs, w), model.yLevel(to, h)),
            strokeWidth = 2.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
        )
    }
}

internal fun DrawScope.drawSeriesSegment(
    model: ChargeCurveModel,
    segment: List<ChargeTelemetrySample>,
    w: Float,
    h: Float
) {
    if (segment.size < 2) {
        segment.forEach { drawSinglePoint(model, it, w, h) }
        return
    }
    val power = Path()
    val temp = Path()
    val level = Path()
    segment.forEachIndexed { i, s ->
        val x = model.xFor(s.timestampMs, w)
        if (i == 0) {
            power.moveTo(x, model.yWatt(s, h))
            temp.moveTo(x, model.yTemp(s, h))
            level.moveTo(x, model.yLevel(s, h))
        } else {
            power.lineTo(x, model.yWatt(s, h))
            temp.lineTo(x, model.yTemp(s, h))
            level.lineTo(x, model.yLevel(s, h))
        }
    }
    drawPowerFill(model, segment, power, w, h)
    drawPath(power, GreenPrimary, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
    drawPath(temp, CulpritAmber, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
    drawPath(level, AccentBlue, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
}

private fun DrawScope.drawPowerFill(
    model: ChargeCurveModel,
    segment: List<ChargeTelemetrySample>,
    powerLine: Path,
    w: Float,
    h: Float
) {
    val fill = Path().apply {
        addPath(powerLine)
        lineTo(model.xFor(segment.last().timestampMs, w), h)
        lineTo(model.xFor(segment.first().timestampMs, w), h)
        close()
    }
    drawPath(fill, Brush.verticalGradient(listOf(GreenPrimary.copy(alpha = 0.25f), Color.Transparent)))
}

private fun DrawScope.drawSinglePoint(model: ChargeCurveModel, s: ChargeTelemetrySample, w: Float, h: Float) {
    val x = model.xFor(s.timestampMs, w)
    drawCircle(GreenPrimary, 2.dp.toPx(), Offset(x, model.yWatt(s, h)))
    drawCircle(CulpritAmber, 2.dp.toPx(), Offset(x, model.yTemp(s, h)))
    drawCircle(AccentBlue, 2.dp.toPx(), Offset(x, model.yLevel(s, h)))
}

internal fun DrawScope.drawSelection(model: ChargeCurveModel, s: ChargeTelemetrySample, w: Float, h: Float) {
    val x = model.xFor(s.timestampMs, w)
    drawLine(TextPrimary.copy(alpha = 0.5f), Offset(x, 0f), Offset(x, h), strokeWidth = 1.dp.toPx())
    drawCircle(GreenPrimary, 5.dp.toPx(), Offset(x, model.yWatt(s, h)))
    drawCircle(AccentBlue, 4.dp.toPx(), Offset(x, model.yLevel(s, h)))
}
