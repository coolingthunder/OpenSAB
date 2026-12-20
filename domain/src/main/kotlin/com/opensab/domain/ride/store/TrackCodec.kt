package com.opensab.domain.ride.store

import com.opensab.domain.ride.Fix
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** A decoded `track.bin`: when it was created and its fixes, in file order. */
data class Track(val createdMillis: Long, val fixes: List<Fix>)

class UnsupportedTrackVersionException(val version: Int) : IllegalStateException("Unsupported track version $version")

class InvalidTrackException(message: String) : IllegalStateException(message)

/**
 * `track.bin` version 1, little-endian: a 16-byte header (`OSRT`, version, record size, creation
 * time) and fixed 32-byte records. An absent field is a sentinel, never a zero.
 */
object TrackCodec {

    const val VERSION = 1
    const val HEADER_SIZE = 16
    const val RECORD_SIZE = 32
    private val MAGIC = byteArrayOf('O'.code.toByte(), 'S'.code.toByte(), 'R'.code.toByte(), 'T'.code.toByte())

    private const val NO_ALTITUDE = Int.MIN_VALUE
    private const val NO_U16 = 0xFFFF
    private const val NO_U8 = 0xFF
    private const val FLAG_MSL = 0x01
    private const val FLAG_DOPPLER = 0x02

    fun header(createdMillis: Long): ByteArray = buffer(HEADER_SIZE)
        .put(MAGIC)
        .putShort(VERSION.toShort())
        .putShort(RECORD_SIZE.toShort())
        .putLong(createdMillis)
        .array()

    fun encode(fix: Fix): ByteArray {
        var flags = 0
        if (fix.altitudeMeters != null && fix.altitudeIsMsl) flags = flags or FLAG_MSL
        if (fix.speedMps != null) flags = flags or FLAG_DOPPLER
        return buffer(RECORD_SIZE)
            .putLong(fix.timeMillis)
            .putInt((fix.latitude * 1e7).roundToLong().toInt())
            .putInt((fix.longitude * 1e7).roundToLong().toInt())
            .putInt(fix.altitudeMeters?.let { (it * 100).roundToInt() } ?: NO_ALTITUDE)
            .putShort(u16(fix.speedMps, 100.0))
            .putShort(u16(fix.bearingDegrees, 100.0))
            .putShort(u16(fix.horizontalAccuracyMeters, 10.0))
            .putShort(u16(fix.verticalAccuracyMeters, 10.0))
            .put(flags.toByte())
            .put((fix.satellites?.coerceIn(0, NO_U8 - 1) ?: NO_U8).toByte())
            .putShort(u16(fix.pressureHpa, 10.0))
            .array()
    }

    /** The bytes of whole records: what is left over is a record cut by the death of the process. */
    fun completeLength(size: Int): Int =
        if (size < HEADER_SIZE) size else HEADER_SIZE + (size - HEADER_SIZE) / RECORD_SIZE * RECORD_SIZE

    fun decode(bytes: ByteArray): Track {
        if (bytes.size < HEADER_SIZE || !bytes.copyOfRange(0, 4).contentEquals(MAGIC)) {
            throw InvalidTrackException("Not a ride track")
        }
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        buffer.position(4)
        val version = buffer.short.toInt() and 0xFFFF
        if (version != VERSION) throw UnsupportedTrackVersionException(version)
        val recordSize = buffer.short.toInt() and 0xFFFF
        if (recordSize != RECORD_SIZE) throw InvalidTrackException("Record size $recordSize")
        val created = buffer.long
        val count = (bytes.size - HEADER_SIZE) / RECORD_SIZE
        return Track(created, List(count) { readFix(buffer) })
    }

    private fun readFix(buffer: ByteBuffer): Fix {
        val time = buffer.long
        val latitude = buffer.int / 1e7
        val longitude = buffer.int / 1e7
        val altitude = buffer.int.takeUnless { it == NO_ALTITUDE }?.let { it / 100.0 }
        val speed = readU16(buffer, 100.0)
        val bearing = readU16(buffer, 100.0)
        val horizontal = readU16(buffer, 10.0)
        val vertical = readU16(buffer, 10.0)
        val flags = buffer.get().toInt() and 0xFF
        val satellites = (buffer.get().toInt() and 0xFF).takeUnless { it == NO_U8 }
        val pressure = readU16(buffer, 10.0)
        return Fix(
            timeMillis = time,
            latitude = latitude,
            longitude = longitude,
            altitudeMeters = altitude,
            altitudeIsMsl = altitude != null && flags and FLAG_MSL != 0,
            speedMps = speed,
            bearingDegrees = bearing,
            horizontalAccuracyMeters = horizontal,
            verticalAccuracyMeters = vertical,
            satellites = satellites,
            pressureHpa = pressure,
        )
    }

    private fun u16(value: Double?, scale: Double): Short =
        (value?.let { (it * scale).roundToInt().coerceIn(0, NO_U16 - 1) } ?: NO_U16).toShort()

    private fun readU16(buffer: ByteBuffer, scale: Double): Double? =
        (buffer.short.toInt() and 0xFFFF).takeUnless { it == NO_U16 }?.let { it / scale }

    private fun buffer(size: Int): ByteBuffer = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN)
}
