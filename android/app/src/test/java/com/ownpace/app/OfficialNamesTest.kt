package com.ownpace.app

import com.ownpace.app.data.officialMatches
import org.junit.Assert.assertEquals
import org.junit.Test

class OfficialNamesTest {
    private fun slugs(query: String) = officialMatches(query).map { it.slug }

    @Test
    fun findsARaceByItsOfficialName() {
        assertEquals(listOf("madrid-half-marathon"), slugs("Movistar"))
        assertEquals(listOf("madrid-half-marathon"), slugs("movistar medio maraton"))
        assertEquals(emptyList<String>(), slugs("Valencia"))
        assertEquals(emptyList<String>(), slugs("   "))
    }
}
