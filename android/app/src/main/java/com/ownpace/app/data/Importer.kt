package com.ownpace.app.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.ownpace.app.domain.Fit
import com.ownpace.app.domain.FitException
import com.ownpace.app.domain.FitRun
import com.ownpace.app.domain.Plan
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.first

private val Context.imports by preferencesDataStore("imports")
private val SEEN = stringSetPreferencesKey("activities")
private const val DAYS_BACK = 30L
private const val FREE = "fit-"

/**
 * The result an imported run leaves: it completes that day's workout if it is
 * pending or was logged by hand; otherwise it is kept as a free run.
 */
fun importedLog(run: FitRun, plan: Plan, logs: Map<String, RunLog>, zone: ZoneId): RunLog {
    val workout = plan.on(Instant.ofEpochSecond(run.startedAt).atZone(zone).toLocalDate())
    val manual = workout?.let { logs[it.id] }
    val id = if (workout != null && manual?.startedAt == null) workout.id else "$FREE${run.startedAt}"
    val previous = logs[id]
    return RunLog(
        workoutId = id,
        meters = run.meters,
        seconds = run.seconds,
        effort = previous?.effort ?: 1,
        note = previous?.note.orEmpty(),
        startedAt = run.startedAt,
        avgHeartRate = run.avgHeartRate,
        maxHeartRate = run.maxHeartRate,
        ascent = run.ascent,
        laps = Fit.encodeLaps(run.laps),
    )
}

/**
 * Free runs that now have a pending workout on their day: for example, when the workout
 * was added or moved after importing them. Returns each one with its linked version.
 */
fun links(plan: Plan, logs: Map<String, RunLog>, zone: ZoneId): List<Pair<RunLog, RunLog>> {
    val taken = logs.keys.toMutableSet()
    return logs.values
        .filter { it.workoutId.startsWith(FREE) && it.startedAt != null }
        .sortedByDescending { it.meters }
        .mapNotNull { free ->
            val day = Instant.ofEpochSecond(free.startedAt!!).atZone(zone).toLocalDate()
            val workout = plan.on(day) ?: return@mapNotNull null
            if (taken.add(workout.id)) free to free.copy(workoutId = workout.id) else null
        }
}

/** Brings from Intervals.icu the runs the app does not know yet. */
class Importer(private val context: Context, private val repository: Repository) {
    /** Returns how many new runs were saved. */
    suspend fun import(key: String, today: LocalDate): Int {
        // First, what needs no connection.
        val stored = repository.data.first()
        links(stored.plan, stored.logs, ZoneId.systemDefault()).forEach { (free, linked) ->
            repository.save(linked)
            repository.deleteLog(free.workoutId)
        }

        val client = IntervalsClient(key)
        // What was already imported is not downloaded again, so a deleted activity stays deleted.
        val seen = context.imports.data.first()[SEEN].orEmpty()
        val fresh = client.runs(today.minusDays(DAYS_BACK), today).filter { it.id !in seen }
        val downloaded = fresh.map { remote ->
            remote to try {
                Fit.parse(client.fit(remote))
            } catch (e: FitException) {
                null
            }
        }

        val data = repository.data.first()
        val logs = data.logs.toMutableMap()
        var count = 0
        // With two runs on the same day, the longest one is the workout.
        downloaded.mapNotNull { it.second }.sortedByDescending { it.meters }.forEach { run ->
            if (logs.values.none { it.startedAt == run.startedAt }) {
                val log = importedLog(run, data.plan, logs, ZoneId.systemDefault())
                repository.save(log)
                logs[log.workoutId] = log
                count++
            }
        }
        // Those that could not be read are retried next time.
        val read = downloaded.filter { it.second != null }.map { it.first.id }
        context.imports.edit { it[SEEN] = it[SEEN].orEmpty() + read }
        return count
    }
}
