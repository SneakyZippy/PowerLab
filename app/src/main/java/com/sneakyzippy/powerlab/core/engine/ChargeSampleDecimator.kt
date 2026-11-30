package com.sneakyzippy.powerlab.core.engine

import com.sneakyzippy.powerlab.core.model.ChargeTelemetrySample
import kotlin.math.roundToInt

/** Keeps the in-memory telemetry history bounded by pairwise averaging instead of dropping the oldest samples. */
object ChargeSampleDecimator {
    const val MAX_SAMPLES = 1200
    const val GAP_PRESERVE_MS = 90_000L

    fun averageSamples(
        bucket: List<ChargeTelemetrySample>,
        useAverageTimestamp: Boolean = false
    ): ChargeTelemetrySample {
        require(bucket.isNotEmpty()) { "Cannot average an empty sample bucket" }
        if (bucket.size == 1) return bucket[0]

        val count = bucket.size.toDouble()
        val first = bucket.first()
        val avgTimestamp = if (useAverageTimestamp) {
            first.timestampMs + bucket.sumOf { it.timestampMs - first.timestampMs } / bucket.size
        } else {
            first.timestampMs
        }

        return ChargeTelemetrySample(
            id = first.id,
            sessionId = first.sessionId,
            timestampMs = avgTimestamp,
            batteryLevel = (bucket.sumOf { it.batteryLevel.toLong() } / count).roundToInt(),
            voltageMv = (bucket.sumOf { it.voltageMv.toLong() } / count).roundToInt(),
            currentMa = (bucket.sumOf { it.currentMa.toLong() } / count).roundToInt(),
            wattage = (bucket.sumOf { it.wattage.toDouble() } / count).toFloat(),
            tempDeciC = (bucket.sumOf { it.tempDeciC.toLong() } / count).roundToInt()
        )
    }

    fun cap(
        samples: List<ChargeTelemetrySample>,
        maxSamples: Int = MAX_SAMPLES
    ): List<ChargeTelemetrySample> {
        if (samples.size < maxSamples || samples.size <= 1) return samples

        var result = samples
        while (result.size >= maxSamples && result.size > 1) {
            val compacted = compactPairwise(result, GAP_PRESERVE_MS)
            result = if (compacted.size < result.size) {
                compacted
            } else {
                result.filterIndexed { idx, _ -> idx % 2 == 0 }
            }
        }
        return result
    }

    private fun compactPairwise(
        samples: List<ChargeTelemetrySample>,
        gapThresholdMs: Long
    ): List<ChargeTelemetrySample> {
        val out = ArrayList<ChargeTelemetrySample>((samples.size + 1) / 2)
        var i = 0
        while (i < samples.size) {
            if (i + 1 < samples.size && samples[i + 1].timestampMs - samples[i].timestampMs <= gapThresholdMs) {
                out.add(averageSamples(listOf(samples[i], samples[i + 1])))
                i += 2
            } else {
                out.add(samples[i])
                i += 1
            }
        }
        return out
    }
}
