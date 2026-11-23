package com.sneakyzippy.powerlab

import com.sneakyzippy.powerlab.core.model.ChargeTelemetrySample
import com.sneakyzippy.powerlab.core.model.ChargeTestSession
import com.sneakyzippy.powerlab.ui.components.ChargeCurveDataHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChargeCurveDataHelperTest {

    private fun sample(tsSec: Long, level: Int = 50, tempDeci: Int = 250, watt: Float = 5f) =
        ChargeTelemetrySample(
            sessionId = "s",
            timestampMs = tsSec * 1000L,
            batteryLevel = level,
            voltageMv = 4000,
            currentMa = 1000,
            wattage = watt,
            tempDeciC = tempDeci
        )

    private fun session(startSec: Long, endSec: Long, startTempDeci: Int = 285, maxTempDeci: Int = 285) =
        ChargeTestSession(
            id = "s",
            brickName = "b",
            cableName = "c",
            startTimeMs = startSec * 1000L,
            endTimeMs = endSec * 1000L,
            startBatteryLevel = 17,
            endBatteryLevel = 80,
            peakWattage = 16f,
            avgWattage = 5f,
            minVoltageMv = 3600,
            maxVoltageMv = 4400,
            peakCurrentMa = 3000,
            startTempDeciC = startTempDeci,
            maxTempDeciC = maxTempDeci
        )

    @Test
    fun splitIntoSegments_splitsOnLargeGap() {
        val segs = ChargeCurveDataHelper.splitIntoSegments(
            listOf(sample(0), sample(1), sample(2), sample(500), sample(501))
        )
        assertEquals(2, segs.size)
        assertEquals(3, segs[0].size)
        assertEquals(2, segs[1].size)
    }

    @Test
    fun splitIntoSegments_sortsInput() {
        val segs = ChargeCurveDataHelper.splitIntoSegments(listOf(sample(2), sample(0), sample(1)))
        assertEquals(1, segs.size)
        assertEquals(0L, segs[0].first().timestampMs)
    }

    @Test
    fun findGaps_reportsLeadingInternalAndTrailing() {
        val segs = ChargeCurveDataHelper.splitIntoSegments(listOf(sample(200), sample(201), sample(600), sample(601)))
        val gaps = ChargeCurveDataHelper.findGaps(segs, 0L, 1_000_000L)
        assertEquals(3, gaps.size)
        assertEquals(0L, gaps[0].startMs)
        assertEquals(200_000L, gaps[0].endMs)
        assertEquals(201_000L, gaps[1].startMs)
        assertEquals(600_000L, gaps[1].endMs)
        assertEquals(601_000L, gaps[2].startMs)
        assertEquals(1_000_000L, gaps[2].endMs)
    }

    @Test
    fun findGaps_noGapsForContinuousData() {
        val segs = ChargeCurveDataHelper.splitIntoSegments((0L..100L).map { sample(it) })
        assertTrue(ChargeCurveDataHelper.findGaps(segs, 0L, 100_000L).isEmpty())
    }

    @Test
    fun downsample_keepsFirstLastAndExactSize() {
        val input = (0L until 1000L).map { sample(it) }
        val out = ChargeCurveDataHelper.downsample(input, 120)
        assertEquals(120, out.size)
        assertEquals(input.first(), out.first())
        assertEquals(input.last(), out.last())
    }

    @Test
    fun downsample_returnsInputWhenSmall() {
        val input = (0L until 10L).map { sample(it) }
        assertEquals(input, ChargeCurveDataHelper.downsample(input, 120))
    }

    @Test
    fun computeScale_enforcesMinimumLevelSpanAndClamps() {
        val scale = ChargeCurveDataHelper.computeScale(listOf(sample(0, level = 100), sample(1, level = 100)))
        assertEquals(100, scale.maxLevel)
        assertTrue(scale.maxLevel - scale.minLevel >= 5)
        val low = ChargeCurveDataHelper.computeScale(listOf(sample(0, level = 0)))
        assertEquals(0, low.minLevel)
        assertTrue(low.maxLevel - low.minLevel >= 5)
    }

    @Test
    fun computeScale_wattageHasFloorOfFive() {
        val scale = ChargeCurveDataHelper.computeScale(listOf(sample(0, watt = 0f)))
        assertEquals(5f * 1.15f, scale.maxWattage, 0.001f)
    }

    @Test
    fun buildModel_nullWhenNoSamples() {
        assertNull(ChargeCurveDataHelper.buildModel(emptyList(), null))
    }

    @Test
    fun buildModel_domainUsesSessionBoundsAndReportsGaps() {
        val model = ChargeCurveDataHelper.buildModel(
            listOf(sample(1000), sample(1001), sample(1002)),
            session(startSec = 100, endSec = 5000)
        )
        assertNotNull(model)
        assertEquals(100_000L, model!!.domainStartMs)
        assertEquals(5_000_000L, model.domainEndMs)
        assertEquals(2, model.gaps.size)
    }

    @Test
    fun temperatureSummary_usesMinMaxAndLastSample() {
        val samples = listOf(sample(0, tempDeci = 285), sample(1, tempDeci = 236), sample(2, tempDeci = 230))
        val summary = ChargeCurveDataHelper.temperatureSummary(session(0, 10), samples)
        assertEquals(23.0f, summary.minC, 0.001f)
        assertEquals(28.5f, summary.maxC, 0.001f)
        assertEquals(28.5f, summary.startC, 0.001f)
        assertEquals(23.0f, summary.endC!!, 0.001f)
    }

    @Test
    fun temperatureSummary_endIsNullWithoutSamples() {
        val summary = ChargeCurveDataHelper.temperatureSummary(session(0, 10), emptyList())
        assertNull(summary.endC)
        assertEquals(28.5f, summary.minC, 0.001f)
    }
}
