package com.opensab.domain.nav

import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class NavigationReadersTest {

    @Test
    fun mapsIsReadByTheGoogleMapsReader() {
        assertSame(GoogleMapsReader, NavigationReaders.readerFor("com.google.android.apps.maps"))
    }

    @Test
    fun calimotoIsReadByTheCalimotoReader() {
        assertSame(CalimotoReader, NavigationReaders.readerFor("com.calimoto.calimoto"))
    }

    /**
     * Waze: dumped on 2026-12-21 during an active route, its notifications carry no guidance (an idle
     * "Actief" service notice and a promo), so there is nothing to read. An app without a reader is
     * not guessed.
     */
    @Test
    fun wazeHasNoReader() {
        assertNull(NavigationReaders.readerFor("com.waze"))
    }
}
