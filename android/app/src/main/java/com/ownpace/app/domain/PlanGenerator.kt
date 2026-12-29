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

/** The weekdays the runner trains on, one of them for the long run. */
data class TrainingDays(val days: Set<DayOfWeek>, val longRun: DayOfWeek) {
    init {
        require(days.size in MIN..MAX) { "Between $MIN and $MAX days: ${days.size}" }
        require(longRun in days) { "The long run must be on a training day" }
    }

    /** The hard session goes on the day furthest from the long run, counting around the week. */
    val quality: DayOfWeek = days.filter { it != longRun }.sorted().maxBy {
        val apart = Math.floorMod(it.value - longRun.value, 7)
        minOf(apart, 7 - apart)
    }

    companion object {
        const val MIN = 2
        const val MAX = 7
        /**
         * [count] of the [available] days, the long run one of them, as evenly spaced
         * around the week as they allow.
         */
        fun spread(available: Set<DayOfWeek>, longRun: DayOfWeek, count: Int): TrainingDays {
            fun choose(from: List<DayOfWeek>, n: Int): List<List<DayOfWeek>> = when {
                n == 0 -> listOf(emptyList())
                from.size < n -> emptyList()
                else -> choose(from.drop(1), n - 1).map { listOf(from.first()) + it } + choose(from.drop(1), n)
            }
            // The squares of the gaps between runs add up to least when the gaps are alike.
            fun unevenness(days: List<DayOfWeek>): Int {
                val values = days.map { it.value }.sorted()
                return (values + (values.first() + 7)).zipWithNext { a, b -> (b - a) * (b - a) }.sum()
            }
            val others = choose((available - longRun).sorted(), count - 1).map { it + longRun }
            return TrainingDays(others.minBy(::unevenness).toSet(), longRun)
        }

        val DEFAULT = TrainingDays(
            setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.SATURDAY),
            DayOfWeek.SATURDAY,
        )
    }
}

/** What the runner says about their current training. Every answer is optional. */
data class Fitness(
    val weeklyKm: Int? = null,
    val longestKm: Int? = null,
    val goalSeconds: Int? = null,
    val injured: Boolean = false,
)

/**
 * Builds a plan from a recent result on the runner's days: one long run, one hard session
 * and the rest easy, with every fourth week lighter and a taper before the race.
 */
object PlanGenerator {
    const val MAX_WEEKS = 24
    private const val QUALITY_KM = 7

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

    /** Calendar weeks from the one training starts in to race week, both included. */
    fun weeksUntil(from: LocalDate, raceDate: LocalDate): Int =
        ChronoUnit.WEEKS.between(monday(from), monday(raceDate)).toInt() + 1

