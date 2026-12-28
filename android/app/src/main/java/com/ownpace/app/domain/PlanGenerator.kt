package com.ownpace.app.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import kotlin.math.pow
import kotlin.math.roundToInt

enum class RaceDistance(val meters: Int, val minWeeks: Int) {
    FIVE_K(5_000, 4), TEN_K(10_000, 6), HALF(21_097, 8), MARATHON(42_195, 12)
}

/**
 * Builds a plan from a recent result: four days a week (Monday and Thursday easy,
 * Wednesday quality, Saturday long), every fourth week lighter and a taper before the race.
 */
object PlanGenerator {
    const val MAX_WEEKS = 24

    /** Riegel's formula: time expected at [meters] given a result at another distance. */
    fun predict(refMeters: Int, refSeconds: Int, meters: Int): Int =
        (refSeconds * (meters.toDouble() / refMeters).pow(1.06)).roundToInt()

    fun paces(reference: RaceDistance, seconds: Int, target: RaceDistance): Paces {
        fun paceAt(meters: Int) = predict(reference.meters, seconds, meters) * 1000.0 / meters
        return Paces(
            easy = (paceAt(RaceDistance.HALF.meters) * 1.22).roundToInt(),
            threshold = (paceAt(RaceDistance.TEN_K.meters) * 0.995).roundToInt(),
            interval = (paceAt(RaceDistance.FIVE_K.meters) * 0.97).roundToInt(),
            goal = paceAt(target.meters).roundToInt(),
        )
    }

    /** Whether a result is within what a runner can do: between 2:30 and 10:00 per kilometre. */
    fun isPlausible(reference: RaceDistance, seconds: Int): Boolean =
        seconds * 1000L / reference.meters in 150..600

    /** Training weeks between [today] and the race, counting the race week. */
    fun weeksUntil(today: LocalDate, raceDate: LocalDate): Int =
        ChronoUnit.WEEKS.between(firstMonday(today), monday(raceDate)).toInt() + 1

    private fun firstMonday(date: LocalDate) = date.with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY))
    private fun monday(date: LocalDate) = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    private class Volume(val easy: IntRange, val long: IntRange, val goalMeters: Int, val goalReps: IntRange)

    private fun volume(distance: RaceDistance) = when (distance) {
        RaceDistance.FIVE_K -> Volume(5..7, 8..12, 1000, 4..6)
        RaceDistance.TEN_K -> Volume(6..8, 10..16, 2000, 2..4)
        RaceDistance.HALF -> Volume(7..11, 12..20, 3000, 2..3)
        RaceDistance.MARATHON -> Volume(8..12, 16..32, 4000, 2..4)
    }

    /** A plan with only the race in it, to be filled in by hand with the runner's own paces. */
    fun blank(target: RaceDistance, raceDate: LocalDate, paces: Paces, name: String, today: LocalDate, id: Long): Plan {
        require(raceDate > today) { "Race in the past" }
        val available = ChronoUnit.WEEKS.between(monday(today), monday(raceDate)).toInt() + 1
        val weeks = minOf(available, MAX_WEEKS)
        val race = WorkoutSpec(Kind.RACE, paces.goal, target.meters).blocks(paces)
        return Plan(
            monday(raceDate).minusWeeks(weeks - 1L), weeks,
            listOf(Workout("p$id-$raceDate", raceDate, weeks, Kind.RACE, race)), name.trim(), paces,
        )
    }

    /** [id] tells the workouts of this plan apart from those of earlier ones. */
    fun generate(
        target: RaceDistance, raceDate: LocalDate, reference: RaceDistance, referenceSeconds: Int,
        name: String, today: LocalDate, id: Long,
    ): Plan {
        val available = weeksUntil(today, raceDate)
        require(available >= target.minWeeks) { "Not enough weeks: $available" }
        val weeks = minOf(available, MAX_WEEKS)
        val start = monday(raceDate).minusWeeks(weeks - 1L)
        val paces = paces(reference, referenceSeconds, target)
        val volume = volume(target)
        val hillPace = (paces.interval * 1.2).roundToInt()
        val workouts = mutableListOf<Workout>()

        fun add(week: Int, date: LocalDate, spec: WorkoutSpec) {
            workouts += Workout("p$id-$date", date, week, spec.kind, spec.blocks(paces))
        }

        for (index in 0 until weeks - 1) {
            val progress = if (weeks > 2) index / (weeks - 2.0) else 1.0
            val taper = index == weeks - 2
            val lighter = !taper && index % 4 == 3 && index < weeks - 3
            val load = when {
                taper -> 0.7
                lighter -> 0.8
                else -> 1.0
            }
            fun between(range: IntRange) = range.first + (range.last - range.first) * progress
            fun km(range: IntRange) = (between(range) * load).roundToInt() * 1000
            fun reps(range: IntRange) = (between(range) * load).roundToInt().coerceAtLeast(2)

            val monday = start.plusWeeks(index.toLong())
            val easy = WorkoutSpec(Kind.EASY, paces.easy, km(volume.easy))
            val quality = when (index % 4) {
                0 -> WorkoutSpec(Kind.HILLS, hillPace, 300, reps(6..12))
                1 -> if (target == RaceDistance.FIVE_K) {
                    WorkoutSpec(Kind.INTERVALS, paces.interval, 400, reps(8..12), 60)
                } else {
                    WorkoutSpec(Kind.INTERVALS, paces.interval, 800, reps(5..8), 90)
                }
                2 -> WorkoutSpec(Kind.THRESHOLD, paces.threshold, 2000, reps(2..4), 120)
                else -> WorkoutSpec(Kind.RACE_PACE, paces.goal, volume.goalMeters, reps(volume.goalReps), 120)
            }.copy(warmupMeters = 2000, cooldownMeters = 2000)
            val longMeters = km(volume.long)
            // Every other week, once the base is built, the long run ends at race pace.
            val finish = if (progress > 0.3 && index % 2 == 1 && load == 1.0) longMeters / 4000 * 1000 else 0

            add(index + 1, monday, easy)
            add(index + 1, monday.plusDays(2), quality)
            add(index + 1, monday.plusDays(3), easy)
            val saturday = monday.plusDays(5)
            if (ChronoUnit.DAYS.between(saturday, raceDate) >= 3) {
                add(index + 1, saturday, WorkoutSpec(Kind.LONG, paces.easy, longMeters, finishMeters = finish))
            }
        }

        // Race week: short and light, leaving the day before free.
        val last = start.plusWeeks(weeks - 1L)
        listOf(
            0L to WorkoutSpec(Kind.EASY, paces.easy, 5000),
            2L to WorkoutSpec(Kind.INTERVALS, paces.interval, 400, 4, 90, warmupMeters = 2000, cooldownMeters = 1000),
            3L to WorkoutSpec(Kind.EASY, paces.easy, 4000),
        ).forEach { (day, spec) ->
            val date = last.plusDays(day)
            if (ChronoUnit.DAYS.between(date, raceDate) >= 2) add(weeks, date, spec)
        }
        add(weeks, raceDate, WorkoutSpec(Kind.RACE, paces.goal, target.meters))

        return Plan(start, weeks, workouts, name.trim(), paces)
    }
}
