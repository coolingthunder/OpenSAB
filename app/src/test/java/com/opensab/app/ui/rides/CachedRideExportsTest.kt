package com.opensab.app.ui.rides

import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CachedRideExportsTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val hour = 3_600_000L

    @Test
    fun clearingEmptiesTheFolder() {
        val exports = CachedRideExports(folder.root.resolve("rides"))
        exports.file("a.gpx").writeText("a")
        exports.file("b.zip").writeText("b")

        exports.clear()

        assertEquals(emptyList<String>(), folder.root.resolve("rides").list().orEmpty().toList())
    }

    /** A share that is still being read must not lose its file: only what is over an hour old goes. */
    @Test
    fun sweepingRemovesOnlyFilesOlderThanAnHour() {
        val exports = CachedRideExports(folder.root.resolve("rides"))
        val now = 10 * hour
        exports.file("old.gpx").apply { writeText("old") }.setLastModified(now - 2 * hour)
        exports.file("new.gpx").apply { writeText("new") }.setLastModified(now - hour / 2)

        exports.sweep(nowMillis = now)

        assertEquals(listOf("new.gpx"), folder.root.resolve("rides").list().orEmpty().toList())
    }
}
