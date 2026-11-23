package com.sneakyzippy.powerlab.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sneakyzippy.powerlab.core.model.ChargeTelemetrySample
import com.sneakyzippy.powerlab.core.model.ChargeTestSession
import com.sneakyzippy.powerlab.ui.theme.DarkSurface
import com.sneakyzippy.powerlab.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

@Composable
fun ChargeCurveChart(
    samples: List<ChargeTelemetrySample>,
    session: ChargeTestSession? = null,
    modifier: Modifier = Modifier
) {
    val model = remember(samples, session) { ChargeCurveDataHelper.buildModel(samples, session) }
    if (model == null) {
        EmptyChargeCurveCard(modifier)
        return
    }

    val flatSamples = remember(model) { model.segments.flatten() }
    var selectedSampleIndex by remember(model) { mutableStateOf<Int?>(null) }

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = DarkSurface),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            ChargeCurveHeaderWithLegend()
            Spacer(modifier = Modifier.height(12.dp))

            Box(modifier = Modifier.fillMaxWidth().height(180.dp)) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(model) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                selectedSampleIndex = nearestIndex(model, flatSamples, down.position.x, size.width.toFloat())
                                do {
                                    val event = awaitPointerEvent()
                                    val ptr = event.changes.firstOrNull { it.pressed }
                                    if (ptr != null) {
                                        selectedSampleIndex = nearestIndex(model, flatSamples, ptr.position.x, size.width.toFloat())
                                        ptr.consume()
                                    }
                                } while (event.changes.any { it.pressed })
                            }
                        }
                ) {
                    drawGrid(size.width, size.height)
                    drawGaps(model, size.width, size.height)
                    drawBatteryBridges(model, size.width, size.height)
                    model.segments.forEach { drawSeriesSegment(model, it, size.width, size.height) }
                    selectedSampleIndex?.let { idx ->
                        flatSamples.getOrNull(idx)?.let { drawSelection(model, it, size.width, size.height) }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            ChargeCurveAxisInfo(model)
            Spacer(modifier = Modifier.height(10.dp))

            val inspected = selectedSampleIndex?.let { flatSamples.getOrNull(it) } ?: flatSamples.lastOrNull()
            if (inspected != null) {
                ChargeCurveInspectionBar(inspected = inspected)
            }
        }
    }
}

private fun nearestIndex(
    model: ChargeCurveModel,
    samples: List<ChargeTelemetrySample>,
    touchX: Float,
    width: Float
): Int {
    val ratio = (touchX / width.coerceAtLeast(1f)).coerceIn(0f, 1f)
    val targetTime = model.domainStartMs + (ratio * (model.domainEndMs - model.domainStartMs)).toLong()
    return samples.indices.minByOrNull { abs(samples[it].timestampMs - targetTime) } ?: 0
}

@Composable
private fun ChargeCurveAxisInfo(model: ChargeCurveModel) {
    val timeFormat = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val scale = model.scale
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(timeFormat.format(Date(model.domainStartMs)), fontSize = 10.sp, color = TextSecondary)
        Text(timeFormat.format(Date(model.domainEndMs)), fontSize = 10.sp, color = TextSecondary)
    }
    Text(
        text = String.format(
            Locale.US,
            "Battery %d–%d%% · Temp %.1f–%.1f°C · Power 0–%.1f W",
            scale.minLevel, scale.maxLevel, scale.minTemp, scale.maxTemp, scale.maxWattage
        ),
        fontSize = 10.sp,
        color = TextSecondary
    )
    if (model.gaps.isNotEmpty()) {
        Text(
            text = "Shaded = no samples recorded (app in background)",
            fontSize = 10.sp,
            color = TextSecondary
        )
    }
}

@Composable
private fun EmptyChargeCurveCard(modifier: Modifier) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .height(180.dp),
        colors = CardDefaults.cardColors(containerColor = DarkSurface),
        shape = RoundedCornerShape(14.dp)
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = "No curve telemetry samples recorded for this session.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }
    }
}
