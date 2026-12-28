package com.ownpace.app

import com.ownpace.app.domain.clockFromDigits
import org.junit.Assert.assertEquals
import org.junit.Test

class ClockInputTest {
    @Test
    fun digitsBecomeATime() {
        assertEquals("", clockFromDigits(""))
        assertEquals("50", clockFromDigits("50"))
        assertEquals("5:15", clockFromDigits("515"))
        assertEquals("50:00", clockFromDigits("5000"))
        assertEquals("1:45:00", clockFromDigits("14500"))
        assertEquals("12:00:00", clockFromDigits("120000"))
    }
}
