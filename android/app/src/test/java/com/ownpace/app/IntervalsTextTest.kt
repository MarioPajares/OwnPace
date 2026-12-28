package com.ownpace.app

import com.ownpace.app.domain.*
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class IntervalsTextTest {
    @Test fun `hills have no target pace`() {
        val hills = listOf(Step(StepType.UPHILL, 300, 320, 320, 320), Step(StepType.DOWNHILL, 300, 390, 390, 390))
        val workout = Workout("w1", LocalDate.of(2027, 1, 6), 1, Kind.HILLS, listOf(Block(Section.MAIN, hills, repeats = 8)))
        assertEquals(
            """
            MAIN 8x
            - UPHILL 300mtr intensity=interval
            - DOWNHILL 300mtr intensity=recovery
            """.trimIndent(),
            intervalsText(workout, { it.name }, { it.name }),
        )
    }
}
