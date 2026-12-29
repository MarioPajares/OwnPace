package com.ownpace.app

import com.ownpace.app.domain.*
import java.time.DayOfWeek
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanGeneratorTest {
    private val today = LocalDate.of(2027, 1, 4)

    private fun plan(target: RaceDistance, raceDate: LocalDate, seconds: Int = 2880) =
        PlanGenerator.generate(target, raceDate, RaceDistance.TEN_K, seconds, "", today, 1)

    @Test fun `every distance and weekday gives a sound plan`() {
        for (target in RaceDistance.entries) {
            for (extraDays in 0L..150L) {
                val race = today.plusWeeks(target.minWeeks - 1L).plusDays(extraDays)
                val plan = plan(target, race)
                val at = "$target on $race"
                assertEquals(at, race, plan.raceDate)
                assertTrue(at, plan.weeks in target.minWeeks..PlanGenerator.MAX_WEEKS)
                assertFalse(at, plan.start < today)
                assertEquals(at, plan.workouts.size, plan.workouts.map { it.date }.toSet().size)
                assertEquals(at, plan.workouts.size, plan.workouts.map { it.id }.toSet().size)
                assertTrue(at, plan.workouts.all { it.date >= plan.start && it.date <= race })
                assertTrue(at, plan.workouts.none { it.date == race.minusDays(1) })
                assertTrue(at, plan.workouts.all { w -> w.meters > 0 && w.week == plan.weekOf(w.date) })
                assertEquals(at, plan, PlanText.decode(PlanText.encode(plan)))
            }
        }
    }

    @Test fun `a faster result gives faster paces`() {
        val fast = PlanGenerator.paces(RaceDistance.TEN_K, 2400, RaceDistance.HALF)
        val slow = PlanGenerator.paces(RaceDistance.TEN_K, 3600, RaceDistance.HALF)
        assertTrue(fast.easy < slow.easy && fast.goal < slow.goal)
        assertTrue(fast.interval < fast.threshold && fast.threshold < fast.goal && fast.goal < fast.easy)
    }

    @Test fun `the goal pace of the reference distance is the reference pace`() {
        assertEquals(288, PlanGenerator.paces(RaceDistance.TEN_K, 2880, RaceDistance.TEN_K).goal)
    }

    @Test fun `a race too close is rejected`() {
        assertThrows(IllegalArgumentException::class.java) { plan(RaceDistance.MARATHON, today.plusWeeks(5)) }
    }

    @Test fun `quality days are on Wednesday`() {
        val plan = plan(RaceDistance.HALF, today.plusWeeks(12).plusDays(6))
        assertTrue(plan.workouts.filter { it.kind == Kind.HILLS }.all { it.date.dayOfWeek == DayOfWeek.WEDNESDAY })
    }

    @Test fun `workouts fall on the chosen days with the long run where asked`() {
        val days = setOf(DayOfWeek.TUESDAY, DayOfWeek.FRIDAY, DayOfWeek.SUNDAY)
        val race = today.plusWeeks(12).plusDays(5)
        val plan = PlanGenerator.generate(
            RaceDistance.HALF, race, RaceDistance.TEN_K, 2880, "", today, 1,
            TrainingDays(days, DayOfWeek.SUNDAY),
        )
        val training = plan.workouts.filter { it.kind != Kind.RACE }
        assertTrue(training.all { it.date.dayOfWeek in days })
        assertTrue(training.filter { it.kind == Kind.LONG }.all { it.date.dayOfWeek == DayOfWeek.SUNDAY })
        assertTrue(training.filter { it.kind == Kind.HILLS }.all { it.date.dayOfWeek == DayOfWeek.TUESDAY })
    }

    @Test fun `any choice of days leaves the day before the race free`() {
        for (day in DayOfWeek.entries) {
            val training = TrainingDays(DayOfWeek.entries.filter { it != day }.toSet(), day.plus(1))
            for (extra in 0L..6L) {
                val race = today.plusWeeks(10).plusDays(extra)
                val plan = PlanGenerator.generate(
                    RaceDistance.TEN_K, race, RaceDistance.TEN_K, 2880, "", today, 1, training,
                )
                assertTrue(plan.workouts.none { it.date == race.minusDays(1) })
                assertEquals(plan.workouts.size, plan.workouts.map { it.date }.toSet().size)
            }
        }
    }

    private fun fit(fitness: Fitness) = PlanGenerator.generate(
        RaceDistance.HALF, today.plusWeeks(12).plusDays(5), RaceDistance.TEN_K, 2880, "", today, 1,
        TrainingDays.DEFAULT, fitness,
    )

    private fun Plan.longRuns() = workouts.filter { it.kind == Kind.LONG }.map { it.meters }

    @Test fun `the long run starts near the longest one already done`() {
        assertTrue(fit(Fitness(longestKm = 5)).longRuns().first() <= 7000)
    }

    @Test fun `little weekly running and an injury lower the load`() {
        val usual = fit(Fitness()).longRuns().first()
        assertTrue(fit(Fitness(weeklyKm = 15)).longRuns().first() < usual)
        val injured = fit(Fitness(injured = true))
        assertTrue(injured.longRuns().first() < usual)
        assertTrue(injured.workouts.none { it.kind == Kind.HILLS })
    }

    @Test fun `a goal time sets the race pace only`() {
        val plan = fit(Fitness(goalSeconds = 6200))
        assertEquals(294, plan.paces!!.goal)
        assertEquals(fit(Fitness()).paces!!.easy, plan.paces!!.easy)
    }

    @Test fun `nothing is planned before the chosen start`() {
        val thursday = today.plusWeeks(1).plusDays(3)
        val plan = PlanGenerator.generate(
            RaceDistance.HALF, today.plusWeeks(12).plusDays(5), RaceDistance.TEN_K, 2880, "", thursday, 1,
        )
        assertEquals(today.plusWeeks(1), plan.start)
        assertTrue(plan.workouts.all { it.date >= thursday })
        assertEquals(DayOfWeek.THURSDAY, plan.workouts.first().date.dayOfWeek)
    }

    @Test fun `it is possible to run every day`() {
        val training = TrainingDays(DayOfWeek.entries.toSet(), DayOfWeek.SUNDAY)
        val plan = PlanGenerator.generate(
            RaceDistance.TEN_K, today.plusWeeks(10).plusDays(6), RaceDistance.TEN_K, 2880, "", today, 1, training,
        )
        assertEquals(7, plan.inWeek(1).size)
    }

    @Test fun `results must be humanly possible`() {
        assertTrue(PlanGenerator.isPlausible(RaceDistance.FIVE_K, 1500))
        assertFalse(PlanGenerator.isPlausible(RaceDistance.MARATHON, 1500))
    }
}
