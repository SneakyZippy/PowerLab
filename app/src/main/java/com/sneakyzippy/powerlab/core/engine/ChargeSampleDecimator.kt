package com.sneakyzippy.powerlab.core.engine

import com.sneakyzippy.powerlab.core.model.ChargeTelemetrySample

/** Keeps the in-memory telemetry history bounded by halving resolution instead of dropping the oldest samples. */
object ChargeSampleDecimator {
    const val MAX_SAMPLES = 1200

    fun cap(
        samples: List<ChargeTelemetrySample>,
        maxSamples: Int = MAX_SAMPLES
    ): List<ChargeTelemetrySample> {
        var result = samples
        while (result.size >= maxSamples && result.size > 1) {
            result = result.filterIndexed { idx, _ -> idx % 2 == 0 }
        }
        return result
    }
}
