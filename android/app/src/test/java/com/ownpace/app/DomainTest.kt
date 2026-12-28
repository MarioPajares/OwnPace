package com.ownpace.app

import com.ownpace.app.domain.*
import java.time.LocalDate
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DomainTest {
    private val monday = LocalDate.of(2027, 1, 4)
    private fun workout(id: String, day: Long) = Workout(id, monday.plusDays(day), 1, Kind.EASY, emptyList())
    private val plan = Plan(monday, 1, listOf(workout("a", 0), workout("b", 2)))

    @Test fun `moving a workout changes its day and frees the original`() {
        val friday = monday.plusDays(4)
        val moved = plan.withMoves(mapOf("a" to friday))
        assertEquals("a", moved.on(friday)!!.id)
        assertNull(moved.on(monday))
    }

    @Test fun `dropping on another workout swaps them`() {
        val swapped = plan.withMoves(plan.movesFor("a", monday.plusDays(2)))
        assertEquals("b", swapped.on(monday)!!.id)
        assertEquals("a", swapped.on(monday.plusDays(2))!!.id)
    }

    @Test fun `reads and writes times and distances`() {
        Locale.setDefault(Locale.US)
        assertEquals(3520, parseClock("58:40"))
        assertEquals(3725, parseClock("1:02:05"))
        assertNull(parseClock("58"))
        assertNull(parseClock("5:75"))
        assertNull(parseClock("0:00"))
        assertEquals(10_700, parseKm("10,7"))
        assertNull(parseKm("-3"))
        assertEquals("10.7", km(10_700))
        assertEquals("7", km(7_000))
        assertEquals("5:29", clock(paceOf(10_700, 3520)))
    }
}
