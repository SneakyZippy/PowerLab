package com.sneakyzippy.powerlab.core.engine

import android.util.Log
import com.sneakyzippy.powerlab.core.model.ChargeTelemetrySample
import org.json.JSONArray
import java.io.File
import java.io.IOException

/**
 * Persists the in-progress session's telemetry samples to a file so a process restart
 * (cold start) does not lose the charging curve recorded so far.
 */
class ActiveSampleStore(private val file: File) {

    private val tmpFile: File get() = File(file.path + ".tmp")

    fun save(samples: List<ChargeTelemetrySample>) {
        try {
            tmpFile.writeText(TelemetrySampleJson.serialize(samples).toString())
            if (!tmpFile.renameTo(file)) {
                file.delete()
                if (!tmpFile.renameTo(file)) Log.w(TAG, "Failed to move samples file into place")
            }
        } catch (e: IOException) {
            Log.w(TAG, "Failed to persist active samples", e)
        }
    }

    fun restore(sessionId: String): List<ChargeTelemetrySample> {
        if (!file.exists()) return emptyList()
        return try {
            TelemetrySampleJson.deserialize(JSONArray(file.readText()))
                .filter { it.sessionId == sessionId }
                .sortedBy { it.timestampMs }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to restore active samples, clearing stale file", e)
            clear()
            emptyList()
        }
    }

    fun clear() {
        file.delete()
        tmpFile.delete()
    }

    private companion object {
        const val TAG = "ActiveSampleStore"
    }
}
