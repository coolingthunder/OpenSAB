package com.opensab.app.ui.rides.map

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class StyleFileCacheTest {

    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun aStyleWrittenIsReadBack() {
        val cache = StyleFileCache(folder.root.resolve("styles"))

        cache.write("light", """{"version":8}""")

        assertEquals("""{"version":8}""", cache.read("light"))
    }

    @Test
    fun aStyleNeverFetchedIsNull() {
        assertNull(StyleFileCache(folder.root.resolve("styles")).read("dark"))
    }
}
