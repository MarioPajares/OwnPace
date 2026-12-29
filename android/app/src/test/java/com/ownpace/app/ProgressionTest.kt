package com.ownpace.app

import com.ownpace.app.domain.*
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgressionTest {
    private val start = LocalDate.of(2027, 1, 11)
    private fun plan(goal: Int?) = PlanGenerator.generate(
        RaceDistance.HALF, start.plusWeeks(11).plusDays(6), RaceDistance.HALF, 6249, "", start, 1,
        fitness = Fitness(goalSeconds = goal),
    )

    @Test fun `training paces get faster and never slower`() {
        val plan = plan(6300)
        val easy = plan.workouts.filter { it.kind == Kind.EASY }.map { it.blocks.last().steps.first().pace }
        val first = plan.workouts.first { it.kind == Kind.EASY }.steps.first().pace
        assertEquals(easy.sortedDescending().first(), first)
        assertTrue(easy.min() < first)
        val intervals = plan.workouts.filter { it.kind == Kind.INTERVALS }.map { it.blocks.first { b -> b.section == Section.MAIN }.steps.first().pace }
        assertEquals(intervals.sortedDescending(), intervals)
    }

    @Test fun `without a goal the race asks for the improvement`() {
        val race = plan(null).workouts.last()
        assertTrue(race.steps.single().pace < 6249 * 1000 / RaceDistance.HALF.meters)
    }
}
