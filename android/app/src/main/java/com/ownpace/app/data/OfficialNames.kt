package com.ownpace.app.data

import java.text.Normalizer

/**
 * Official names for races the catalogue lists under a generic English one, so they can be
 * found and shown as runners know them. Add an entry only with the name the organiser uses.
 */
data class OfficialName(val slug: String, val name: String, val catalogQuery: String)

private val OFFICIAL_NAMES = listOf(
    OfficialName("madrid-half-marathon", "Movistar Madrid Medio Maratón", "Madrid"),
)

/** Lower case without accents, so "maraton" matches "Maratón". */
private fun plain(text: String) =
    Normalizer.normalize(text, Normalizer.Form.NFD).replace(Regex("\\p{M}"), "").lowercase()

/** The known races whose official name contains every word typed. */
fun officialMatches(query: String): List<OfficialName> {
    val words = plain(query).split(' ').filter { it.isNotEmpty() }
    if (words.isEmpty()) return emptyList()
    return OFFICIAL_NAMES.filter { known -> words.all { it in plain(known.name) } }
}

fun officialName(slug: String): String? = OFFICIAL_NAMES.firstOrNull { it.slug == slug }?.name
