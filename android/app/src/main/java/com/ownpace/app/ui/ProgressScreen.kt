package com.ownpace.app.ui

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
    val due = plan.workouts.filter { it.date <= today || it.id in data.logs }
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
        Muted(stringResource(R.string.since, since.dayMonth()))
        Text(stringResource(R.string.progress_title), style = MaterialTheme.typography.headlineLarge)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(km(inPlan.sumOf { it.meters }), style = MaterialTheme.typography.displayLarge)
            Muted(stringResource(R.string.km_run), Modifier.padding(start = 10.dp, bottom = 14.dp))
        }

        if (!plan.isEmpty) {
            SectionTitle(stringResource(R.string.km_per_week))
            WeekChart(planned, done, current)
            Row(Modifier.fillMaxWidth()) {
                planned.indices.forEach {
                    Text(if (planned.size <= 14 || it % 2 == 0) "${it + 1}" else "", Modifier.weight(1f), maxLines = 1, color = Line.Muted, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall)
                }
            }
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Text("● " + stringResource(R.string.done_label), color = Line.Ok, style = MaterialTheme.typography.labelMedium)
                Text("● " + stringResource(R.string.planned), color = Line.Rail, style = MaterialTheme.typography.labelMedium)
            }

            SectionTitle(stringResource(R.string.completed))
            Text(stringResource(R.string.x_of_y, completed, due.size), style = MaterialTheme.typography.titleLarge)
        }

        SectionTitle(stringResource(R.string.latest))
        if (logged.isEmpty()) Muted(stringResource(R.string.no_logs))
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
            HorizontalDivider(color = Line.Divider)
        }
    }
}

/** Results of an earlier plan have ids ending in their planned date. */
fun dateOf(log: RunLog, workout: Workout?, moves: Map<String, LocalDate> = emptyMap()): LocalDate? =
    workout?.date ?: log.startedAt?.toLocalDate() ?: moves[log.workoutId]
        ?: runCatching { LocalDate.parse(log.workoutId.takeLast(10)) }.getOrNull()

@Composable
private fun WeekChart(planned: List<Int>, done: List<Int>, current: Int) {
    val description = planned.indices.joinToString(". ") { "S${it + 1}: ${km(done[it])} / ${km(planned[it])} km" }
    Canvas(Modifier.fillMaxWidth().height(120.dp).semantics { contentDescription = description }) {
        val max = maxOf(planned.max(), done.max(), 1).toFloat()
        val step = size.width / planned.size
        val pad = 10.dp.toPx()
        fun point(i: Int, meters: Int) = Offset(step * (i + 0.5f), size.height - pad - (size.height - 2 * pad) * meters / max)

        for (i in 1 until planned.size) {
            drawLine(Line.Rail, point(i - 1, planned[i - 1]), point(i, planned[i]), 6.dp.toPx(), StrokeCap.Round)
        }
        planned.indices.forEach { drawCircle(Line.Text, 5.dp.toPx(), point(it, planned[it])) }
        for (i in 1 until current) {
            drawLine(Line.Ok, point(i - 1, done[i - 1]), point(i, done[i]), 6.dp.toPx(), StrokeCap.Round)
        }
        (0 until current).forEach {
            drawCircle(Line.Text, 8.dp.toPx(), point(it, done[it]))
            drawCircle(if (it == current - 1) Line.Now else Line.Ok, 6.dp.toPx(), point(it, done[it]))
        }
    }
}
