package com.sneakyzippy.powerlab.core.engine

import com.sneakyzippy.powerlab.core.model.ChargeTelemetrySample

/**
 * Maintains a uniformly sampled, bounded telemetry buffer by doubling the recording stride
 * whenever history is compacted, keeping early and late samples at matching resolution.
 */
class ChargeSampleBuffer(private val maxSamples: Int = ChargeSampleDecimator.MAX_SAMPLES) {

    private val samples = mutableListOf<ChargeTelemetrySample>()
    private val pending = mutableListOf<ChargeTelemetrySample>()

    var strideMs: Long = BASE_STRIDE_MS
        private set

    fun isEmpty(): Boolean = samples.isEmpty() && pending.isEmpty()

    fun size(): Int = samples.size + if (pending.isEmpty()) 0 else 1

    fun firstOrNull(): ChargeTelemetrySample? = samples.firstOrNull() ?: pending.firstOrNull()

    fun lastOrNull(): ChargeTelemetrySample? = pending.lastOrNull() ?: samples.lastOrNull()

    fun clear() {
        samples.clear()
        pending.clear()
        strideMs = BASE_STRIDE_MS
    }

    fun add(sample: ChargeTelemetrySample) {
        if (strideMs <= BASE_STRIDE_MS) {
            if (samples.size < maxSamples) {
                samples.add(sample)
                return
            }
            compactAndDoubleStride()
        }

        if (pending.isNotEmpty()) {
            val delta = sample.timestampMs - pending.first().timestampMs
            if (delta >= strideMs || delta < 0L) {
                emitPending()
            }
        }
        pending.add(sample)
    }

    fun snapshot(): List<ChargeTelemetrySample> =
        if (pending.isEmpty()) samples.toList()
        else samples + ChargeSampleDecimator.averageSamples(pending)

    fun restore(restored: List<ChargeTelemetrySample>) {
        clear()
        if (restored.isEmpty()) return
        val sorted = restored.sortedBy { it.timestampMs }
        samples.addAll(ChargeSampleDecimator.cap(sorted, maxSamples))
        strideMs = inferStrideMs(samples)
    }

    fun mergeWith(previous: List<ChargeTelemetrySample>) {
        val combined = previous + snapshot()
        restore(combined)
    }

    private fun emitPending() {
        if (pending.isEmpty()) return
        samples.add(ChargeSampleDecimator.averageSamples(pending))
        pending.clear()
        if (samples.size >= maxSamples) {
            compactAndDoubleStride()
        }
    }

    private fun compactAndDoubleStride() {
        val capped = ChargeSampleDecimator.cap(samples, maxSamples)
        samples.clear()
        samples.addAll(capped)
        strideMs = (strideMs * 2L).coerceAtMost(MAX_STRIDE_MS)
    }

    internal fun inferStrideMs(items: List<ChargeTelemetrySample>): Long {
        if (items.size < 2) return BASE_STRIDE_MS
        val deltas = ArrayList<Long>(items.size - 1)
        for (i in 1 until items.size) {
            val dt = items[i].timestampMs - items[i - 1].timestampMs
            if (dt in 1L..ChargeSampleDecimator.GAP_PRESERVE_MS) {
                deltas.add(dt)
            }
        }
        if (deltas.isEmpty()) return BASE_STRIDE_MS
        deltas.sort()
        val median = deltas[deltas.size / 2]
        var stride = BASE_STRIDE_MS
        while (stride * 3L < median * 2L && stride < MAX_STRIDE_MS) {
            stride *= 2L
        }
        return stride
    }

    companion object {
        const val BASE_STRIDE_MS = 1_000L
        const val MAX_STRIDE_MS = 60_000L
    }
}
