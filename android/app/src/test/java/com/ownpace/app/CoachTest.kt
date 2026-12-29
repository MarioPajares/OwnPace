package com.ownpace.app

import com.ownpace.app.domain.*
import java.time.DayOfWeek
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoachTest {
    private val today = LocalDate.of(2027, 1, 4)
    private val race = today.plusWeeks(12).plusDays(5)

    private fun plan(fitness: Fitness = Fitness(), course: Course = Course.custom(Terrain.FLAT), training: TrainingDays = TrainingDays.DEFAULT) =
        PlanGenerator.generate(RaceDistance.HALF, race, RaceDistance.TEN_K, 3000, "", today, 1, training, fitness, course)

    private fun Plan.pace(kind: Kind) = workouts.first { it.kind == kind }.mainPace!!

    @Test fun `a flat course at sea level changes nothing`() {
        val course = Course.of(List(100) { 20f }, 21_097)
        assertEquals(1.0, course.factor, 0.0001)
        assertEquals(Terrain.FLAT, course.terrain)
    }

    @Test fun `hills and altitude make the race slower`() {
        val rolling = List(101) { if (it <= 50) it * 3f else (100 - it) * 3f }
        val hilly = Course.of(rolling, 10_000)
        assertEquals(15, hilly.climbPerKm)
        assertEquals(Terrain.HILLY, hilly.terrain)
        assertTrue(hilly.hill > 1.0)
        assertEquals(1.015, Course.of(List(10) { 1500f }, 10_000).altitude, 0.0001)
    }

    @Test fun `the course changes the race but not the training paces`() {
        val flat = plan()
        val hilly = plan(course = Course.custom(Terrain.HILLY))
        assertTrue(hilly.pace(Kind.RACE) > flat.pace(Kind.RACE))
        assertEquals(flat.paces, hilly.paces)
    }

    @Test fun `a goal is capped at what there is time to gain`() {
        val current = PlanGenerator.current(RaceDistance.TEN_K, 3000, RaceDistance.HALF)
        val best = PlanGenerator.bestTime(current, 13, Course.custom(Terrain.FLAT))
        assertEquals((current * 0.9675).toInt().toDouble(), best.toDouble(), 1.0)
        assertEquals(Math.round(best * 1000.0 / 21_097).toInt(), plan(Fitness(goalSeconds = 4000)).pace(Kind.RACE))
    }

    @Test fun `phases come in order and fill the weeks before race week`() {
        for (weeks in 4..PlanGenerator.MAX_WEEKS) {
            val phases = PlanGenerator.phases(weeks)
            assertEquals(weeks - 1, phases.size)
            assertEquals(phases.sortedBy { it.ordinal }, phases)
            assertTrue(Phase.BASE in phases && Phase.SPECIFIC in phases)
        }
    }

    @Test fun `quality follows the terrain`() {
        fun hills(course: Course) = plan(course = course).workouts.count { it.kind == Kind.HILLS }
        assertTrue(hills(Course.custom(Terrain.FLAT)) < hills(Course.custom(Terrain.MODERATE)))
        assertTrue(hills(Course.custom(Terrain.MODERATE)) < hills(Course.custom(Terrain.HILLY)))
    }

    @Test fun `five days bring a second hard session that is never next to the first`() {
        val days = DayOfWeek.entries.take(6).toSet()
        val plan = plan(training = TrainingDays(days, DayOfWeek.SATURDAY))
        val hard = setOf(Kind.INTERVALS, Kind.THRESHOLD, Kind.RACE_PACE, Kind.HILLS)
        val dates = plan.workouts.filter { it.kind in hard }.map { it.date }.sorted()
        assertTrue(dates.groupBy { plan.weekOf(it) }.any { it.value.size == 2 })
        assertTrue(dates.zipWithNext().all { (a, b) -> b.toEpochDay() - a.toEpochDay() >= 2 })
    }

    @Test fun `the plan keeps its course when stored`() {
        val plan = plan(course = Course.custom(Terrain.HILLY)).copy(reviewed = 3)
        assertEquals(plan, PlanText.decode(PlanText.encode(plan)))
    }

    // Weekly review

    private val plan = plan()
    private val secondWeek = plan.start.plusWeeks(1)

    private fun ran(week: Int, effort: Int = 1) =
        plan.inWeek(week).associate { it.id to Result(it.meters, it.seconds, effort, it.date) }

    @Test fun `nothing is reviewed before a week has ended or twice`() {
        assertNull(Adjuster.review(plan, emptyMap(), plan.start))
        val first = Adjuster.review(plan, ran(1), secondWeek)!!
        assertNull(first.change)
        assertNull(Adjuster.review(first.plan, ran(1), secondWeek))
    }

    @Test fun `own plans are never reviewed`() {
        assertNull(Adjuster.review(plan.copy(course = null), emptyMap(), secondWeek))
    }

    @Test fun `a week mostly missed is repeated`() {
        val review = Adjuster.review(plan, emptyMap(), secondWeek)!!
        assertEquals(Adjustment.REPEATED, review.change)
        assertEquals(plan.inWeek(1).map { it.blocks }, review.plan.inWeek(2).map { it.blocks })
    }

    @Test fun `two weeks without running ease the plan`() {
        val review = Adjuster.review(plan, emptyMap(), plan.start.plusWeeks(2))!!
        assertEquals(Adjustment.INACTIVE, review.change)
        assertTrue(review.plan.inWeek(3).sumOf { it.meters } < plan.inWeek(3).sumOf { it.meters })
    }

    @Test fun `hard sessions slow the paces and easy ones quicken them`() {
        val weeks = ran(1, 2) + ran(2, 2)
        val slower = Adjuster.review(plan, weeks, plan.start.plusWeeks(2))!!
        assertEquals(Adjustment.SLOWER, slower.change)
        assertTrue(slower.plan.paces!!.easy > plan.paces!!.easy)

        val easy = ran(1, 0) + ran(2, 0) + ran(3, 0)
        val faster = Adjuster.review(plan, easy, plan.start.plusWeeks(3))!!
        assertEquals(Adjustment.FASTER, faster.change)
        assertTrue(faster.plan.paces!!.easy < plan.paces!!.easy)
    }
}
