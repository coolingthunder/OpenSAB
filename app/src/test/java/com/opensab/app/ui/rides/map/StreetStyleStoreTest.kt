package com.opensab.app.ui.rides.map

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class StreetStyleStoreTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val validV1 = """{"version":8,"sources":{},"layers":[{"id":"bg","type":"background"}]}"""
    private val validV2 = """{"version":8,"sources":{},"layers":[{"id":"bg2","type":"background"}]}"""

    @Test
    fun returnsDiskCacheImmediatelyAndSchedulesOneBackgroundRefresh() = runTest {
        val cache = StyleFileCache(temp.newFolder())
        cache.write(StreetMap.cacheName(dark = true), validV1)

        var fetchCount = 0
        var scheduled: (suspend () -> Unit)? = null
        val store = StreetStyleStore(cache) {
            fetchCount++
            validV2
        }

        val first = store.load(dark = true, launchRefresh = { scheduled = it })

        assertEquals(validV1, first)
        assertEquals(validV1, store.peek(dark = true))
        assertEquals(0, fetchCount)

        // Running the background refresh updates both memory and disk for later opens.
        scheduled!!.invoke()
        assertEquals(1, fetchCount)
        assertEquals(validV2, store.peek(dark = true))
        assertEquals(validV2, cache.read(StreetMap.cacheName(dark = true)))

        // A second load does not schedule another refresh in the same process.
        var scheduledAgain = false
        assertEquals(validV2, store.load(dark = true, launchRefresh = { scheduledAgain = true }))
        assertEquals(false, scheduledAgain)
    }

    @Test
    fun fetchesFromNetworkWhenDiskCacheIsEmpty() = runTest {
        val cache = StyleFileCache(temp.newFolder())
        val store = StreetStyleStore(cache) { validV1 }

        assertNull(store.peek(dark = false))
        assertEquals(validV1, store.load(dark = false))
        assertEquals(validV1, store.peek(dark = false))
        assertEquals(validV1, cache.read(StreetMap.cacheName(dark = false)))
    }

    @Test
    fun ignoresCaptivePortalAndKeepsDiskCopy() = runTest {
        val cache = StyleFileCache(temp.newFolder())
        cache.write(StreetMap.cacheName(dark = true), validV1)
        val store = StreetStyleStore(cache) { "<html>Sign in to Wi-Fi</html>" }

        var scheduled: (suspend () -> Unit)? = null
        assertEquals(validV1, store.load(dark = true, launchRefresh = { scheduled = it }))
        scheduled!!.invoke()

        assertEquals(validV1, store.peek(dark = true))
        assertEquals(validV1, cache.read(StreetMap.cacheName(dark = true)))
    }
}
