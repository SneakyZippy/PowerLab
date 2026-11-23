package com.sneakyzippy.powerlab

import com.sneakyzippy.powerlab.core.engine.ActiveSampleStore
import com.sneakyzippy.powerlab.core.model.ChargeTelemetrySample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ActiveSampleStoreTest {

    @get:Rule
    val folder = TemporaryFolder()

    private fun sample(session: String, ts: Long) = ChargeTelemetrySample(
        sessionId = session, timestampMs = ts, batteryLevel = 50,
        voltageMv = 4000, currentMa = 1000, wattage = 5f, tempDeciC = 250
    )

    @Test
    fun saveThenRestore_returnsSortedSamples() {
        val store = ActiveSampleStore(File(folder.root, "s.json"))
        store.save(listOf(sample("a", 3), sample("a", 1), sample("a", 2)))
        assertEquals(listOf(1L, 2L, 3L), store.restore("a").map { it.timestampMs })
    }

    @Test
    fun restore_filtersBySessionId() {
        val store = ActiveSampleStore(File(folder.root, "s.json"))
        store.save(listOf(sample("a", 1), sample("b", 2)))
        assertEquals(1, store.restore("a").size)
        assertTrue(store.restore("zzz").isEmpty())
    }

    @Test
    fun restore_missingFileIsEmpty() {
        assertTrue(ActiveSampleStore(File(folder.root, "none.json")).restore("a").isEmpty())
    }

    @Test
    fun restore_corruptFileIsEmptyAndDeleted() {
        val file = File(folder.root, "s.json")
        file.writeText("{not json")
        val store = ActiveSampleStore(file)
        assertTrue(store.restore("a").isEmpty())
        assertFalse(file.exists())
    }

    @Test
    fun clear_removesFile() {
        val file = File(folder.root, "s.json")
        val store = ActiveSampleStore(file)
        store.save(listOf(sample("a", 1)))
        assertTrue(file.exists())
        store.clear()
        assertFalse(file.exists())
    }
}