    /** The start offered by default: the next Monday, or today if it is one. */
    fun defaultStart(today: LocalDate): LocalDate = today.with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY))
    private fun monday(date: LocalDate) = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    private class Volume(val easy: IntRange, val long: IntRange, val goalMeters: Int, val goalReps: IntRange)

    private fun volume(distance: RaceDistance) = when (distance) {
        RaceDistance.FIVE_K -> Volume(5..7, 8..12, 1000, 4..6)
        RaceDistance.TEN_K -> Volume(6..8, 10..16, 2000, 2..4)
        RaceDistance.HALF -> Volume(7..11, 12..20, 3000, 2..3)
        RaceDistance.MARATHON -> Volume(8..12, 16..32, 4000, 2..4)
    }

    /** A plan with only the race in it, to be filled in by hand with the runner's own paces. */
    fun blank(target: RaceDistance, raceDate: LocalDate, paces: Paces, name: String, from: LocalDate, id: Long): Plan {
        require(raceDate > from) { "Race in the past" }
        val available = weeksUntil(from, raceDate)
        val weeks = minOf(available, MAX_WEEKS)
        val race = WorkoutSpec(Kind.RACE, paces.goal, target.meters).blocks(paces)
        return Plan(
            monday(raceDate).minusWeeks(weeks - 1L), weeks,
            listOf(Workout("p$id-$raceDate", raceDate, weeks, Kind.RACE, race)), name.trim(), paces,
        )
    }

    /** Nothing is planned before [from]. [id] tells these workouts apart from those of earlier plans. */
    fun generate(
        target: RaceDistance, raceDate: LocalDate, reference: RaceDistance, referenceSeconds: Int,
        name: String, from: LocalDate, id: Long, training: TrainingDays = TrainingDays.DEFAULT,
        fitness: Fitness = Fitness(), course: Course = Course.custom(Terrain.FLAT),
    ): Plan {
        val available = weeksUntil(from, raceDate)
        require(available >= target.minWeeks) { "Not enough weeks: $available" }
        val weeks = minOf(available, MAX_WEEKS)
        val start = monday(raceDate).minusWeeks(weeks - 1L)
        // Training paces come from the recent result. The goal is a race-day time, so on
        // a hilly course the flat pace to train at is faster than the race itself.
        val paces = paces(reference, referenceSeconds, target).let { current ->
            val goal = fitness.goalSeconds ?: return@let current
            current.copy(goal = (goal / course.hill * 1000 / target.meters).roundToInt())
        }
        val racePace = (paces.goal * course.hill).roundToInt()
        val hillMeters = if (course.terrain == Terrain.HILLY) 400 else 300
        val volume = volume(target)
        // How the easy and long runs compare with what the runner already does in a week.
        val usual = (training.days.size - 2) * volume.easy.first + volume.long.first
        val start0 = fitness.weeklyKm
            ?.let { ((it - QUALITY_KM) / usual.toDouble()).coerceIn(0.6, 1.3) } ?: 1.0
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
            // A runner below the plan's volume builds up to it; one above keeps their extra.
            val level = if (start0 < 1.0) start0 + (1.0 - start0) * progress else start0
            val care = if (fitness.injured) 0.85 else 1.0
            fun km(range: IntRange) = (between(range) * load * level * care).roundToInt().coerceAtLeast(3) * 1000
            fun reps(range: IntRange) = (between(range) * load).roundToInt().coerceAtLeast(2)

            val monday = start.plusWeeks(index.toLong())
            val easy = WorkoutSpec(Kind.EASY, paces.easy, km(volume.easy))
            // A hilly race brings hills every other week instead of every fourth.
            val hills = index % 4 == 0 || index % 4 == 2 && course.terrain != Terrain.FLAT
            val quality = when (if (hills) 0 else index % 4) {
                // Hills are the hardest on a sore leg.
                0 -> if (fitness.injured) easy else WorkoutSpec(Kind.HILLS, hillPace, hillMeters, reps(6..12))
                1 -> if (target == RaceDistance.FIVE_K) {
                    WorkoutSpec(Kind.INTERVALS, paces.interval, 400, reps(8..12), 60)
                } else {
                    WorkoutSpec(Kind.INTERVALS, paces.interval, 800, reps(5..8), 90)
                }
                2 -> WorkoutSpec(Kind.THRESHOLD, paces.threshold, 2000, reps(2..4), 120)
                else -> WorkoutSpec(Kind.RACE_PACE, paces.goal, volume.goalMeters, reps(volume.goalReps), 120)
            }.let { if (it.kind == Kind.EASY) it else it.copy(warmupMeters = 2000, cooldownMeters = 2000) }
            // The long run grows from the longest one already done, about 2 km a week.
            val longest = fitness.longestKm?.let { (it + 2 * (index + 1)).coerceAtLeast(5) * 1000 }
            val longMeters = minOf(km(volume.long), longest ?: Int.MAX_VALUE)
            // Every other week, once the base is built, the long run ends at race pace.
            val finish = if (progress > 0.3 && index % 2 == 1 && load == 1.0) longMeters / 4000 * 1000 else 0

            val long = WorkoutSpec(Kind.LONG, paces.easy, longMeters, finishMeters = finish)
            for (day in training.days.sorted()) {
                val date = monday.plusDays(day.value - 1L)
                val spec = when (day) {
                    training.longRun -> long
                    training.quality -> quality
                    else -> easy
                }
                // Nothing the day before the race, and no long run in the two days before that.
                if (ChronoUnit.DAYS.between(date, raceDate) >= if (day == training.longRun) 3 else 2) {
                    add(index + 1, date, spec)
                }
            }
        }

        // Race week: short and light, leaving the day before free.
        val last = start.plusWeeks(weeks - 1L)
        var easyRuns = 0
        for (day in training.days.filter { it != training.longRun }.sorted()) {
            val date = last.plusDays(day.value - 1L)
            val spec = if (day == training.quality) {
                WorkoutSpec(Kind.INTERVALS, paces.interval, 400, 4, 90, warmupMeters = 2000, cooldownMeters = 1000)
            } else {
                WorkoutSpec(Kind.EASY, paces.easy, if (easyRuns++ == 0) 5000 else 4000)
            }
            if (ChronoUnit.DAYS.between(date, raceDate) >= 2) add(weeks, date, spec)
        }
        add(weeks, raceDate, WorkoutSpec(Kind.RACE, racePace, target.meters))

        return Plan(start, weeks, workouts.filter { it.date >= from }, name.trim(), paces, course)
    }
}
