package com.sneakyzippy.powerlab

import com.sneakyzippy.powerlab.core.engine.ChargeSampleBuffer
import com.sneakyzippy.powerlab.core.engine.ChargeSampleDecimator
import com.sneakyzippy.powerlab.core.model.ChargeTelemetrySample
import com.sneakyzippy.powerlab.core.model.ChargeTestSession
import com.sneakyzippy.powerlab.ui.components.ChargeCurveDataHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChargeSampleBufferTest {

    private fun sampleAt(sec: Long, watt: Float = 15f, level: Int = 50, tempDeci: Int = 300) =
        ChargeTelemetrySample(
            sessionId = "s",
            timestampMs = sec * 1000L,
            batteryLevel = level,
            voltageMv = 4000,
            currentMa = 2000,
            wattage = watt,
            tempDeciC = tempDeci
        )

    @Test
    fun ninetyTwoMinuteSession_maintainsUniformStrideAndZeroGaps() {
        val buffer = ChargeSampleBuffer()
        val totalSeconds = 5520L
        for (sec in 0L until totalSeconds) {
            val level = 36 + ((sec * 61) / totalSeconds).toInt()
            val watt = 19.5f * (1f - sec.toFloat() / (totalSeconds * 1.4f))
            buffer.add(sampleAt(sec, watt = watt, level = level))
        }

        val snapshot = buffer.snapshot()
        assertTrue(snapshot.size <= ChargeSampleDecimator.MAX_SAMPLES)
        assertEquals(8_000L, buffer.strideMs)

        val maxDeltaMs = snapshot.zipWithNext { a, b -> b.timestampMs - a.timestampMs }.maxOrNull() ?: 0L
        assertTrue("Expected max interval <= 16s, got ${maxDeltaMs}ms", maxDeltaMs <= 16_000L)

        val session = ChargeTestSession(
            id = "s",
            brickName = "b",
            cableName = "c",
            startTimeMs = 0L,
            endTimeMs = totalSeconds * 1000L,
            startBatteryLevel = 36,
            endBatteryLevel = 97,
            peakWattage = 19.5f,
            avgWattage = 8.3f,
            minVoltageMv = 3765,
            maxVoltageMv = 4453,
            peakCurrentMa = 4660,
            startTempDeciC = 235,
            maxTempDeciC = 386
        )
        val model = ChargeCurveDataHelper.buildModel(snapshot, session)
        assertNotNull(model)
        assertEquals(1, model!!.segments.size)
        assertTrue(model.gaps.isEmpty())
    }

    @Test
    fun eightHourSession_staysUniformUnderGapThreshold() {
        val buffer = ChargeSampleBuffer()
        val totalSeconds = 28_800L
        for (sec in 0L until totalSeconds) {
            buffer.add(sampleAt(sec))
        }

        val snapshot = buffer.snapshot()
        assertTrue(snapshot.size <= ChargeSampleDecimator.MAX_SAMPLES)
        assertEquals(32_000L, buffer.strideMs)

        val maxDeltaMs = snapshot.zipWithNext { a, b -> b.timestampMs - a.timestampMs }.maxOrNull() ?: 0L
        assertTrue("Expected max interval < 90s, got ${maxDeltaMs}ms", maxDeltaMs < ChargeCurveDataHelper.GAP_THRESHOLD_MS)
    }

    @Test
    fun bucketAveraging_smoothsAlternatingReadingsAndSnapshotIncludesPending() {
        val buffer = ChargeSampleBuffer(maxSamples = 4)
        buffer.add(sampleAt(0, watt = 10f))
        buffer.add(sampleAt(1, watt = 10f))
        buffer.add(sampleAt(2, watt = 10f))
        buffer.add(sampleAt(3, watt = 10f))

        // 5th sample triggers compaction to 2 samples and doubles stride to 2s
        buffer.add(sampleAt(4, watt = 20f))
        assertEquals(2_000L, buffer.strideMs)
        assertEquals(3, buffer.size())

        buffer.add(sampleAt(5, watt = 10f))
        val snap = buffer.snapshot()
        assertEquals(3, snap.size)
        assertEquals(15f, snap.last().wattage, 0.01f)
        // snapshot() must not mutate the buffer's pending bucket
        assertEquals(3, buffer.size())
    }

    @Test
    fun restore_infersStrideWithTimerJitterAndMergeCombinesSessions() {
        val buffer = ChargeSampleBuffer()
        val jittered4s = (0 until 20).map { idx ->
            ChargeTelemetrySample(
                sessionId = "s",
                timestampMs = idx * 4_020L,
                batteryLevel = 50,
                voltageMv = 4000,
                currentMa = 1000,
                wattage = 5f,
                tempDeciC = 250
            )
        }
        buffer.restore(jittered4s)
        assertEquals(4_000L, buffer.strideMs)

        val paused = (0 until 10).map { idx -> sampleAt(idx * 4L, watt = 12f) }
        buffer.mergeWith(paused)
        assertTrue(buffer.size() <= ChargeSampleDecimator.MAX_SAMPLES)
        assertEquals(0L, buffer.firstOrNull()?.timestampMs)
    }
}
