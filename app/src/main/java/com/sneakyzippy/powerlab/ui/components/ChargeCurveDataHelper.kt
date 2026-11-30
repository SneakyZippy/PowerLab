package com.sneakyzippy.powerlab.ui.components

import com.sneakyzippy.powerlab.core.engine.ChargeSampleDecimator
import com.sneakyzippy.powerlab.core.model.ChargeTelemetrySample
import com.sneakyzippy.powerlab.core.model.ChargeTestSession
import kotlin.math.roundToInt

/** A time span inside the session with no recorded telemetry. */
data class ChargeCurveGap(val startMs: Long, val endMs: Long)

data class ChargeCurveScale(
    val minLevel: Int,
    val maxLevel: Int,
    val minTemp: Float,
    val maxTemp: Float,
    val maxWattage: Float
)

data class ChargeCurveModel(
    val domainStartMs: Long,
    val domainEndMs: Long,
    val segments: List<List<ChargeTelemetrySample>>,
    val gaps: List<ChargeCurveGap>,
    val scale: ChargeCurveScale
)

data class TemperatureSummary(
    val minC: Float,
    val maxC: Float,
    val startC: Float,
    val endC: Float?
)

object ChargeCurveDataHelper {

    const val GAP_THRESHOLD_MS = 90_000L
    private const val MAX_COARSE_STEP_MS = 600_000L
    private const val MAX_ADJACENT_STEP_RATIO = 3L

    /** Splits time-ordered samples into contiguous runs separated by real recording gaps. */
    fun splitIntoSegments(
        samples: List<ChargeTelemetrySample>,
        thresholdMs: Long = GAP_THRESHOLD_MS
    ): List<List<ChargeTelemetrySample>> {
        if (samples.isEmpty()) return emptyList()
        val sorted = samples.sortedBy { it.timestampMs }
        val deltas = LongArray((sorted.size - 1).coerceAtLeast(0)) {
            sorted[it + 1].timestampMs - sorted[it].timestampMs
        }
        val segments = mutableListOf<MutableList<ChargeTelemetrySample>>()
        var current = mutableListOf(sorted.first())
        for (i in 1 until sorted.size) {
            if (isRealGap(deltas, i - 1, thresholdMs)) {
                segments.add(current)
                current = mutableListOf()
            }
            current.add(sorted[i])
        }
        segments.add(current)
        return segments
    }

    private fun isRealGap(deltas: LongArray, index: Int, thresholdMs: Long): Boolean {
        val dt = deltas[index]
        if (dt <= thresholdMs) return false
        if (dt > maxOf(thresholdMs, MAX_COARSE_STEP_MS)) return true
        val prev = deltas.getOrNull(index - 1)
        val next = deltas.getOrNull(index + 1)
        return (prev == null || !isComparable(dt, prev)) && (next == null || !isComparable(dt, next))
    }

    private fun isComparable(a: Long, b: Long): Boolean =
        a > 0L && b > 0L && a <= b * MAX_ADJACENT_STEP_RATIO && b <= a * MAX_ADJACENT_STEP_RATIO

    /** Finds leading, internal and trailing spans of the domain that have no samples. */
    fun findGaps(
        segments: List<List<ChargeTelemetrySample>>,
        domainStartMs: Long,
        domainEndMs: Long,
        thresholdMs: Long = GAP_THRESHOLD_MS
    ): List<ChargeCurveGap> {
        if (segments.isEmpty()) return emptyList()
        val gaps = mutableListOf<ChargeCurveGap>()
        val firstTs = segments.first().first().timestampMs
        if (firstTs - domainStartMs > thresholdMs) gaps.add(ChargeCurveGap(domainStartMs, firstTs))
        for (i in 1 until segments.size) {
            gaps.add(ChargeCurveGap(segments[i - 1].last().timestampMs, segments[i].first().timestampMs))
        }
        val lastTs = segments.last().last().timestampMs
        if (domainEndMs - lastTs > thresholdMs) gaps.add(ChargeCurveGap(lastTs, domainEndMs))
        return gaps
    }

