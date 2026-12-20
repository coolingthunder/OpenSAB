package com.opensab.domain.garage

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GarageSettingsTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Test
    fun defaultsAreDisabledWithEmptyActionList() {
        val settings = GarageSettings()
        assertFalse(settings.enabled)
        assertTrue(settings.actions.isEmpty())
    }

    @Test
    fun emptyJsonDeserializesToDefaults() {
        val decoded = json.decodeFromString(GarageSettings.serializer(), "{}")
        assertEquals(GarageSettings(), decoded)
    }

    @Test
    fun roundTripPreservesActionMethodBodyAndGeofence() {
        val original = GarageSettings(
            enabled = true,
            actions = listOf(
                GarageAction(
                    id = "home-1",
                    name = "Home Garage",
                    url = "https://ha.local/api/webhook/garage_open",
                    method = GarageHttpMethod.POST,
                    body = """{"entity":"cover.garage"}""",
                    geofence = GarageGeofence(latitude = 42.2328, longitude = -8.7226, radiusMeters = 120),
                )
            ),
        )
        val encoded = json.encodeToString(GarageSettings.serializer(), original)
        val decoded = json.decodeFromString(GarageSettings.serializer(), encoded)
        assertEquals(original, decoded)
    }

    @Test
    fun inMemorySecretStoreTrimsDeletesBlankTokensAndBindsToCanonicalOrigin() {
        val store = InMemoryGarageSecretStore()
        store.setToken("a1", "https://ha.local:443/api/webhook/open", "  secret-token  ")
        assertEquals("secret-token", store.getToken("a1", "HTTPS://HA.LOCAL/api/webhook/close"))
        assertNull("Different host must not see token", store.getToken("a1", "https://other.local/api/webhook/open"))
        assertNull("Different port must not see token", store.getToken("a1", "https://ha.local:8443/api/webhook/open"))
        assertNull("Different scheme must not see token", store.getToken("a1", "http://ha.local/api/webhook/open"))

        store.setToken("a1", "https://other.local/hook", "other-token")
        assertEquals("secret-token", store.getToken("a1", "https://ha.local/hook"))
        assertEquals("other-token", store.getToken("a1", "https://other.local/hook"))

        store.setToken("a1", "https://ha.local/hook", "   ")
        assertNull(store.getToken("a1", "https://ha.local/hook"))
        assertEquals("other-token", store.getToken("a1", "https://other.local/hook"))

        store.removeAllForAction("a1")
        assertNull(store.getToken("a1", "https://other.local/hook"))
    }

    @Test
    fun garageUrlOriginNormalizesSchemeHostAndDefaultPorts() {
        assertEquals("https://ha.local", GarageUrlOrigin.of("HTTPS://HA.LOCAL:443/api/webhook/open"))
        assertEquals("http://ha.local", GarageUrlOrigin.of("  http://ha.local:80/trigger?x=1  "))
        assertEquals("http://ha.local:8123", GarageUrlOrigin.of("http://HA.LOCAL:8123/api/webhook"))
        assertEquals("https://[::1]:8443", GarageUrlOrigin.of("https://[::1]:8443/hook"))
        assertEquals("https://ha.local", GarageUrlOrigin.of("https://user:pass@ha.local/hook"))
        assertNull(GarageUrlOrigin.of("file:///etc/passwd"))
        assertNull(GarageUrlOrigin.of("ftp://ha.local/hook"))
        assertNull(GarageUrlOrigin.of("https://"))
        assertNull(GarageUrlOrigin.of("not a url"))
    }
}
