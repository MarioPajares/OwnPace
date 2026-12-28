package com.ownpace.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.ownpace.app.R
import com.ownpace.app.domain.*

@Composable
fun TodayScreen(state: UiState, onOpen: (String) -> Unit, onActivity: (String) -> Unit, onNewPlan: () -> Unit) {
    val (data, today) = state
    val plan = data.plan
    val upcoming = !plan.isEmpty && today < plan.start
    val workout = plan.on(today)
    val next = plan.nextAfter(today)
    val target = workout ?: next
    val runs = data.logs.values.filter { it.startedAt?.toLocalDate() == today }.sortedBy { it.startedAt }

    Screen(actions = {
        if (plan.isEmpty) PrimaryButton(stringResource(R.string.create_plan), onNewPlan)
        if (target != null) {
            PrimaryButton(stringResource(if (workout != null) R.string.see_workout else R.string.see_next)) { onOpen(target.id) }
        }
    }) {
        Muted(if (upcoming || plan.isEmpty) today.long() else stringResource(R.string.date_and_week, today.long(), plan.weekOf(today), plan.weeks))
        Text(stringResource(if (upcoming) R.string.soon_title else R.string.today_title), style = MaterialTheme.typography.headlineLarge)
        if (!upcoming && !plan.isEmpty) WeekLine(state)

        Card(
            Modifier.fillMaxWidth().padding(top = 8.dp),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = Line.Raised, contentColor = Line.Text),
        ) {
            Column(Modifier.padding(16.dp)) {
                if (plan.isEmpty) {
                    Text(stringResource(R.string.no_plan), style = MaterialTheme.typography.headlineSmall)
                } else if (upcoming) {
                    Text(stringResource(R.string.starts_on, plan.start.dayMonth()), style = MaterialTheme.typography.headlineSmall)
                    Muted(stringResource(R.string.starts_hint))
                } else if (workout == null) {
                    val finished = next == null
                    Text(stringResource(if (finished) R.string.plan_finished else R.string.rest_day), style = MaterialTheme.typography.headlineSmall)
                    Muted(stringResource(if (finished) R.string.plan_finished_hint else R.string.rest_hint))
                } else {
                    KindTag(workout.kind)
                    Text(title(workout), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.headlineSmall)
                    data.logs[workout.id]?.let {
                        Text(stringResource(R.string.done_result, km(it.meters), clock(it.seconds)), color = Line.Ok)
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Stat(km(workout.meters), "km")
                        Stat("${(workout.seconds + 30) / 60}", stringResource(R.string.min_approx))
                        workout.mainPace?.let {
                            Stat(clock(it), stringResource(if (workout.intervals != null) R.string.pace_intervals else R.string.per_km))
                        }
                    }
                    Profile(workout, Modifier.padding(top = 12.dp))
                }
            }
        }

        if (runs.isNotEmpty()) {
            SectionTitle(stringResource(R.string.todays_runs))
            runs.forEach { run ->
                Surface(onClick = { onActivity(run.workoutId) }, color = Line.Bg) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        Text(stringResource(R.string.done_result, km(run.meters), clock(run.seconds)), color = Line.Ok)
                        Text("${clock(paceOf(run.meters, run.seconds))} /km", style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }

        if (next != null) {
            SectionTitle(stringResource(R.string.next))
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text(stringResource(R.string.next_line, next.date.format("EEEE d"), title(next)), Modifier.weight(1f))
                Text("${km(next.meters)} km", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

/** The week as a line with seven stops. */
@Composable
private fun WeekLine(state: UiState) {
    val (data, today) = state
    val monday = data.plan.weekStart(data.plan.weekOf(today))
    Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        (0L..6L).forEach { offset ->
            val date = monday.plusDays(offset)
            val done = data.plan.on(date)?.let { data.logs[it.id] } != null
            val isToday = date == today
            val letter = stringResource(R.string.week_letters)[offset.toInt()].toString()
            val description = date.long() + when {
                done -> ", " + stringResource(R.string.done)
                isToday -> ", " + stringResource(R.string.today)
                else -> ""
            }
            Column(
                Modifier.weight(1f).clearAndSetSemantics { contentDescription = description },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(letter, color = if (isToday) Line.Text else Line.Muted, style = MaterialTheme.typography.labelMedium)
                Canvas(Modifier.fillMaxWidth().height(34.dp)) {
                    val c = center
                    val from = if (offset == 0L) c.x else 0f
                    val to = if (offset == 6L) c.x else size.width
                    drawLine(Line.Divider, Offset(from, c.y), Offset(to, c.y), 6.dp.toPx())
                    when {
                        done -> {
                            drawCircle(Line.Ok, 11.dp.toPx(), c)
                            val u = 1.dp.toPx()
                            drawLine(Line.Bg, c + Offset(-5 * u, 0f), c + Offset(-u, 4 * u), 2.5f * u)
                            drawLine(Line.Bg, c + Offset(-u, 4 * u), c + Offset(5 * u, -4 * u), 2.5f * u)
                        }
                        isToday -> {
                            drawCircle(Line.Now, 14.dp.toPx(), c)
                            drawCircle(Line.Text, 7.dp.toPx(), c)
                        }
                        else -> {
                            drawCircle(Line.Rail, 11.dp.toPx(), c)
                            drawCircle(Line.Bg, 7.dp.toPx(), c)
                        }
                    }
                }
            }
        }
    }
}