    /**
     * Reduces [samples] to at most [maxPoints] using uniform time buckets and bucket averaging,
     * keeping the exact first and last samples.
     */
    fun downsample(samples: List<ChargeTelemetrySample>, maxPoints: Int = 120): List<ChargeTelemetrySample> {
        if (samples.size <= maxPoints || maxPoints < 2) return samples
        val startMs = samples.first().timestampMs
        val endMs = samples.last().timestampMs
        val spanMs = endMs - startMs
        if (spanMs <= 0L) {
            return (0 until maxPoints).map { i ->
                samples[(i.toLong() * (samples.size - 1) / (maxPoints - 1)).toInt()]
            }
        }
        val interiorBuckets = maxPoints - 2
        if (interiorBuckets <= 0) return listOf(samples.first(), samples.last())

        val buckets = Array(interiorBuckets) { mutableListOf<ChargeTelemetrySample>() }
        for (i in 1 until samples.lastIndex) {
            val s = samples[i]
            val bucketIdx = (((s.timestampMs - startMs).toDouble() / spanMs) * interiorBuckets)
                .toInt()
                .coerceIn(0, interiorBuckets - 1)
            buckets[bucketIdx].add(s)
        }

        val out = ArrayList<ChargeTelemetrySample>(maxPoints)
        out.add(samples.first())
        for (bucket in buckets) {
            if (bucket.isNotEmpty()) {
                out.add(ChargeSampleDecimator.averageSamples(bucket, useAverageTimestamp = true))
            }
        }
        out.add(samples.last())
        return out
    }

    fun downsampleSegments(
        segments: List<List<ChargeTelemetrySample>>,
        maxPoints: Int = 120
    ): List<List<ChargeTelemetrySample>> {
        val total = segments.sumOf { it.size }
        if (total <= maxPoints) return segments
        val totalSpanMs = segments.sumOf { seg ->
            if (seg.size < 2) 1L else (seg.last().timestampMs - seg.first().timestampMs).coerceAtLeast(1L)
        }.coerceAtLeast(1L)
        return segments.map { seg ->
            if (seg.size < 2) seg
            else {
                val segSpanMs = (seg.last().timestampMs - seg.first().timestampMs).coerceAtLeast(1L)
                val budget = (maxPoints.toDouble() * segSpanMs / totalSpanMs).roundToInt().coerceAtLeast(2)
                downsample(seg, budget)
            }
        }
    }

    fun computeScale(samples: List<ChargeTelemetrySample>): ChargeCurveScale {
        val minLevelRaw = (samples.minOfOrNull { it.batteryLevel } ?: 0) - 2
        val maxLevelRaw = (samples.maxOfOrNull { it.batteryLevel } ?: 100) + 2
        var minLevel = minLevelRaw.coerceAtLeast(0)
        var maxLevel = maxLevelRaw.coerceAtMost(100)
        if (maxLevel - minLevel < MIN_LEVEL_SPAN) {
            maxLevel = (minLevel + MIN_LEVEL_SPAN).coerceAtMost(100)
            minLevel = (maxLevel - MIN_LEVEL_SPAN).coerceAtLeast(0)
        }
        var minTemp = (samples.minOfOrNull { it.tempCelsius } ?: 25f) - 2f
        val maxTemp = (samples.maxOfOrNull { it.tempCelsius } ?: 40f) + 2f
        if (maxTemp - minTemp < 1f) minTemp = maxTemp - 1f
        val maxWattage = (samples.maxOfOrNull { it.wattage } ?: 0f).coerceAtLeast(5f) * 1.15f
        return ChargeCurveScale(minLevel, maxLevel, minTemp, maxTemp, maxWattage)
    }

    fun buildModel(
        samples: List<ChargeTelemetrySample>,
        session: ChargeTestSession?,
        maxPoints: Int = 120
    ): ChargeCurveModel? {
        if (samples.isEmpty()) return null
        val firstTs = samples.minOf { it.timestampMs }
        val lastTs = samples.maxOf { it.timestampMs }
        val domainStart = originFor(session, firstTs)
        val domainEnd = maxOf(session?.endTimeMs ?: 0L, lastTs)
        val segments = splitIntoSegments(samples)
        return ChargeCurveModel(
            domainStartMs = domainStart,
            domainEndMs = domainEnd,
            segments = downsampleSegments(segments, maxPoints),
            gaps = findGaps(segments, domainStart, domainEnd),
            scale = computeScale(samples)
        )
    }

    /** Session start when it precedes the first sample, otherwise the first sample time. */
    fun originFor(session: ChargeTestSession?, firstSampleTs: Long): Long {
        val start = session?.startTimeMs ?: 0L
        return if (start > 0L && start <= firstSampleTs) start else firstSampleTs
    }

    fun temperatureSummary(session: ChargeTestSession, samples: List<ChargeTelemetrySample>): TemperatureSummary {
        val temps = samples.map { it.tempCelsius }
        return TemperatureSummary(
            minC = (temps + session.startTempCelsius).min(),
            maxC = (temps + session.maxTempCelsius).max(),
            startC = session.startTempCelsius,
            endC = samples.maxByOrNull { it.timestampMs }?.tempCelsius
        )
    }

    private const val MIN_LEVEL_SPAN = 5
}
