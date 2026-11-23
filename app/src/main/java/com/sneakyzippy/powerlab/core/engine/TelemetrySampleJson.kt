package com.sneakyzippy.powerlab.core.engine

import com.sneakyzippy.powerlab.core.model.ChargeTelemetrySample
import org.json.JSONArray
import org.json.JSONObject

/** JSON (de)serialization for charging telemetry samples, shared by pending and active session stores. */
object TelemetrySampleJson {

    fun serialize(samples: List<ChargeTelemetrySample>): JSONArray = JSONArray().apply {
        samples.forEach { sample ->
            put(JSONObject().apply {
                put("sessionId", sample.sessionId)
                put("timestampMs", sample.timestampMs)
                put("batteryLevel", sample.batteryLevel)
                put("voltageMv", sample.voltageMv)
                put("currentMa", sample.currentMa)
                put("wattage", sample.wattage.toDouble())
                put("tempDeciC", sample.tempDeciC)
            })
        }
    }

    fun deserialize(array: JSONArray?): List<ChargeTelemetrySample> {
        if (array == null) return emptyList()
        return List(array.length()) { idx ->
            val obj = array.getJSONObject(idx)
            ChargeTelemetrySample(
                sessionId = obj.getString("sessionId"),
                timestampMs = obj.getLong("timestampMs"),
                batteryLevel = obj.getInt("batteryLevel"),
                voltageMv = obj.getInt("voltageMv"),
                currentMa = obj.getInt("currentMa"),
                wattage = obj.getDouble("wattage").toFloat(),
                tempDeciC = obj.getInt("tempDeciC")
            )
        }
    }
}
