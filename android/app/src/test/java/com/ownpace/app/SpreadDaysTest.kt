package com.ownpace.app

import com.ownpace.app.domain.TrainingDays
import java.time.DayOfWeek.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpreadDaysTest {
    private val free = setOf(MONDAY, TUESDAY, WEDNESDAY, THURSDAY, FRIDAY, SATURDAY)

    @Test fun `the wanted days are spread over the available ones`() {
        val training = TrainingDays.spread(free, SATURDAY, 4)
        assertEquals(setOf(TUESDAY, THURSDAY, SATURDAY, MONDAY), training.days)
        assertEquals(SATURDAY, training.longRun)
    }

    @Test fun `wanting every available day keeps them all`() {
        assertEquals(free, TrainingDays.spread(free, SATURDAY, 6).days)
    }

    @Test fun `the long run day is always one of them`() {
        for (day in free) for (count in 2..6) {
            val training = TrainingDays.spread(free, day, count)
            assertEquals(count, training.days.size)
            assertTrue(day in training.days && free.containsAll(training.days))
        }
    }
}
