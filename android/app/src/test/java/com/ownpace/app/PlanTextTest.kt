package com.ownpace.app

import com.ownpace.app.domain.*
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class PlanTextTest {
    private val day = LocalDate.of(2027, 1, 6)
    private val steps = listOf(Step(StepType.FAST, 400, 240, 235, 245), Step(StepType.REST, 0, 0, 0, 0, 90))
    private val workouts = listOf(
        Workout("p1-$day", day, 1, Kind.INTERVALS, listOf(Block(Section.MAIN, steps, repeats = 6))),
        Workout("p1-${day.plusDays(1)}", day.plusDays(1), 1, Kind.EASY, emptyList()),
    )

    @Test fun `a plan survives encoding`() {
        val plan = Plan(day.minusDays(2), 4, workouts, "City 10K")
        assertEquals(plan, PlanText.decode(PlanText.encode(plan)))
    }

    @Test fun `separators in the name cannot break the text`() {
        val plan = Plan(day, 1, workouts, "A|B\nC")
        assertEquals("A B C", PlanText.decode(PlanText.encode(plan)).name)
    }
}
