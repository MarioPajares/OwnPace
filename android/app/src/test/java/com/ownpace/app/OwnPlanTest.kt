package com.ownpace.app

import com.ownpace.app.domain.*
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class OwnPlanTest {
    private val today = LocalDate.of(2027, 1, 6)
    private val paces = Paces(360, 290, 260, 310)
    // Plans made by hand in earlier versions had only the race to start with.
    private val blank = Plan(
        LocalDate.of(2027, 1, 4), 4,
        listOf(
            Workout(
                "p1-race", today.plusWeeks(3), 4, Kind.RACE,
                WorkoutSpec(Kind.RACE, paces.goal, 10_000).blocks(paces),
            ),
        ),
        "Mine", paces,
    )

    @Test fun `every generated workout can be edited without changing it`() {
        val plan = PlanGenerator.generate(
            RaceDistance.HALF, today.plusWeeks(14), RaceDistance.TEN_K, 2880, "", today, 1,
        )
        plan.workouts.forEach {
            assertEquals(it.id, it.blocks, WorkoutSpec.from(it).blocks(WorkoutSpec.pacesOf(it, plan.paces!!)))
        }
    }

    @Test fun `copying a week fills only free days before the race`() {
        val spec = WorkoutSpec(Kind.EASY, 360, 8000)
        val monday = blank.weekStart(1)
        val one = blank.withWorkout(Workout("p2-$monday", monday, 1, Kind.EASY, spec.blocks(paces)))
        val copied = one.copyWeek(1, 3)
        assertEquals(monday.plusWeeks(1), copied.inWeek(2).single().date)
        assertEquals(copied, copied.copyWeek(1, 4))
        assertEquals(one.workouts.size - 1, one.without("p2-$monday").workouts.size)
    }
}
