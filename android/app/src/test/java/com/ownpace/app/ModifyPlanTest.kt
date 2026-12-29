package com.ownpace.app

import com.ownpace.app.domain.*
import java.time.DayOfWeek.*
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ModifyPlanTest {
    private val start = LocalDate.of(2027, 1, 11)
    private val race = LocalDate.of(2027, 4, 4)
    private val today = LocalDate.of(2027, 2, 15)
    private val course = Course.custom(Terrain.MODERATE)
    private val settings = PlanSettings(
        RaceDistance.HALF, race, RaceDistance.HALF, 6249, start,
        setOf(MONDAY, WEDNESDAY, THURSDAY, SATURDAY), SATURDAY, 4, Fitness(weeklyKm = 35),
    )
    private val old = PlanGenerator.build(settings, "Madrid", course, 1)

    private fun change(new: PlanSettings, done: Set<String> = emptySet()) =
        PlanGenerator.modify(old, new, "Madrid", course, 2, today, done)

    /** The same workouts, whatever their identifiers. */
    private fun content(workouts: List<Workout>) = workouts.map { Triple(it.date, it.kind, it.blocks) }

    @Test fun changingNothingLeavesThePlanAsItWas() {
        val new = change(settings)
        assertEquals(content(old.workouts), content(new.workouts))
        assertEquals(old.start, new.start)
        assertEquals(old.weeks, new.weeks)
    }

    @Test fun whatIsPastOrDoneStays() {
        val done = old.workouts.first { it.date > today }
        val new = change(settings.copy(available = setOf(TUESDAY, FRIDAY, SUNDAY), longRun = SUNDAY, runs = 3), setOf(done.id))
        assertEquals(old.workouts.filter { it.date < today }, new.workouts.filter { it.date < today })
        assertTrue(done in new.workouts)
        val changed = new.workouts.filter { it.date >= today && it.id != done.id && it.kind != Kind.RACE }
        assertTrue(changed.all { it.date.dayOfWeek in setOf(TUESDAY, FRIDAY, SUNDAY) })
    }

    @Test fun aNewResultOnlyCountsTheWeeksLeft() {
        val new = change(settings.copy(referenceSeconds = 6000, markSince = today))
        val weeksLeft = PlanGenerator.weeksUntil(today, race)
        val expected = 6000 * (1 - PlanGenerator.improvement(weeksLeft)) * 1000 / RaceDistance.HALF.meters
        assertEquals(expected, new.paces!!.goal.toDouble(), 1.0)
    }

    @Test fun newDistancesGrowFromToday() {
        val new = change(settings.copy(fitness = Fitness(weeklyKm = 25), volumeSince = today))
        fun meters(plan: Plan) = plan.inWeek(plan.weekOf(today)).sumOf { it.meters }
        assertTrue(meters(new) < meters(old))
    }

    @Test fun theAnswersSurviveStoring() {
        val stored = PlanText.decode(PlanText.encode(old))
        assertEquals(old.settings, stored.settings)
        assertEquals(old.workouts, stored.workouts)
    }
}
