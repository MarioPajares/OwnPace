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

/** The training weeks before race week go through these in order. */
enum class Phase { BASE, BUILD, SPECIFIC, TAPER }

/**
 * Builds a plan from a recent result on the runner's days: a long run, one or two hard
 * sessions and the rest easy, in phases, with every fourth week lighter and a taper.
 */
object PlanGenerator {
    const val MAX_WEEKS = 24
    private const val QUALITY_KM = 7

    /** Riegel's formula: time expected at [meters] given a result at another distance. */
    fun predict(refMeters: Int, refSeconds: Int, meters: Int, exponent: Double = 1.06): Int =
        (refSeconds * (meters.toDouble() / refMeters).pow(exponent)).roundToInt()

    /**
     * Marathon from one shorter result and the usual weekly volume: model 1 of Vickers and Vertosick (2016),
     * https://doi.org/10.1186/s13102-016-0052-y. Riegel alone is too optimistic at this distance.
     */
    private fun vickers(refMeters: Int, refSeconds: Int, weeklyKm: Int): Int {
        val meters = RaceDistance.MARATHON.meters
        val riegelSpeed = meters.toDouble() / predict(refMeters, refSeconds, meters, 1.07)
        val tensOfMiles = weeklyKm / 1.609344 / 10
        return (meters / (0.16018617 + 0.83076202 * riegelSpeed + 0.06423826 * tensOfMiles)).roundToInt()
    }

    /** Today's flat time at the race distance. Without the weekly volume a marathon is guessed with caution. */
    fun current(reference: RaceDistance, seconds: Int, target: RaceDistance, weeklyKm: Int? = null): Int {
        if (target != RaceDistance.MARATHON || reference == target) {
            return predict(reference.meters, seconds, target.meters)
        }
        return if (weeklyKm != null && weeklyKm > 0) vickers(reference.meters, seconds, weeklyKm)
        else predict(reference.meters, seconds, target.meters, 1.08)
    }

    /** Largest share of the time it is realistic to gain: 0.4 % a week, up to 5 %. */
    fun improvement(weeks: Int): Double = minOf(0.05, 0.004 * weeks.coerceAtLeast(0))

    /** Training paces after gaining [gain], a share of the current time; the race pace stays. */
    fun faster(paces: Paces, gain: Double): Paces {
        fun pace(seconds: Int) = (seconds * (1 - gain)).roundToInt()
        return paces.copy(easy = pace(paces.easy), threshold = pace(paces.threshold), interval = pace(paces.interval))
    }

    /** Share of the whole improvement that the paces of a phase already ask for. */
    private fun reached(phase: Phase) = when (phase) {
        Phase.BASE -> 0.0
        Phase.BUILD -> 0.5
        Phase.SPECIFIC, Phase.TAPER -> 1.0
    }

    /** Fastest realistic time on race day, with the course counted. */
    fun bestTime(current: Int, weeks: Int, course: Course): Int =
        (current * (1 - improvement(minOf(weeks, MAX_WEEKS))) * course.factor).roundToInt()

