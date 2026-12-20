package com.opensab.domain.ai

import com.opensab.domain.settings.AppSettings
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiSettingsTest {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Test
    fun defaultsStayDisabledWithAllFeatureSubTogglesArmed() {
        val defaults = AiSettings()
        assertFalse(defaults.enabled)
        assertTrue(defaults.summarizeLongMessages)
        assertTrue(defaults.contextualQuickReplies)
        assertTrue(defaults.rideSummaries)
    }

    @Test
    fun emptyJsonDecodesToDefaultsForBackwardsCompatibility() {
        val decoded = json.decodeFromString(AppSettings.serializer(), "{}")
        assertEquals(AiSettings(), decoded.ai)
    }

    @Test
    fun roundTripPreservesCustomAiSettings() {
        val custom = AppSettings(
            ai = AiSettings(
                enabled = true,
                summarizeLongMessages = false,
                contextualQuickReplies = true,
                rideSummaries = false,
            )
        )
        val encoded = json.encodeToString(AppSettings.serializer(), custom)
        assertEquals(custom, json.decodeFromString(AppSettings.serializer(), encoded))
    }
}
