package com.opensab.domain.ride.store

import com.opensab.domain.ride.GnssRequest
import com.opensab.domain.ride.MarkerKind
import com.opensab.domain.ride.RideEvent
import com.opensab.domain.ride.T0
import com.opensab.domain.weather.WeatherConditionType
import com.opensab.domain.weather.WmoCaption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RideDocumentsTest {

    private val marker = RideEvent.Marker(T0, 42.5, -8.8, MarkerKind.CALL_INCOMING)
    private val weather = RideEvent.Weather(T0 + 1, null, null, 21.0, WeatherConditionType.CLEAR, WmoCaption.CLEAR, "Fisterra")
    private val sampling = RideEvent.SamplingChanged(T0 + 2, 42.5, -8.8, GnssRequest(10_000, 0.0, 10_000))

    @Test
    fun everyEventKindSurvivesItsLine() {
        listOf(marker, weather, sampling).forEach { event ->
            assertEquals(event, RideEventCodec.decodeLines(RideEventCodec.encodeLine(event)).events.single())
        }
    }

    @Test
    fun aLineHoldsNoNewline() {
        assertEquals(false, RideEventCodec.encodeLine(weather).contains('\n'))
    }

    @Test
    fun aCorruptLineIsSkippedAndCounted() {
        val text = listOf(marker, sampling).joinToString("\n") { RideEventCodec.encodeLine(it) }
            .replaceFirst("\n", "\n{\"type\":\"marker\",\"time\n")

        val decoded = RideEventCodec.decodeLines(text)

        assertEquals(listOf(marker, sampling), decoded.events)
        assertEquals(1, decoded.corruptLines)
    }

    @Test
    fun aRideDocumentWrittenBeforeAnyNewFieldStillReads() {
        val document = RideJson.decodeRide("""{"id":"r1","segmentIds":["s1"],"someFutureField":3}""")

        assertEquals("r1", document.id)
        assertEquals(listOf("s1"), document.segmentIds)
        assertEquals(false, document.favorite)
        assertNull(document.summary)
    }

    @Test
    fun aSegmentDocumentSurvivesTheRoundTrip() {
        val segment = SegmentDocument("s1", sessionId = 7, startMillis = T0, endMillis = T0 + 60_000, closeKind = CloseKind.TRUNCATED, closeReason = null, fixCount = 61)

        assertEquals(segment, RideJson.decodeSegment(RideJson.encodeSegment(segment)))
    }
}
