package com.ownpace.app

import com.ownpace.app.domain.*
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CourseTest {
    private val today = LocalDate.of(2027, 1, 4)

    private fun plan(course: Course, fitness: Fitness = Fitness()) = PlanGenerator.generate(
        RaceDistance.HALF, today.plusWeeks(12).plusDays(5), RaceDistance.TEN_K, 3000, "", today, 1,
        TrainingDays.DEFAULT, fitness, course,
    )

    private fun Plan.racePace() = workouts.first { it.kind == Kind.RACE }.mainPace!!
    private fun Plan.hills() = workouts.count { it.kind == Kind.HILLS }

    @Test fun `a flat course changes nothing`() {
        val course = Course.of(List(100) { 20f }, 21_097)
        assertEquals(1.0, course.hill, 0.0001)
        assertEquals(Terrain.FLAT, course.terrain)
    }

    @Test fun `climbing and descending the same still costs time`() {
        val heights = List(101) { if (it <= 50) it * 3f else (100 - it) * 3f }
        val course = Course.of(heights, 10_000)
        assertEquals(15, course.climbPerKm)
        assertEquals(Terrain.HILLY, course.terrain)
        assertTrue(course.hill > 1.0)
    }

    @Test fun `a hilly race is slower and trains more hills at the same paces`() {
        val flat = plan(Course.custom(Terrain.FLAT))
        val hilly = plan(Course.custom(Terrain.HILLY))
        assertTrue(hilly.racePace() > flat.racePace())
        assertTrue(hilly.hills() > flat.hills())
        assertEquals(flat.paces, hilly.paces)
    }

    // A reachable goal: anything faster than the improvement limit is capped.
    @Test fun `a goal time is the time on race day`() {
        val hilly = plan(Course.custom(Terrain.HILLY), Fitness(goalSeconds = 6800))
        assertEquals(322, hilly.racePace())
        assertTrue(hilly.paces!!.goal < 322)
    }

    @Test fun `the course is kept when the plan is stored`() {
        val plan = plan(Course.custom(Terrain.MODERATE))
        assertEquals(plan, PlanText.decode(PlanText.encode(plan)))
    }

    @Test fun `a plan stored without altitude is still read`() {
        val plan = plan(Course.custom(Terrain.MODERATE))
        val old = PlanText.encode(plan).replace("|1.02|1.0|0", "|1.02")
        assertEquals(plan, PlanText.decode(old))
    }
}
