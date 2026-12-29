package com.ownpace.app

import com.ownpace.app.domain.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarathonTest {
    private fun marathon(weeklyKm: Int?) =
        PlanGenerator.current(RaceDistance.HALF, 6249, RaceDistance.MARATHON, weeklyKm)

    // Worked by hand from the published formula for a 1:44:09 half and 40 km a week.
    @Test fun `the marathon follows the published model`() {
        assertEquals(14_104.0, marathon(40).toDouble(), 10.0)
    }

    @Test fun `more weekly kilometres give a faster marathon`() {
        assertTrue(marathon(70) < marathon(40))
    }

    @Test fun `shorter races do not depend on the volume`() {
        val half = PlanGenerator.current(RaceDistance.TEN_K, 2832, RaceDistance.HALF, 80)
        assertEquals(PlanGenerator.predict(10_000, 2832, 21_097), half)
    }
}
