package com.ownpace.app.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

enum class Kind { EASY, INTERVALS, HILLS, THRESHOLD, RACE_PACE, LONG, RACE }

enum class StepType {
    WARMUP, FAST, JOG, COOLDOWN, EASY, LONG, RACE, THRESHOLD, GOAL, UPHILL, DOWNHILL, REST;

    /** Hills are run by effort: they have no target pace. */
    val byEffort: Boolean get() = this == UPHILL || this == DOWNHILL
}



/** Paces in seconds per kilometre. */
data class Step(
    val type: StepType, val meters: Int, val pace: Int, val fastest: Int, val slowest: Int,
    /** Seconds of walking rest; only for REST steps, which add no distance. */
    val rest: Int = 0,
) {
    val seconds: Int get() = if (type == StepType.REST) rest else (meters * pace / 1000.0).roundToInt()
}

enum class Section { WARMUP, MAIN, COOLDOWN }

data class Block(val section: Section, val steps: List<Step>, val repeats: Int = 1)

data class Workout(
    /** Stable identifier: the originally planned date. */
    val id: String,
    val date: LocalDate,
    val week: Int,
    val kind: Kind,
    val blocks: List<Block>,
) {
    /** Every step in order, with repeats unrolled. */
    val steps: List<Step> get() = blocks.flatMap { b -> List(b.repeats) { b.steps }.flatten() }
    val meters: Int get() = steps.sumOf { it.meters }
    val seconds: Int get() = steps.sumOf { it.seconds }
    /** Pace of the first main step; null for hills. */
    val mainPace: Int? get() {
        // In runs with a faster finish the easy opening pace leads, not the fast section.
        val block = if (kind == Kind.LONG || kind == Kind.EASY) blocks.firstOrNull()
        else blocks.firstOrNull { it.section == Section.MAIN }
        return block?.steps?.first()?.takeUnless { it.type.byEffort }?.pace
    }
    val intervals: Block? get() = blocks.firstOrNull { it.repeats > 1 }
}

/** What the plan was built from, kept so it can be changed later. */
data class PlanSettings(
    val target: RaceDistance,
    val raceDate: LocalDate,
    val reference: RaceDistance,
    val referenceSeconds: Int,
    /** The day training starts. */
    val from: LocalDate,
    val available: Set<DayOfWeek>,
    val longRun: DayOfWeek,
    val runs: Int,
    val fitness: Fitness,
    /** Since when the weekly and longest distances, and the recent result, count. */
    val volumeSince: LocalDate = from,
    val markSince: LocalDate = from,
)

/** Training paces in seconds per kilometre; [goal] is the race pace. */
data class Paces(val easy: Int, val threshold: Int, val interval: Int, val goal: Int)

data class Plan(
    val start: LocalDate,
    val weeks: Int,
    val workouts: List<Workout>,
    val name: String = "",
    val paces: Paces? = null,
    /** The race course; own plans have none. */
    val course: Course? = null,
    /** Plans made before they were stored have none. */
    val settings: PlanSettings? = null,
) {
    val isEmpty: Boolean get() = workouts.isEmpty()
    val raceDate: LocalDate? get() = workouts.firstOrNull { it.kind == Kind.RACE }?.date

    /** Week (from 1) of a date, clamped to the plan's weeks. */
    fun weekOf(date: LocalDate): Int =
        (Math.floorDiv(ChronoUnit.DAYS.between(start, date), 7L).toInt() + 1).coerceIn(1, maxOf(weeks, 1))

    fun weekStart(week: Int): LocalDate = start.plusWeeks(week - 1L)
    fun inWeek(week: Int): List<Workout> = workouts.filter { it.week == week }.sortedBy { it.date }
    fun on(date: LocalDate): Workout? = workouts.firstOrNull { it.date == date }
    fun nextAfter(date: LocalDate): Workout? = workouts.filter { it.date > date }.minByOrNull { it.date }

    /** Adds a workout, or replaces the one with the same id. */
    fun withWorkout(workout: Workout): Plan =
        copy(workouts = (workouts.filter { it.id != workout.id } + workout).sortedBy { it.date })

    fun without(id: String): Plan = copy(workouts = workouts.filter { it.id != id })

    /** Repeats a week's workouts on the free days of the next one, before the race. */
    fun copyWeek(week: Int, id: Long): Plan {
        val race = raceDate
        val copies = inWeek(week).filter { it.kind != Kind.RACE }.mapNotNull { original ->
            val date = original.date.plusWeeks(1)
            if (on(date) != null || (race != null && date >= race)) null
            else original.copy(id = "p$id-$date", date = date, week = week + 1)
        }
        return copy(workouts = (workouts + copies).sortedBy { it.date })
    }

    /** Applies the workouts moved to another day (id -> new date). */
    fun withMoves(moves: Map<String, LocalDate>): Plan =
        copy(workouts = workouts.map { w -> moves[w.id]?.let { w.copy(date = it) } ?: w })

    /** Changes needed to move a workout to another day; if taken, the two swap. */
    fun movesFor(id: String, date: LocalDate): Map<String, LocalDate> {
        val workout = workouts.first { it.id == id }
        val other = on(date)?.takeIf { it.id != id }
        return buildMap {
            put(id, date)
            if (other != null) put(other.id, workout.date)
        }
    }

    /** Free days of the same week a workout can be moved to. */
    fun freeDaysFor(workout: Workout): List<LocalDate> =
        (0L..6L).map { weekStart(workout.week).plusDays(it) }.filter { on(it) == null }
}
