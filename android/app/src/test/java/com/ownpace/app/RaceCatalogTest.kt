package com.ownpace.app.data

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RaceCatalogTest {
    private fun response(block: String, note: String = "") =
        """{"jsonrpc":"2.0","id":1,"result":{"structuredContent":{"note":"$note","blocks":[$block]}}}"""

    @Test
    fun readsRacesAndSkipsUnusableOnes() {
        val list = """{"t":"list","items":[
            {"title":"City Half","sub":["Town",{"d":"2027-04-04"}],"value":{"e":176},"slug":"city-half","url":"https://runmypace.com/race/city-half"},
            {"title":"No climb","sub":["Town",{"d":"2027-05-01"}],"slug":"no-climb","url":"https://runmypace.com/race/no-climb"},
            {"title":"No date","sub":["Town"],"slug":"no-date","url":"https://runmypace.com/race/no-date"},
            {"title":"Elsewhere","sub":["Town",{"d":"2027-05-01"}],"slug":"x","url":"https://example.com/x"}]}"""
        val races = RaceCatalog.parseRaces(response(list))
        assertEquals(listOf("city-half", "no-climb", "no-date"), races.map { it.slug })
        assertNull(races[2].date)
        assertEquals(LocalDate.of(2027, 4, 4), races[0].date)
        assertEquals(176, races[0].climbMeters)
        assertNull(races[1].climbMeters)
    }

    @Test
    fun readsTheProfile() {
        val chart = """{"t":"chart","series":[{"heights":[21.5,22,10]}]}"""
        val profile = RaceCatalog.parseProfile(response(chart, "Heights estimated from terrain data"))!!
        assertEquals(listOf(21.5f, 22f, 10f), profile.heights)
        assertEquals(true, profile.estimated)
        assertNull(RaceCatalog.parseProfile(response("""{"t":"list","items":[]}""")))
    }
}
