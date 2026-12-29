package com.ownpace.app.ui

import androidx.compose.foundation.background
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ownpace.app.R
import com.ownpace.app.data.RunLog
import com.ownpace.app.domain.*
import java.time.LocalDate

@Composable
fun ProgressScreen(state: UiState, onOpen: (String) -> Unit, onActivity: (String) -> Unit) {
    val (data, today) = state
    val plan = data.plan
    val current = plan.weekOf(today)
    val planned = (1..plan.weeks).map { week -> plan.inWeek(week).sumOf { it.meters } }
    val done = (1..plan.weeks).map { week -> plan.inWeek(week).sumOf { data.logs[it.id]?.meters ?: 0 } }
    val completed = plan.workouts.count { it.id in data.logs }
    // Only plan workouts count here: free runs show up in the calendar.
    val workouts = plan.workouts.associateBy { it.id }
    val inPlan = data.logs.values.filter { plan.isEmpty || it.workoutId in workouts }
    val logged = inPlan
        .filter { it.meters > 0 }
        .mapNotNull { log -> dateOf(log, workouts[log.workoutId], data.moves)?.let { it to log } }
        .sortedByDescending { it.first }
    val since = minOf(plan.start, today, logged.lastOrNull()?.first ?: today)

    Screen {
        ScreenHeader(stringResource(R.string.since, since.dayMonth()), stringResource(R.string.progress_title))
        Rule(strong = true)
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
            Figure(km(inPlan.sumOf { it.meters }), stringResource(R.string.km_run), Modifier.weight(1f))
            if (!plan.isEmpty) {
                // Out of the whole plan, so it reads well before the first workout is due.
                Figure(stringResource(R.string.x_of_y, completed, plan.workouts.size), stringResource(R.string.completed), Modifier.weight(1f))
            }
        }
        Rule()

        if (!plan.isEmpty) {
            Heading(stringResource(R.string.km_per_week))
            WeekBars(planned, done, current)
        }

        Heading(stringResource(R.string.latest))
        if (logged.isEmpty()) Muted(stringResource(R.string.no_logs), Modifier.padding(top = 10.dp))
        logged.take(10).forEach { (date, log) ->
            val workout = workouts[log.workoutId]
            val open = { if (log.startedAt != null) onActivity(log.workoutId) else onOpen(log.workoutId) }
            Surface(onClick = open, color = Line.Bg) {
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        workout?.let { Text(title(it)) }
                        Muted("${date.format("d MMM")}, ${km(log.meters)} km")
                    }
                    Text("${clock(paceOf(log.meters, log.seconds))} /km", style = MaterialTheme.typography.titleMedium)
                }
            }
            Rule()
        }
    }
}

@Composable
private fun Figure(value: String, label: String, modifier: Modifier) {
    Column(modifier) {
        Muted(label)
        Text(value, style = MaterialTheme.typography.displayMedium)
    }
}

/** Results of an earlier plan have ids ending in their planned date. */
fun dateOf(log: RunLog, workout: Workout?, moves: Map<String, LocalDate> = emptyMap()): LocalDate? =
    workout?.date ?: log.startedAt?.toLocalDate() ?: moves[log.workoutId]
        ?: runCatching { LocalDate.parse(log.workoutId.takeLast(10)) }.getOrNull()

/** One bar per week: the planned distance behind, what was run on top. */
@Composable
private fun WeekBars(planned: List<Int>, done: List<Int>, current: Int) {
    val max = maxOf(planned.max(), done.max(), 1).toFloat()
    Column(Modifier.padding(top = 8.dp)) {
        planned.indices.forEach { i ->
            val now = i == current - 1
            val amount = if (done[i] > 0) "${km(done[i])} / ${km(planned[i])} km" else "${km(planned[i])} km"
            Row(
                Modifier.fillMaxWidth().height(30.dp).clearAndSetSemantics { contentDescription = "S${i + 1}: $amount" },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "${i + 1}", Modifier.width(28.dp), color = if (now) Line.Now else Line.Text,
                    style = MaterialTheme.typography.titleMedium,
                )
                Box(Modifier.weight(1f).height(16.dp)) {
                    Box(Modifier.fillMaxWidth(planned[i] / max).fillMaxHeight().background(if (now) Line.Now else Line.Rail))
                    if (done[i] > 0) Box(Modifier.fillMaxWidth(done[i] / max).height(8.dp).align(Alignment.CenterStart).background(Line.Text))
                }
                Text(amount, Modifier.widthIn(min = 76.dp).padding(start = 10.dp), textAlign = TextAlign.End, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}
