package com.ownpace.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.res.pluralStringResource
import com.ownpace.app.domain.Plan
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import com.ownpace.app.domain.Workout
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
    // A generated plan may start in the middle of its first week.
    val firstDay = plan.workouts.firstOrNull()?.date?.takeIf { plan.course != null } ?: plan.start
    val upcoming = !plan.isEmpty && today < firstDay
    val workout = plan.on(today)
    val next = plan.nextAfter(today)
    val target = workout ?: next
    val runs = data.logs.values.filter { it.startedAt?.toLocalDate() == today }.sortedBy { it.startedAt }
    val week = if (plan.isEmpty) 0 else plan.weekOf(if (upcoming) firstDay else today)
    val inWeek = if (plan.isEmpty) emptyList() else plan.inWeek(week)

    Screen(actions = {
        if (plan.isEmpty) PrimaryButton(stringResource(R.string.create_plan), onNewPlan)
        if (target != null) {
            val label = when {
                workout != null -> R.string.see_workout
                upcoming -> R.string.see_first
                else -> R.string.see_next
            }
            PrimaryButton(stringResource(label)) { onOpen(target.id) }
        }
    }) {
        ScreenHeader(
            if (upcoming || plan.isEmpty) today.long() else stringResource(R.string.date_and_week, today.long(), week, plan.weeks),
            stringResource(R.string.tab_today),
        )

        if (plan.isEmpty) {
            Text(stringResource(R.string.no_plan), style = MaterialTheme.typography.headlineSmall)
        } else if (upcoming) {
            Countdown(plan, today, firstDay)
        } else if (workout == null) {
            Rule(strong = true)
            Text(
                stringResource(if (next == null) R.string.plan_finished else R.string.rest_day),
                Modifier.padding(top = 12.dp), style = MaterialTheme.typography.headlineMedium,
            )
        } else {
            Rule(strong = true)
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(title(workout), style = MaterialTheme.typography.headlineSmall)
                    Muted(paceLine(workout))
                }
                Text(km(workout.meters), style = MaterialTheme.typography.displayMedium)
                Text(" km", Modifier.padding(bottom = 8.dp), style = MaterialTheme.typography.titleMedium)
            }
            data.logs[workout.id]?.let {
                Text("✓ " + stringResource(R.string.done_result, km(it.meters), clock(it.seconds)), color = Line.Ok)
            }
            Profile(workout, Modifier.padding(top = 12.dp))
        }

        if (runs.isNotEmpty()) {
            SectionTitle(stringResource(R.string.todays_runs), top = 20.dp)
            runs.forEach { run ->
                Surface(onClick = { onActivity(run.workoutId) }, color = Line.Bg) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        Text(stringResource(R.string.done_result, km(run.meters), clock(run.seconds)), color = Line.Ok)
                        Text("${clock(paceOf(run.meters, run.seconds))} /km", style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }

        if (inWeek.isNotEmpty()) {
            Heading(stringResource(R.string.week_number, week), "${km(inWeek.sumOf { it.meters })} km")
            // The next one to run stands out.
            val focus = inWeek.firstOrNull { it.date >= today && it.id !in data.logs }
            inWeek.forEach { WeekRow(it, it == focus, it.id in data.logs, onOpen) }
        }

        // Only when the list above does not already show it.
        if (next != null && inWeek.none { it.id == next.id }) {
            Heading(stringResource(R.string.next))
            WeekRow(next, false, false, onOpen)
        }
    }
}

/** How long until race day, before the plan starts. */
@Composable
private fun Countdown(plan: Plan, today: LocalDate, firstDay: LocalDate) {
    val race = plan.raceDate
    val dark = Line.palette == DarkPalette
    val background = if (dark) Line.Raised else Line.Text
    val foreground = if (dark) Line.Text else Line.Bg
    Column(Modifier.fillMaxWidth().background(background).padding(horizontal = 20.dp, vertical = 16.dp)) {
        if (race != null) {
            val name = plan.name.ifBlank { stringResource(R.string.race) }
            Text("$name · ${race.dayMonth()}", color = foreground, style = MaterialTheme.typography.bodyMedium)
            Row(verticalAlignment = Alignment.Bottom) {
                val days = ChronoUnit.DAYS.between(today, race).toInt()
                Text("$days", color = foreground, style = MaterialTheme.typography.displayLarge)
                Text(
                    pluralStringResource(R.plurals.days_to_race, days),
                    Modifier.padding(start = 10.dp, bottom = 10.dp), color = foreground, style = MaterialTheme.typography.titleLarge,
                )
            }
        }
        Text(stringResource(R.string.starts_on, firstDay.dayMonth()), color = foreground, style = MaterialTheme.typography.bodyMedium)
    }
}

/** One workout of the week: day, name and distance. */
@Composable
private fun WeekRow(workout: Workout, focus: Boolean, done: Boolean, onOpen: (String) -> Unit) {
    val letter = stringResource(R.string.week_letters)[workout.date.dayOfWeek.value - 1]
    Column(Modifier.clickable { onOpen(workout.id) }) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "$letter ${workout.date.dayOfMonth}", Modifier.width(56.dp),
                color = if (focus) Line.Now else Line.Muted, style = MaterialTheme.typography.titleMedium,
            )
            Text(title(workout), Modifier.weight(1f).padding(end = 8.dp), style = MaterialTheme.typography.bodyLarge)
            if (done) Text("✓ ", color = Line.Ok, style = MaterialTheme.typography.titleMedium)
            Text("${km(workout.meters)} km", style = MaterialTheme.typography.titleMedium)
        }
        Rule()
    }
}
