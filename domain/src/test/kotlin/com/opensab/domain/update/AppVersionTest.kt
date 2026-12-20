package com.opensab.domain.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppVersionTest {

    @Test
    fun parsesStandardSemVerWithAndWithoutVPrefix() {
        assertEquals(AppVersion(1, 0, 2), AppVersion.parse("1.0.2"))
        assertEquals(AppVersion(1, 0, 2), AppVersion.parse("v1.0.2"))
        assertEquals(AppVersion(2, 14, 9), AppVersion.parse("V2.14.9"))
        assertEquals(AppVersion(0, 1, 0), AppVersion.parse("  v0.1.0  "))
    }

    @Test
    fun parsesPreReleaseAndIgnoresBuildMetadataInEquality() {
        val parsed = AppVersion.parse("v1.2.3-rc.1+build.42")
        assertEquals(AppVersion(1, 2, 3, "rc.1"), parsed)
        assertTrue(parsed!!.isPreRelease)
        assertEquals("1.2.3-rc.1", parsed.toString())
        assertEquals("v1.2.3-rc.1", parsed.tagName)

        val stableWithBuild = AppVersion.parse("1.2.3+20261220")
        assertEquals(AppVersion(1, 2, 3), stableWithBuild)
        assertFalse(stableWithBuild!!.isPreRelease)
    }

    @Test
    fun rejectsMalformedVersions() {
        val invalid = listOf(
            "",
            "   ",
            "1",
            "1.0",
            "1.0.2.3",
            "vv1.0.2",
            "1.0.-1",
            "-1.0.0",
            "1.a.0",
            "1.0.0-",
            "1.0.0+",
            "1.0.0-alpha..1",
            "1.0.0-alpha 1",
            "999999999999999.0.0",
            "01.0.0",
            "1.02.0",
            "1.0.03",
            "00.0.0",
            "1.0.0-01",
            "1.0.0-alpha.01",
        )
        for (raw in invalid) {
            assertNull("Expected null for '$raw'", AppVersion.parse(raw))
        }
    }

    @Test
    fun acceptsZeroSegmentsAlphanumericLeadingZerosAndBuildLeadingZeros() {
        assertEquals(AppVersion(0, 0, 0), AppVersion.parse("0.0.0"))
        assertEquals(AppVersion(1, 0, 0, "0"), AppVersion.parse("1.0.0-0"))
        assertEquals(AppVersion(1, 0, 0, "0a"), AppVersion.parse("1.0.0-0a"))
        assertEquals(AppVersion(1, 0, 0), AppVersion.parse("1.0.0+001"))
    }

    @Test
    fun ordersHyphenPrefixedNumericPreReleaseAsAlphanumericNotNegativeInteger() {
        val numericZero = AppVersion.parse("1.0.0-0")!!
        val numericOne = AppVersion.parse("1.0.0-1")!!
        val hyphenOne = AppVersion.parse("1.0.0--1")!!
        val hyphenTwo = AppVersion.parse("1.0.0--2")!!
        val alpha = AppVersion.parse("1.0.0-alpha")!!

        // Per SemVer 2.0.0, numeric identifiers have lower precedence than non-numeric identifiers,
        // and "-1" contains a hyphen so it is non-numeric (NOT the integer -1).
        assertTrue(numericZero < numericOne)
        assertTrue(numericOne < hyphenOne)
        assertTrue(hyphenOne < hyphenTwo)
        assertTrue(hyphenTwo < alpha)
    }

    @Test
    fun ordersMajorMinorAndPatchNumerically() {
        val v102 = AppVersion.parse("1.0.2")!!
        val v1010 = AppVersion.parse("1.0.10")!!
        val v110 = AppVersion.parse("1.1.0")!!
        val v200 = AppVersion.parse("2.0.0")!!

        assertTrue(v102 < v1010)
        assertTrue(v1010 < v110)
        assertTrue(v110 < v200)
        assertEquals(0, v102.compareTo(AppVersion(1, 0, 2)))
    }

    @Test
    fun ordersStableHigherThanPreReleaseOfSameCore() {
        val pre = AppVersion.parse("1.0.3-rc.1")!!
        val stable = AppVersion.parse("1.0.3")!!

        assertTrue(pre < stable)
        assertTrue(stable > pre)
    }

    @Test
    fun ordersPreReleaseIdentifiersPerSemVer() {
        val ordered = listOf(
            "1.0.0-alpha",
            "1.0.0-alpha.1",
            "1.0.0-alpha.beta",
            "1.0.0-beta",
            "1.0.0-beta.2",
            "1.0.0-beta.11",
            "1.0.0-rc.1",
            "1.0.0",
        ).map { AppVersion.parse(it)!! }

        for (i in 0 until ordered.lastIndex) {
            assertTrue(
                "Expected ${ordered[i]} < ${ordered[i + 1]}",
                ordered[i] < ordered[i + 1],
            )
            assertTrue(
                "Expected ${ordered[i + 1]} > ${ordered[i]}",
                ordered[i + 1] > ordered[i],
            )
        }
    }
}
