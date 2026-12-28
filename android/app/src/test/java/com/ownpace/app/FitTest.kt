package com.ownpace.app

import com.ownpace.app.domain.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class FitTest {
    @Test fun `laps survive encoding`() {
        val laps = listOf(Lap(1000, 300, 150), Lap(400, 90, null))
        assertEquals(laps, Fit.decodeLaps(Fit.encodeLaps(laps)))
    }

    @Test fun `rejects files that are not FIT or are truncated`() {
        assertThrows(FitException::class.java) { Fit.parse(ByteArray(0)) }
        assertThrows(FitException::class.java) { Fit.parse("this is not a fit".toByteArray()) }
        val cut = byteArrayOf(14, 16, 0, 0, 100, 0, 0, 0) + ".FIT".toByteArray() + ByteArray(10)
        assertThrows(FitException::class.java) { Fit.parse(cut) }
    }
}
