package com.sneakyzippy.powerlab

import com.sneakyzippy.powerlab.core.engine.ChargeSampleDecimator
import com.sneakyzippy.powerlab.core.model.ChargeTelemetrySample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class ChargeSampleDecimatorTest {

    private fun samples(n: Int) = (0 until n).map {
        ChargeTelemetrySample(
            sessionId = "s", timestampMs = it * 1000L, batteryLevel = 50,
            voltageMv = 4000, currentMa = 1000, wattage = 5f, tempDeciC = 250
        )
    }

    @Test
    fun underCap_returnsSameList() {
        val input = samples(900)
        assertSame(input, ChargeSampleDecimator.cap(input))
    }

    @Test
    fun atCap_halvesAndKeepsFirstSample() {
        val input = samples(1200)
        val out = ChargeSampleDecimator.cap(input)
        assertEquals(600, out.size)
        assertEquals(input.first(), out.first())
    }

    @Test
    fun combinedSamplesBelowCapAreNotTruncated() {
        val combined = samples(700) + samples(200)
        assertEquals(900, ChargeSampleDecimator.cap(combined).size)
    }

    @Test
    fun atCap_averagesAdjacentSamplesToSmoothSpikes() {
        val input = (0 until 1200).map { idx ->
            ChargeTelemetrySample(
                sessionId = "s",
                timestampMs = idx * 1000L,
                batteryLevel = 50,
                voltageMv = 4000,
                currentMa = if (idx % 2 == 0) 2000 else 1000,
                wattage = if (idx % 2 == 0) 20f else 10f,
                tempDeciC = if (idx % 2 == 0) 300 else 280
            )
        }
        val out = ChargeSampleDecimator.cap(input)
        assertEquals(600, out.size)
        assertEquals(0L, out.first().timestampMs)
        assertEquals(15f, out.first().wattage, 0.01f)
        assertEquals(1500, out.first().currentMa)
        assertEquals(290, out.first().tempDeciC)
    }

    @Test
    fun cap_doesNotAverageAcrossLargeGaps() {
        val partA = (0 until 600).map { idx ->
            ChargeTelemetrySample(
                sessionId = "s",
                timestampMs = idx * 1000L,
                batteryLevel = 40,
                voltageMv = 4000,
                currentMa = 2000,
                wattage = 10f,
                tempDeciC = 300
            )
        }
        val partB = (0 until 600).map { idx ->
            ChargeTelemetrySample(
                sessionId = "s",
                timestampMs = 1_000_000L + idx * 1000L,
                batteryLevel = 80,
                voltageMv = 4400,
                currentMa = 1000,
                wattage = 5f,
                tempDeciC = 350
            )
        }
        val out = ChargeSampleDecimator.cap(partA + partB)
        assertEquals(600, out.size)
        val boundaryIndex = out.indexOfFirst { it.timestampMs >= 1_000_000L }
        assertEquals(300, boundaryIndex)
        assertEquals(40, out[boundaryIndex - 1].batteryLevel)
        assertEquals(80, out[boundaryIndex].batteryLevel)
    }

    @Test
    fun cap_terminatesWhenAllIntervalsExceedGapThreshold() {
        val sparse = (0 until 1200).map { idx ->
            ChargeTelemetrySample(
                sessionId = "s",
                timestampMs = idx * 200_000L,
                batteryLevel = 50,
                voltageMv = 4000,
                currentMa = 1000,
                wattage = 5f,
                tempDeciC = 250
            )
        }
        val out = ChargeSampleDecimator.cap(sparse)
        assertEquals(600, out.size)
        assertEquals(sparse.first(), out.first())
    }
}
