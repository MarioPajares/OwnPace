package com.ownpace.app.domain

import kotlin.math.roundToInt

enum class Terrain { FLAT, MODERATE, HILLY }

/**
 * What the race course does to the time. Each factor multiplies the time of a flat,
 * sea-level race.
 */
data class Course(
    val terrain: Terrain,
    val climbPerKm: Int,
    val hill: Double = 1.0,
    val altitude: Double = 1.0,
) {
    val factor: Double get() = hill * altitude

    companion object {
        /** A race the calendar does not have: only how hilly the runner says it is. */
        fun custom(terrain: Terrain) = when (terrain) {
            Terrain.FLAT -> Course(terrain, 2)
            Terrain.MODERATE -> Course(terrain, 6, hill = 1.02)
            Terrain.HILLY -> Course(terrain, 10, hill = 1.04)
        }

        fun terrain(climbPerKm: Double) = when {
            climbPerKm < 4 -> Terrain.FLAT
            climbPerKm <= 8 -> Terrain.MODERATE
            else -> Terrain.HILLY
        }

        /** [heights] are metres evenly spaced from start to finish. */
        fun of(heights: List<Float>, meters: Int): Course {
            val segment = meters.toDouble() / (heights.size - 1)
            val rises = heights.zipWithNext { a, b -> (b - a).toDouble() }
            val climbPerKm = rises.filter { it > 0 }.sum() / (meters / 1000.0)
            val mean = heights.average()
            return Course(
                terrain(climbPerKm),
                climbPerKm.roundToInt(),
                hill = rises.map { slopeFactor(it / segment) }.average(),
                altitude = 1 + 0.015 * maxOf(0.0, mean - 1000) / 500,
            )
        }

        /** Energy cost of running a slope compared with the flat (Minetti, 2002). */
        private fun slopeFactor(slope: Double): Double {
            val i = slope.coerceIn(-0.15, 0.15)
            val cost = 155.4 * i * i * i * i * i - 30.4 * i * i * i * i - 43.3 * i * i * i + 46.3 * i * i + 19.5 * i + 3.6
            val factor = cost / 3.6
            // Braking costs too, so only half of the theoretical downhill saving counts.
            return if (factor >= 1) factor else 1 - (1 - factor) / 2
        }
    }
}
