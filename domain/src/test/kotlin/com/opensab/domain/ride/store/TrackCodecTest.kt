package com.opensab.domain.ride.store

import com.opensab.domain.ride.Fix
import com.opensab.domain.ride.T0
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class TrackCodecTest {

    private fun hex(text: String): ByteArray =
        text.split(" ").filter { it.isNotBlank() }.map { it.toInt(16).toByte() }.toByteArray()

    private val goldenFix = Fix(
        timeMillis = T0,
        latitude = 42.5,
        longitude = -8.8,
        altitudeMeters = 12.34,
        altitudeIsMsl = true,
        speedMps = 13.89,
        bearingDegrees = 90.5,
        horizontalAccuracyMeters = 4.2,
        verticalAccuracyMeters = null,
        satellites = 9,
        pressureHpa = 1_013.2,
    )

    private val goldenRecord = hex(
        "c0 71 77 c5 9e 01 00 00 40 fc 54 19 00 3a c1 fa d2 04 00 00 " +
            "6d 05 5a 23 2a 00 ff ff 03 09 94 27"
    )

    private val goldenHeader = hex("4f 53 52 54 01 00 20 00 c0 71 77 c5 9e 01 00 00")

    @Test
    fun goldenRecordIsByteExact() {
        assertArrayEquals(goldenRecord, TrackCodec.encode(goldenFix))
    }

    @Test
    fun goldenHeaderIsByteExact() {
        assertArrayEquals(goldenHeader, TrackCodec.header(T0))
    }

    @Test
    fun goldenRecordDecodesToTheSameFix() {
        assertEquals(Track(T0, listOf(goldenFix)), TrackCodec.decode(goldenHeader + goldenRecord))
    }

    @Test
    fun everyAbsentFieldSurvivesTheRoundTrip() {
        val bare = Fix(timeMillis = T0, latitude = -33.8688, longitude = 151.2093)

        assertEquals(listOf(bare), TrackCodec.decode(TrackCodec.header(T0) + TrackCodec.encode(bare)).fixes)
    }

    @Test
    fun anAbsentAltitudeIsWrittenAsTheSentinel() {
        val bare = Fix(timeMillis = T0, latitude = 42.5, longitude = -8.8)

        assertArrayEquals(hex("00 00 00 80"), TrackCodec.encode(bare).copyOfRange(16, 20))
    }

    @Test
    fun aHalfWrittenLastRecordIsIgnored() {
        val bytes = goldenHeader + goldenRecord + goldenRecord.copyOf(7)

        assertEquals(1, TrackCodec.decode(bytes).fixes.size)
        assertEquals(16 + 32, TrackCodec.completeLength(bytes.size))
    }

    @Test(expected = UnsupportedTrackVersionException::class)
    fun anUnknownVersionIsRefused() {
        val header = goldenHeader.copyOf().also { it[4] = 2 }

        TrackCodec.decode(header + goldenRecord)
    }

    @Test(expected = InvalidTrackException::class)
    fun aFileWithoutTheMagicIsRefused() {
        TrackCodec.decode(ByteArray(48))
    }
}
