package com.ownpace.app.data

import android.util.Base64
import java.io.IOException
import java.net.URL
import java.time.LocalDate
import java.util.zip.GZIPInputStream
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private const val API = "https://intervals.icu/api/v1"
private const val BASE = "$API/athlete/0/events"
private const val PREFIX = "ownpace-"

private val RUN_TYPES = setOf("Run", "TrailRun", "VirtualRun")

/** A finished run that Intervals.icu received from the watch. */
data class RemoteRun(val id: String, val hasFit: Boolean)

class HttpException(val code: Int) : IOException()

data class PlannedEvent(val workoutId: String, val date: LocalDate, val name: String, val description: String)

class IntervalsClient(private val apiKey: String) {
    /**
     * Leaves in the calendar, between [from] and [to], exactly these workouts of the app.
     * Events from other sources and those in [keep] (already done) are left alone.
     */
    suspend fun sync(events: List<PlannedEvent>, from: LocalDate, to: LocalDate, keep: Set<String>) =
        withContext(Dispatchers.IO) {
            val existing = JSONArray(request("GET", "$BASE?oldest=$from&newest=$to&category=WORKOUT"))
            val sent = mutableSetOf<Long>()
            if (events.isNotEmpty()) {
                val body = JSONArray()
                events.forEach {
                    body.put(
                        JSONObject()
                            .put("category", "WORKOUT")
                            .put("type", "Run")
                            .put("target", "PACE")
                            .put("start_date_local", "${it.date}T00:00:00")
                            .put("name", it.name)
                            .put("description", it.description)
                            .put("external_id", PREFIX + it.workoutId),
                    )
                }
                // Create first, delete afterwards: if something fails, no workout is lost.
                val created = JSONArray(request("POST", "$BASE/bulk?upsert=true", body.toString()))
                for (i in 0 until created.length()) sent += created.getJSONObject(i).getLong("id")
            }
            val stale = JSONArray()
            for (i in 0 until existing.length()) {
                val event = existing.getJSONObject(i)
                val external = event.optString("external_id")
                if (external.startsWith(PREFIX) && external.removePrefix(PREFIX) !in keep && event.getLong("id") !in sent) {
                    stale.put(JSONObject().put("id", event.getLong("id")))
                }
            }
            if (stale.length() > 0) request("PUT", "$BASE/bulk-delete", stale.toString())
        }

    suspend fun runs(from: LocalDate, to: LocalDate): List<RemoteRun> = withContext(Dispatchers.IO) {
        val activities = JSONArray(request("GET", "$API/athlete/0/activities?oldest=$from&newest=${to}T23:59:59"))
        (0 until activities.length()).map { activities.getJSONObject(it) }
            .filter { it.optString("type") in RUN_TYPES }
            .map { RemoteRun(it.getString("id"), it.optString("file_type") == "fit") }
    }

    /** The watch's .fit; if the original has another format, the one Intervals.icu generates. */
    suspend fun fit(run: RemoteRun): ByteArray = withContext(Dispatchers.IO) {
        val bytes = download("GET", "$API/activity/${run.id}/${if (run.hasFit) "file" else "fit-file"}")
        // Files arrive gzip-compressed.
        val gzip = bytes.size > 2 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte()
        if (gzip) GZIPInputStream(bytes.inputStream()).use { it.readBytes() } else bytes
    }

    private fun request(method: String, url: String, body: String? = null): String =
        download(method, url, body).decodeToString()

    private fun download(method: String, url: String, body: String? = null): ByteArray {
        val connection = URL(url).openConnection() as HttpsURLConnection
        try {
            connection.requestMethod = method
            connection.connectTimeout = 15_000
            connection.readTimeout = 30_000
            connection.instanceFollowRedirects = false
            val credentials = Base64.encodeToString("API_KEY:$apiKey".toByteArray(), Base64.NO_WRAP)
            connection.setRequestProperty("Authorization", "Basic $credentials")
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connection.outputStream.use { it.write(body.toByteArray()) }
            }
            val code = connection.responseCode
            if (code !in 200..299) throw HttpException(code)
            return connection.inputStream.use { it.readBytes() }
        } finally {
            connection.disconnect()
        }
    }
}
