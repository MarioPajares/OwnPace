package com.ownpace.app.domain

import java.time.LocalDate
import kotlin.math.roundToInt

/** What the weekly review needs to know about a run. */
data class Result(val meters: Int, val seconds: Int, val effort: Int, val date: LocalDate)

enum class Adjustment { INACTIVE, REPEATED, SLOWER, FASTER }

/** [plan] is marked as reviewed; [change] is null when nothing else moved. */
data class Review(val plan: Plan, val change: Adjustment?)

/** Once a week, changes the pending workouts of a generated plan according to what was run. */
object Adjuster {
    private const val HARD = 2
    private const val EASY = 0
    private val QUALITY = setOf(Kind.INTERVALS, Kind.HILLS, Kind.THRESHOLD, Kind.RACE_PACE)

    /**
     * [results] are keyed by workout id; runs outside the plan can have any other key.
     * Returns null when there is no finished week left to review.
     */
    fun review(plan: Plan, results: Map<String, Result>, today: LocalDate): Review? {
        val race = plan.raceDate
        if (plan.course == null || race == null || today >= race || today < plan.start) return null
        val current = plan.weekOf(today)
        val done = current - 1
        if (done <= plan.reviewed) return null
        val reviewed = plan.copy(reviewed = done)
        fun changed(new: Plan, why: Adjustment) = Review(new, why)

        val twoWeeksAgo = today.minusDays(14)
        if (plan.start <= twoWeeksAgo && results.values.none { it.date >= twoWeeksAgo }) {
            val lighter = reviewed.mapPending(today) { w ->
                when (w.week) {
                    current -> w.scaleDistance(0.8)
                    current + 1 -> w.scaleDistance(0.9)
                    else -> w
                }
            }
            return changed(lighter, Adjustment.INACTIVE)
        }

        val last = plan.inWeek(done).filter { it.kind != Kind.RACE }
        // The taper and race week are never replaced.
        if (last.isNotEmpty() && last.count { it.id in results } * 2 < last.size && current < plan.weeks - 1) {
            val repeated = reviewed.mapPending(today) { w ->
                val before = last.firstOrNull { it.date.dayOfWeek == w.date.dayOfWeek }
                if (w.week != current || before == null) w else w.copy(kind = before.kind, blocks = before.blocks)
            }
            return changed(repeated, Adjustment.REPEATED)
        }

        fun recent(result: Result) = result.date >= plan.weekStart(done)

        // A run with a fast finish is that week's hard session in the first phase.
        fun hard(w: Workout) = w.kind in QUALITY || w.kind == Kind.EASY && w.steps.any { it.type == StepType.GOAL }
        val quality = plan.workouts.filter(::hard).sortedBy { it.date }.mapNotNull { results[it.id] }
        val lastTwo = quality.takeLast(2)
        if (lastTwo.size == 2 && lastTwo.all { it.effort >= HARD } && lastTwo.any(::recent)) {
            val eased = reviewed.mapPending(today) { it.scalePace(1.02).scaleDistance(0.95) }
            return changed(eased.copy(paces = plan.paces?.scale(1.02)), Adjustment.SLOWER)
        }
        val lastThree = quality.takeLast(3)
        if (lastThree.size == 3 && lastThree.all { it.effort == EASY } && lastThree.any(::recent)) {
            val harder = reviewed.mapPending(today) { it.scalePace(0.99) }
            return changed(harder.copy(paces = plan.paces?.scale(0.99)), Adjustment.FASTER)
        }
        return Review(reviewed, null)
    }

    private fun Plan.mapPending(today: LocalDate, change: (Workout) -> Workout) =
        copy(workouts = workouts.map { if (it.date < today || it.kind == Kind.RACE) it else change(it) })

    private fun Workout.mapSteps(change: (Step) -> Step) =
        copy(blocks = blocks.map { b -> b.copy(steps = b.steps.map(change)) })

    private fun Workout.scalePace(factor: Double) = mapSteps { it.scalePace(factor) }

    /** Only the easy parts get shorter: repeats keep their length. */
    private fun Workout.scaleDistance(factor: Double) = if (kind != Kind.EASY && kind != Kind.LONG) this else mapSteps {
        it.copy(meters = ((it.meters * factor / 100).roundToInt() * 100).coerceAtLeast(500))
    }

    private fun Step.scalePace(factor: Double) = if (type == StepType.REST) this else copy(
        pace = (pace * factor).roundToInt(),
        fastest = (fastest * factor).roundToInt(),
        slowest = (slowest * factor).roundToInt(),
    )

    private fun Paces.scale(factor: Double) = Paces(
        (easy * factor).roundToInt(), (threshold * factor).roundToInt(),
        (interval * factor).roundToInt(), (goal * factor).roundToInt(),
    )
}