    fun paces(reference: RaceDistance, seconds: Int, target: RaceDistance, weeklyKm: Int? = null): Paces {
        fun paceAt(meters: Int) = predict(reference.meters, seconds, meters) * 1000.0 / meters
        return Paces(
            easy = (paceAt(RaceDistance.HALF.meters) * 1.22).roundToInt(),
            threshold = (paceAt(RaceDistance.TEN_K.meters) * 0.995).roundToInt(),
            interval = (paceAt(RaceDistance.FIVE_K.meters) * 0.97).roundToInt(),
            goal = (current(reference, seconds, target, weeklyKm) * 1000.0 / target.meters).roundToInt(),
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

    /** The plan for [settings]. */
    fun build(settings: PlanSettings, name: String, course: Course, id: Long): Plan = with(settings) {
        val training = TrainingDays.spread(available, longRun, runs)
        generate(
            target, raceDate, reference, referenceSeconds, name, from, id, training, fitness, course,
            volumeSince, markSince,
        ).copy(settings = settings)
    }

    /**
     * [old] changed to [settings] from [today] on: what was already planned before, or has a
     * result in [done], stays as it was.
     */
    fun modify(
        old: Plan, settings: PlanSettings, name: String, course: Course, id: Long, today: LocalDate,
        done: Set<String>,
    ): Plan {
        val new = build(settings, name, course, id)
        val kept = old.workouts.filter { it.date < today || it.id in done }
        val taken = kept.map { it.date }.toSet()
        val workouts = kept + new.workouts.filter { it.date >= today && it.date !in taken }
        val start = minOf(new.start, monday(workouts.minOfOrNull { it.date } ?: new.start))
        fun week(date: LocalDate) = ChronoUnit.WEEKS.between(start, monday(date)).toInt() + 1
        return new.copy(
            start = start,
            weeks = week(settings.raceDate),
            workouts = workouts.map { it.copy(week = week(it.date)) }.sortedBy { it.date },
        )
    }

    private class Volume(val easy: IntRange, val long: IntRange, val goalMeters: Int, val goalReps: IntRange)

    private fun volume(distance: RaceDistance) = when (distance) {
        RaceDistance.FIVE_K -> Volume(5..7, 8..12, 1000, 4..6)
        RaceDistance.TEN_K -> Volume(6..8, 10..16, 2000, 2..4)
        RaceDistance.HALF -> Volume(7..11, 12..20, 3000, 2..3)
        RaceDistance.MARATHON -> Volume(8..12, 16..32, 4000, 2..4)
    }

    /** The phase of each week before race week. */
    fun phases(weeks: Int): List<Phase> {
        val training = weeks - 1
        // Race week is part of the taper.
        val taper = (maxOf(1, (weeks * 0.1).roundToInt()) - 1).coerceAtMost(training - 3)
        val rest = training - taper
        val base = (rest * 0.33).roundToInt().coerceAtLeast(1)
        val specific = (rest * 0.28).roundToInt().coerceAtLeast(1)
        return List(base) { Phase.BASE } + List(rest - base - specific) { Phase.BUILD } +
            List(specific) { Phase.SPECIFIC } + List(taper) { Phase.TAPER }
    }

    private fun apart(a: DayOfWeek, b: DayOfWeek): Int {
        val days = Math.floorMod(a.value - b.value, 7)
        return minOf(days, 7 - days)
    }

    /** Nothing is planned before [from]. [id] tells these workouts apart from those of earlier plans. */
    fun generate(
        target: RaceDistance, raceDate: LocalDate, reference: RaceDistance, referenceSeconds: Int,
        name: String, from: LocalDate, id: Long, training: TrainingDays = TrainingDays.DEFAULT,
        fitness: Fitness = Fitness(), course: Course = Course.custom(Terrain.FLAT),
        volumeSince: LocalDate = from, markSince: LocalDate = from,
    ): Plan {
        val available = weeksUntil(from, raceDate)
        require(available >= target.minWeeks) { "Not enough weeks: $available" }
        val weeks = minOf(available, MAX_WEEKS)
        val start = monday(raceDate).minusWeeks(weeks - 1L)
        // Distances grow from the week they were given, and only the weeks left after
        // the recent result count for getting faster.
        fun weekIndex(date: LocalDate) =
            ChronoUnit.WEEKS.between(start, monday(date)).toInt().coerceIn(0, weeks - 1)
        val volumeFrom = weekIndex(volumeSince)
        val gain = improvement(weeks - weekIndex(markSince))
        // Training paces start at the recent result and get faster phase by phase. The race pace
        // follows the goal, a race-day time, and never goes beyond what there is time to gain.
        val current = current(reference, referenceSeconds, target, fitness.weeklyKm)
        val flatGoal = fitness.goalSeconds
            ?.let { maxOf(it / course.factor, current * (1 - gain)) }
            ?: (current * (1 - gain))
        val paces = paces(reference, referenceSeconds, target, fitness.weeklyKm)
            .copy(goal = (flatGoal * 1000 / target.meters).roundToInt())
        val racePace = (flatGoal * course.factor * 1000 / target.meters).roundToInt()

        val volume = volume(target)
        val count = training.days.size
        val second = if (count < 5) null else training.days
            .filter { it != training.longRun && it != training.quality && apart(it, training.quality) >= 2 }
            .maxByOrNull { minOf(apart(it, training.quality), apart(it, training.longRun)) }
        // Share of the week the long run may take; fewer days or a marathon need more.
        val longShare = when {
            count == 2 -> 1.0
            count == 3 || target == RaceDistance.MARATHON -> 0.45
            else -> 0.35
        }

        // Weekly kilometres start from what is already run and grow at most 10 % a week.
        val usual = (count - 2) * volume.easy.first + volume.long.first + QUALITY_KM
        var weekly = fitness.weeklyKm?.toDouble()?.coerceIn(count * 3.0, usual * 1.3) ?: usual.toDouble()
        val peak = maxOf(weekly, (count - 2.0) * volume.easy.last + volume.long.last + QUALITY_KM + 2)
        // The long run grows about 2 km a week from the longest one already done.
        var longest = fitness.longestKm?.toDouble() ?: (volume.long.first - 2.0)

        val phases = phases(weeks)
        val hillMeters = when (course.terrain) {
            Terrain.FLAT -> 200
            Terrain.MODERATE -> 300
            Terrain.HILLY -> 400
        }
        val workouts = mutableListOf<Workout>()

        fun add(week: Int, date: LocalDate, spec: WorkoutSpec, at: Paces) {
            workouts += Workout("p$id-$date", date, week, spec.kind, spec.blocks(at))
        }
        val sharpest = faster(paces, gain)

        for ((index, phase) in phases.withIndex()) {
            val progress = if (phases.size > 1) index / (phases.size - 1.0) else 1.0
            val taper = phase == Phase.TAPER
            val lighter = !taper && index % 4 == 3 && index < phases.lastIndex
            if (!taper && !lighter) {
                if (index > volumeFrom) weekly = minOf(peak, weekly * 1.1)
                if (index >= volumeFrom) longest = minOf(volume.long.last.toDouble(), longest + 2)
            }
            val load = when {
                taper -> 0.7
                lighter -> 0.8
                else -> 1.0
            }
            val now = faster(paces, gain * reached(phase))
            val care = if (fitness.injured) 0.85 else 1.0
            val weekKm = weekly * load * care
            val longKm = minOf(longest * load * care, weekKm * longShare).roundToInt().coerceAtLeast(3)

            val inPhase = index - phases.indexOf(phase)
            val quality2 = second?.takeIf { !lighter && (phase == Phase.BUILD || phase == Phase.SPECIFIC) }
            // At least three quarters of the kilometres stay easy.
            var hardLeft = (weekKm * 250).toInt()
            val perSession = hardLeft / if (quality2 == null) 1 else 2

            fun repeats(kind: Kind, pace: Int, meters: Int, range: IntRange, rest: Int): WorkoutSpec {
                val wanted = ((range.first + (range.last - range.first) * progress) * load).roundToInt()
                val reps = minOf(wanted, perSession / meters).coerceAtLeast(2)
                hardLeft -= reps * meters
                return WorkoutSpec(kind, pace, meters, reps, rest, warmupMeters = 2000, cooldownMeters = 2000)
            }
            fun intervals() = repeats(
                Kind.INTERVALS, now.interval, if (target.meters < RaceDistance.HALF.meters) 800 else 1000, 4..7, 90,
            )
            fun threshold() = repeats(Kind.THRESHOLD, now.threshold, 2000, 2..4, 120)
            fun hills() = repeats(Kind.HILLS, (now.interval * 1.2).roundToInt(), hillMeters, 6..10, 0)
            fun progression(): WorkoutSpec {
                val meters = volume.easy.first * 1000
                val finish = minOf(meters / 4, hardLeft).coerceAtLeast(0) / 100 * 100
                hardLeft -= finish
                return WorkoutSpec(Kind.EASY, now.easy, meters, finishMeters = finish)
            }

            val first = when (phase) {
                // Hills are the hardest on a sore leg.
                Phase.BASE -> if (inPhase % 2 == 0 && !fitness.injured) hills() else progression()
                Phase.BUILD -> when {
                    !fitness.injured && course.terrain == Terrain.HILLY -> hills()
                    !fitness.injured && course.terrain == Terrain.MODERATE && inPhase % 2 == 1 -> hills()
                    inPhase % 4 < 2 -> intervals()
                    else -> threshold()
                }
                Phase.SPECIFIC -> repeats(Kind.RACE_PACE, paces.goal, volume.goalMeters, volume.goalReps, 120)
                Phase.TAPER -> repeats(Kind.INTERVALS, now.interval, 400, 4..6, 90)
            }
            val other = quality2?.let { if (first.kind == Kind.THRESHOLD) intervals() else threshold() }
            // Once the specific phase starts, every other long run ends at race pace.
            val finish = if (phase == Phase.SPECIFIC && !lighter && inPhase % 2 == 0) {
                minOf(longKm * 250, hardLeft).coerceAtLeast(0) / 1000 * 1000
            } else 0
            val long = WorkoutSpec(Kind.LONG, now.easy, longKm * 1000, finishMeters = finish)

            val hardDays = listOfNotNull(training.quality to first, other?.let { quality2!! to it }).toMap()
            val easyDays = count - 1 - hardDays.size
            val hardKm = hardDays.values.sumOf { spec -> spec.blocks(now).sumOf { b -> b.repeats * b.steps.sumOf { it.meters } } } / 1000.0
            val easyKm = if (easyDays == 0) 0 else {
                ((weekKm - longKm - hardKm) / easyDays).roundToInt().coerceIn(3, (volume.easy.last * 1.3).roundToInt())
            }
            val easy = WorkoutSpec(Kind.EASY, now.easy, easyKm * 1000)

            val monday = start.plusWeeks(index.toLong())
            for (day in training.days.sorted()) {
                val date = monday.plusDays(day.value - 1L)
                val spec = if (day == training.longRun) long else hardDays[day] ?: easy
                // Nothing the day before the race, and no long run in the two days before that.
                if (ChronoUnit.DAYS.between(date, raceDate) >= if (day == training.longRun) 3 else 2) {
                    add(index + 1, date, spec, now)
                }
            }
        }

        // Race week: short and light, leaving the day before free.
        val last = start.plusWeeks(weeks - 1L)
        var easyRuns = 0
        for (day in training.days.filter { it != training.longRun }.sorted()) {
            val date = last.plusDays(day.value - 1L)
            val spec = if (day == training.quality) {
                WorkoutSpec(Kind.INTERVALS, sharpest.interval, 400, 4, 90, warmupMeters = 2000, cooldownMeters = 1000)
            } else {
                WorkoutSpec(Kind.EASY, sharpest.easy, if (easyRuns++ == 0) 5000 else 4000)
            }
            if (ChronoUnit.DAYS.between(date, raceDate) >= 2) add(weeks, date, spec, sharpest)
        }
        add(weeks, raceDate, WorkoutSpec(Kind.RACE, racePace, target.meters), sharpest)

        return Plan(start, weeks, workouts.filter { it.date >= from }, name.trim(), paces, course)
    }
}
