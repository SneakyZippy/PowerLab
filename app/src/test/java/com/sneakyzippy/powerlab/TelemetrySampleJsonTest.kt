package com.sneakyzippy.powerlab

import com.sneakyzippy.powerlab.core.engine.TelemetrySampleJson
import com.sneakyzippy.powerlab.core.model.ChargeTelemetrySample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TelemetrySampleJsonTest {

    @Test
    fun roundTripPreservesAllFields() {
        val input = listOf(
            ChargeTelemetrySample(sessionId = "a", timestampMs = 1L, batteryLevel = 40, voltageMv = 3900, currentMa = 1500, wattage = 5.85f, tempDeciC = 301),
            ChargeTelemetrySample(sessionId = "a", timestampMs = 2L, batteryLevel = 41, voltageMv = 3950, currentMa = 0, wattage = 0f, tempDeciC = 299)
        )
        val out = TelemetrySampleJson.deserialize(TelemetrySampleJson.serialize(input))
        assertEquals(input, out)
    }

    @Test
    fun nullArrayDeserializesToEmpty() {
        assertTrue(TelemetrySampleJson.deserialize(null).isEmpty())
    }
}
