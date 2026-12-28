package com.ownpace.app

import com.ownpace.app.data.RunLog
import com.ownpace.app.data.importedLog
import com.ownpace.app.data.links
import com.ownpace.app.domain.*
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Test

class ImporterTest {
    private val day = LocalDate.of(2027, 1, 4)
    private val workout = Workout("w1", day, 1, Kind.EASY, emptyList())
    private val plan = Plan(day, 1, listOf(workout))
    private val startedAt = day.atTime(8, 0).toEpochSecond(ZoneOffset.UTC)
    private val run = FitRun(startedAt, 5000, 1500, 150, 170, 20, listOf(Lap(1000, 300, 150)))

    private fun import(logs: Map<String, RunLog> = emptyMap(), of: FitRun = run) =
        importedLog(of, plan, logs, ZoneOffset.UTC)

    @Test fun `completes the workout of that day`() {
        assertEquals("w1", import().workoutId)
        assertEquals(5000, import().meters)
    }

    @Test fun `keeps the effort and note typed by hand`() {
        val log = import(mapOf("w1" to RunLog("w1", 4000, 1400, 3, "hot")))
        assertEquals("w1", log.workoutId)
        assertEquals(3, log.effort)
        assertEquals("hot", log.note)
    }

    @Test fun `without a pending workout it stays a free run`() {
        val taken = mapOf("w1" to RunLog("w1", 4000, 1400, 1, "", startedAt = startedAt - 3600))
        assertEquals("fit-$startedAt", import(taken).workoutId)
        assertEquals("fit-${startedAt - 86400}", import(of = run.copy(startedAt = startedAt - 86400)).workoutId)
    }

    @Test fun `links a free run to a workout added later`() {
        val free = RunLog("fit-$startedAt", 5000, 1500, 2, "good", startedAt = startedAt)
        val (old, linked) = links(plan, mapOf(free.workoutId to free), ZoneOffset.UTC).single()
        assertEquals(free, old)
        assertEquals(free.copy(workoutId = "w1"), linked)
        val taken = mapOf(free.workoutId to free, "w1" to RunLog("w1", 4000, 1400, 1, ""))
        assertEquals(0, links(plan, taken, ZoneOffset.UTC).size)
    }
}
