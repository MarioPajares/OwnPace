package com.ownpace.app.ui

import android.content.res.Resources
import com.ownpace.app.R
import com.ownpace.app.data.HttpException
import com.ownpace.app.data.IntervalsClient
import com.ownpace.app.data.PlanData
import com.ownpace.app.data.PlannedEvent
import com.ownpace.app.domain.*
import java.io.IOException
import java.security.GeneralSecurityException
import java.time.LocalDate
import org.json.JSONException

sealed interface SendState {
    data object Idle : SendState
    data object Sending : SendState
    data class Sent(val count: Int) : SendState
    data object NoKey : SendState
    data object BadKey : SendState
    data object Offline : SendState
    data class Error(val detail: String) : SendState
}

/** A year ahead, so that workouts left over from a cancelled or replaced plan are removed too. */
fun syncWindow(today: LocalDate): ClosedRange<LocalDate> = today..today.plusYears(1)

fun workoutsToSend(data: PlanData, today: LocalDate): List<Workout> {
    val window = syncWindow(today)
    return data.plan.workouts.filter { it.id !in data.logs && it.date in window }.sortedBy { it.date }
}

fun plannedEvents(workouts: List<Workout>, resources: Resources): List<PlannedEvent> =
    workouts.map { PlannedEvent(it.id, it.date, title(it, resources), description(it, resources)) }

private fun description(workout: Workout, resources: Resources) = intervalsText(
    workout,
    header = {
        resources.getString(
            when (it) {
                Section.WARMUP -> R.string.section_warmup
                Section.MAIN -> R.string.section_main
                Section.COOLDOWN -> R.string.section_cooldown
            },
        )
    },
    cue = {
        resources.getString(
            when (it) {
                StepType.FAST -> R.string.cue_fast
                StepType.JOG -> R.string.cue_jog
                StepType.RACE -> R.string.cue_race
                StepType.THRESHOLD -> R.string.cue_threshold
                StepType.HALF -> R.string.cue_half
                StepType.UPHILL -> R.string.cue_uphill
                StepType.DOWNHILL -> R.string.cue_downhill
                StepType.STEADY -> R.string.cue_steady
                StepType.REST -> R.string.cue_rest
                else -> R.string.cue_easy
            },
        )
    },
)

/** Uploads the workouts to Intervals.icu and turns failures into a state that can be shown. */
suspend fun upload(key: String, events: List<PlannedEvent>, window: ClosedRange<LocalDate>, keep: Set<String>): SendState =
    try {
        IntervalsClient(key).sync(events, window.start, window.endInclusive, keep)
        SendState.Sent(events.size)
    } catch (e: HttpException) {
        if (e.code == 401 || e.code == 403) SendState.BadKey else SendState.Error("HTTP ${e.code}")
    } catch (e: IOException) {
        SendState.Offline
    } catch (e: JSONException) {
        SendState.Error("JSON")
    }
