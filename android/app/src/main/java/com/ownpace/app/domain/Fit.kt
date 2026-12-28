package com.ownpace.app.domain

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

data class Lap(val meters: Int, val seconds: Int, val heartRate: Int?)

data class FitRun(
    /** Start in seconds since 1970 (UTC). */
    val startedAt: Long,
    val meters: Int,
    /** Moving time, without pauses. */
    val seconds: Int,
    val avgHeartRate: Int?,
    val maxHeartRate: Int?,
    val ascent: Int?,
    val laps: List<Lap>,
)

class FitException(val notARun: Boolean = false) : Exception()

/** Minimal FIT activity reader: session and lap messages only. */
object Fit {
    private const val EPOCH = 631_065_600L
    private const val SESSION = 18
    private const val LAP = 19

    private class Field(val number: Int, val size: Int)
    private class Definition(val message: Int, val order: ByteOrder, val fields: List<Field>, val extra: Int)

    fun parse(bytes: ByteArray): FitRun = try {
        read(bytes)
    } catch (e: IndexOutOfBoundsException) {
        throw FitException()
    }

    private fun read(bytes: ByteArray): FitRun {
        fun byte(i: Int) = bytes[i].toInt() and 0xFF
        val header = byte(0)
        if (header < 12 || String(bytes, 8, 4) != ".FIT") throw FitException()
        val dataSize = ByteBuffer.wrap(bytes, 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
        val end = header + dataSize
        if (dataSize <= 0 || end > bytes.size) throw FitException()

        val definitions = HashMap<Int, Definition>()
        val sessions = mutableListOf<Map<Int, Long>>()
        val laps = mutableListOf<Map<Int, Long>>()
        var p = header
        while (p < end) {
            val h = byte(p++)
            val compressed = h and 0x80 != 0
            if (!compressed && h and 0x40 != 0) {
                val order = if (byte(p + 1) == 1) ByteOrder.BIG_ENDIAN else ByteOrder.LITTLE_ENDIAN
                val message = ByteBuffer.wrap(bytes, p + 2, 2).order(order).short.toInt() and 0xFFFF
                val count = byte(p + 4)
                p += 5
                val fields = List(count) { Field(byte(p + 3 * it), byte(p + 3 * it + 1)) }
                p += 3 * count
                var extra = 0
                if (h and 0x20 != 0) { // developer fields: only their size matters
                    val developer = byte(p++)
                    repeat(developer) { extra += byte(p + 3 * it + 1) }
                    p += 3 * developer
                }
                definitions[h and 0x0F] = Definition(message, order, fields, extra)
                continue
            }
            val local = if (compressed) (h shr 5) and 0x03 else h and 0x0F
            val definition = definitions[local] ?: throw FitException()
            val wanted = definition.message == SESSION || definition.message == LAP
            val values = HashMap<Int, Long>()
            for (field in definition.fields) {
                if (wanted) number(bytes, p, field.size, definition.order)?.let { values[field.number] = it }
                p += field.size
            }
            p += definition.extra
            if (definition.message == SESSION) sessions += values
            if (definition.message == LAP) laps += values
        }
        return toRun(sessions, laps)
    }

    /** Unsigned integer; null when the device marks it invalid (all ones). */
    private fun number(bytes: ByteArray, at: Int, size: Int, order: ByteOrder): Long? {
        val buffer = ByteBuffer.wrap(bytes, at, size).order(order)
        return when (size) {
            1 -> (buffer.get().toLong() and 0xFF).takeIf { it != 0xFFL }
            2 -> (buffer.short.toLong() and 0xFFFF).takeIf { it != 0xFFFFL }
            4 -> (buffer.int.toLong() and 0xFFFFFFFFL).takeIf { it != 0xFFFFFFFFL }
            else -> null
        }
    }

    private fun toRun(sessions: List<Map<Int, Long>>, laps: List<Map<Int, Long>>): FitRun {
        val session = sessions.firstOrNull() ?: throw FitException()
        if (session[5] != 1L) throw FitException(notARun = true)
        // Times in milliseconds and distances in centimetres.
        fun meters(m: Map<Int, Long>) = m[9]?.let { (it / 100.0).roundToInt() }
        fun seconds(m: Map<Int, Long>) = (m[8] ?: m[7])?.let { (it / 1000.0).roundToInt() }
        val start = session[2] ?: throw FitException()
        val distance = meters(session)?.takeIf { it > 0 } ?: throw FitException()
        val time = seconds(session)?.takeIf { it > 0 } ?: throw FitException()
        return FitRun(
            startedAt = start + EPOCH,
            meters = distance,
            seconds = time,
            avgHeartRate = session[16]?.toInt(),
            maxHeartRate = session[17]?.toInt(),
            ascent = session[22]?.toInt(),
            laps = laps.mapNotNull { lap ->
                Lap(meters(lap) ?: return@mapNotNull null, seconds(lap) ?: return@mapNotNull null, lap[15]?.toInt())
            },
        )
    }

    fun encodeLaps(laps: List<Lap>): String = laps.joinToString(";") { "${it.meters},${it.seconds},${it.heartRate ?: ""}" }

    fun decodeLaps(text: String): List<Lap> = text.split(";").filter { it.isNotEmpty() }.map {
        val (meters, seconds, heartRate) = it.split(",")
        Lap(meters.toInt(), seconds.toInt(), heartRate.toIntOrNull())
    }
}
