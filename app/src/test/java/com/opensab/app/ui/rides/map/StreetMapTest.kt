package com.opensab.app.ui.rides.map

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StreetMapTest {

    @Test
    fun theLightAndDarkThemesUseTheProvidersMatchingStyles() {
        assertEquals("https://tiles.openfreemap.org/styles/liberty", StreetMap.styleUrl(dark = false))
        assertEquals("https://tiles.openfreemap.org/styles/dark", StreetMap.styleUrl(dark = true))
    }

    @Test
    fun theAttributionNamesTheTilesAndTheData() {
        assertTrue("OpenMapTiles" in StreetMap.ATTRIBUTION)
        assertTrue("OpenStreetMap" in StreetMap.ATTRIBUTION)
    }

    @Test
    fun eachThemeIsCachedUnderItsOwnName() {
        assertNotEquals(StreetMap.cacheName(dark = false), StreetMap.cacheName(dark = true))
    }

    /** A captive portal answers 200 with a login page: that must never replace the saved style. */
    @Test
    fun onlyAStyleDocumentCountsAsAStyle() {
        assertTrue(StreetMap.isStyle("""{"version":8,"sources":{},"layers":[]}"""))
        assertEquals(false, StreetMap.isStyle("<html><body>Log in to the Wi-Fi</body></html>"))
        assertEquals(false, StreetMap.isStyle("""{"error":"rate limited"}"""))
        assertEquals(false, StreetMap.isStyle(""))
    }
}
