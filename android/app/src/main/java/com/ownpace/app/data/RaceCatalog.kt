package com.ownpace.app.data

import java.io.IOException
import java.net.URL
import java.time.LocalDate
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

private const val ENDPOINT = "https://mcp.runmypace.com"
private const val SITE = "https://runmypace.com/"

data class CatalogRace(
    val slug: String,
    val name: String,
    val city: String,
    val date: LocalDate,
    val climbMeters: Int?,
    val url: String,
)

/** Heights in metres, evenly spaced from start to finish. */
data class CourseProfile(
    val heights: List<Float>,
    val estimated: Boolean,
)

/**
 * Race calendar and course profiles from Run My Pace (https://runmypace.com/mcp).
 * No key is needed; only the search text and the chosen race leave the phone.
 */
object RaceCatalog {
    suspend fun search(query: String, half: Boolean): List<CatalogRace> {
        suspend fun ask(text: String) = parseRaces(
            call(
                "search_races",
                JSONObject().put("query", text).put("distance", if (half) "half-marathon" else "marathon"),
            ),
        )
        // The catalogue does not know sponsor names, so those races are fetched by their city.
        val known = officialMatches(query).flatMap { match -> ask(match.catalogQuery).filter { it.slug == match.slug } }
        return (known + ask(query))
            .distinctBy { it.slug }
            .map { race -> officialName(race.slug)?.let { race.copy(name = it) } ?: race }
    }

    suspend fun profile(slug: String): CourseProfile? =
        parseProfile(call("get_race", JSONObject().put("race", slug).put("show", org.json.JSONArray().put("profile"))))

    internal fun parseRaces(response: String): List<CatalogRace> {
        val items = block(response, "list")?.optJSONArray("items") ?: return emptyList()
        return (0 until items.length()).mapNotNull { index ->
            val item = items.getJSONObject(index)
            val sub = item.optJSONArray("sub") ?: return@mapNotNull null
            val date = sub.optJSONObject(1)?.optString("d").orEmpty()
            val url = item.optString("url")
            // A race without a date or a link back to its page cannot be offered.
            if (date.isEmpty() || !url.startsWith(SITE)) return@mapNotNull null
            CatalogRace(
                slug = item.optString("slug"),
                name = item.optString("title"),
                city = sub.optString(0),
                date = runCatching { LocalDate.parse(date) }.getOrNull() ?: return@mapNotNull null,
                climbMeters = item.optJSONObject("value")?.takeIf { it.has("e") }?.getInt("e"),
                url = url,
            )
        }
    }

    internal fun parseProfile(response: String): CourseProfile? {
        val heights = block(response, "chart")?.optJSONArray("series")?.optJSONObject(0)?.optJSONArray("heights")
            ?: return null
        val values = (0 until heights.length()).map { heights.getDouble(it).toFloat() }
        if (values.size < 2) return null
        val note = JSONObject(response).getJSONObject("result").getJSONObject("structuredContent").optString("note")
        return CourseProfile(values, estimated = "estimated" in note)
    }

    private fun block(response: String, type: String): JSONObject? {
        val blocks = JSONObject(response).optJSONObject("result")
            ?.optJSONObject("structuredContent")?.optJSONArray("blocks") ?: return null
        return (0 until blocks.length()).map(blocks::getJSONObject).firstOrNull { it.optString("t") == type }
    }

    private suspend fun call(tool: String, arguments: JSONObject): String = withContext(Dispatchers.IO) {
        val body = JSONObject()
            .put("jsonrpc", "2.0")
            .put("id", 1)
            .put("method", "tools/call")
            .put("params", JSONObject().put("name", tool).put("arguments", arguments))
        val connection = URL(ENDPOINT).openConnection() as HttpsURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 15_000
            connection.readTimeout = 30_000
            connection.instanceFollowRedirects = false
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.setRequestProperty("Accept", "application/json, text/event-stream")
            connection.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = connection.responseCode
            if (code !in 200..299) throw HttpException(code)
            val text = connection.inputStream.use { it.readBytes() }.decodeToString()
            // The server may answer with plain JSON or with a single server-sent event.
            val json = text.lineSequence().firstOrNull { it.startsWith("data:") }?.removePrefix("data:") ?: text
            if (!json.trimStart().startsWith("{")) throw IOException("Unexpected answer")
            json
        } finally {
            connection.disconnect()
        }
    }
}
