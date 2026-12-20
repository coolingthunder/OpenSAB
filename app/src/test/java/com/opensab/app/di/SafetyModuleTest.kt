package com.opensab.app.di

import com.opensab.app.source.weather.AndroidLocationSource
import com.opensab.domain.weather.GeoPosition
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SafetyModuleTest {

    @Test
    fun acceptsFreshCachedFixWithoutFallingBackToActiveLookup() = runBlocking {
        val now = 1_700_000_000_000L
        var activeLookupCalls = 0
        val freshFix = SafetyModule.CachedLocationFix(
            latitude = 42.2328,
            longitude = -8.7226,
            timestampMillis = now - 2 * 60_000L,
        )

        val result = SafetyModule.resolveSosPosition(
            cachedFixes = { listOf(freshFix) },
            activeFreshPosition = {
                activeLookupCalls++
                GeoPosition(1.0, 2.0, null, timestampMillis = now)
            },
            nowMillis = { now },
        )

        assertEquals(42.2328 to -8.7226, result)
        assertEquals(0, activeLookupCalls)
    }

    @Test
    fun rejectsExpiredCachedFixAndReturnsNullWhenNoFreshActiveFixExists() = runBlocking {
        val now = 1_700_000_000_000L
        val expiredFix = SafetyModule.CachedLocationFix(
            latitude = 40.4168,
            longitude = -3.7038,
            timestampMillis = now - SafetyModule.MAX_SOS_FIX_AGE_MILLIS - 1L,
        )

        val result = SafetyModule.resolveSosPosition(
            cachedFixes = { listOf(expiredFix) },
            activeFreshPosition = { null },
            nowMillis = { now },
        )

        assertNull("Expired cached fix must not be attached to SOS SMS", result)
    }

    @Test
    fun rejectsExpiredCachedFixAndUsesFreshActiveFixWhenAvailable() = runBlocking {
        val now = 1_700_000_000_000L
        val expiredFix = SafetyModule.CachedLocationFix(
            latitude = 40.4168,
            longitude = -3.7038,
            timestampMillis = now - 60 * 60_000L,
        )
        var requestedMaxAge: Long? = null

        val result = SafetyModule.resolveSosPosition(
            cachedFixes = { listOf(expiredFix) },
            activeFreshPosition = { maxAge ->
                requestedMaxAge = maxAge
                GeoPosition(42.2328, -8.7226, locality = null, timestampMillis = now - 5_000L)
            },
            nowMillis = { now },
        )

        assertEquals(SafetyModule.MAX_SOS_FIX_AGE_MILLIS, requestedMaxAge)
        assertEquals(42.2328 to -8.7226, result)
    }

    @Test
    fun rejectsExpiredActiveFixTimestampToo() = runBlocking {
        val now = 1_700_000_000_000L

        val result = SafetyModule.resolveSosPosition(
            cachedFixes = { emptyList() },
            activeFreshPosition = {
                GeoPosition(
                    latitude = 40.4168,
                    longitude = -3.7038,
                    locality = null,
                    timestampMillis = now - SafetyModule.MAX_SOS_FIX_AGE_MILLIS - 5_000L,
                )
            },
            nowMillis = { now },
        )

        assertNull("Stale active fix must be discarded for SOS", result)
    }

    @Test
    fun picksFreshestValidCachedFixAndIgnoresUninitializedOrExpiredFixes() {
        val now = 1_700_000_000_000L
        val fixes = listOf(
            SafetyModule.CachedLocationFix(10.0, 10.0, timestampMillis = 0L),
            SafetyModule.CachedLocationFix(20.0, 20.0, timestampMillis = now - SafetyModule.MAX_SOS_FIX_AGE_MILLIS - 1_000L),
            SafetyModule.CachedLocationFix(30.0, 30.0, timestampMillis = now - 4 * 60_000L),
            SafetyModule.CachedLocationFix(42.0, -8.0, timestampMillis = now - 30_000L),
        )

        assertEquals(42.0 to -8.0, SafetyModule.selectFreshCachedFix(fixes, nowMillis = now))
    }

    @Test
    fun locationFreshnessHelperEnforcesMaxAgeBoundaries() {
        val now = 1_700_000_000_000L
        val maxAge = SafetyModule.MAX_SOS_FIX_AGE_MILLIS

        assertTrue(AndroidLocationSource.isWithinMaxAge(now, now, maxAge))
        assertTrue(AndroidLocationSource.isWithinMaxAge(now - maxAge, now, maxAge))
        assertFalse(AndroidLocationSource.isWithinMaxAge(now - maxAge - 1L, now, maxAge))
        assertFalse(AndroidLocationSource.isWithinMaxAge(0L, now, maxAge))
        assertFalse(AndroidLocationSource.isWithinMaxAge(now + 120_000L, now, maxAge))
    }
}
