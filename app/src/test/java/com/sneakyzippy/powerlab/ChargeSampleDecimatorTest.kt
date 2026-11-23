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
}
