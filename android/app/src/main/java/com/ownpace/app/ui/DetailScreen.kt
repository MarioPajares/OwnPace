package com.ownpace.app.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ownpace.app.R
import com.ownpace.app.domain.*
import java.time.LocalDate

@Composable
fun DetailScreen(state: UiState, workout: Workout, onBack: () -> Unit, onLog: () -> Unit, onMove: (LocalDate) -> Unit, onActivity: () -> Unit, onEdit: () -> Unit) {
    val log = state.data.logs[workout.id]
    val freeDays = state.data.plan.freeDaysFor(workout)
    var moving by rememberSaveable { mutableStateOf(false) }

    Screen(actions = {
        PrimaryButton(stringResource(if (log == null) R.string.mark_done else R.string.edit_result), onLog)
        if (log?.startedAt != null) {
            TextButton(onClick = onActivity, Modifier.fillMaxWidth()) { Text(stringResource(R.string.see_activity)) }
        }
        val canEdit = log == null && workout.kind != Kind.RACE
        val canMove = log == null && freeDays.isNotEmpty()
        if (canEdit || canMove) {
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (canEdit) LineButton(stringResource(R.string.edit_workout), Modifier.weight(1f), onEdit)
                if (canMove) LineButton(stringResource(R.string.move_day), Modifier.weight(1f)) { moving = true }
            }
        }
    }) {
        BackRow(onBack)
        Title(title(workout), workout.date.long())
        Rule(strong = true)
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Stat("${km(workout.meters)} km", stringResource(R.string.distance))
            // Words instead of figures are set smaller, to stay on one line.
            val words = workout.mainPace == null || paceLine(workout) == stringResource(R.string.by_feel)
            Stat(
                paceLine(workout).removeSuffix(" /km"), stringResource(R.string.pace), Modifier.weight(1f),
                style = if (words) MaterialTheme.typography.titleMedium else null,
            )
            Stat("${(workout.seconds + 30) / 60} min", stringResource(R.string.duration_approx))
        }
        Rule()
        // Long runs look for a route as hilly as the race.
        state.data.plan.course?.let { course ->
            if (workout.kind == Kind.LONG && course.terrain != Terrain.FLAT) {
                Muted(stringResource(R.string.climb, course.climbPerKm * workout.meters / 1000), Modifier.padding(top = 8.dp))
            }
        }
        log?.let {
            Text(
                "✓ " + stringResource(R.string.done_result, km(it.meters), clock(it.seconds)),
                Modifier.padding(top = 8.dp), color = Line.Ok,
            )
        }
        Profile(workout, Modifier.padding(top = 20.dp))

        workout.blocks.forEach { block -> BlockRows(block) }
        CopyDescription(workout)
    }

    if (moving) {
        AlertDialog(
            onDismissRequest = { moving = false },
            title = { Text(stringResource(R.string.move_day)) },
            text = {
                Column {
                    freeDays.forEach { day ->
                        TextButton(onClick = { onMove(day); moving = false }, Modifier.fillMaxWidth()) { Text(day.long()) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { moving = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** One part of the session: its steps, each with its pace. */
@Composable
private fun BlockRows(block: Block) {
    val section = stringResource(
        when (block.section) {
            Section.WARMUP -> R.string.section_warmup
            Section.MAIN -> R.string.section_main
            Section.COOLDOWN -> R.string.section_cooldown
        },
    )
    val repeats = if (block.repeats > 1) " · " + stringResource(R.string.repeat, block.repeats) else ""
    SectionTitle(section + repeats)
    block.steps.forEach { step ->
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stepName(step), Modifier.weight(1f).padding(end = 12.dp), style = MaterialTheme.typography.titleMedium)
            when {
                step.type == StepType.REST -> Text("${clock(step.rest)} min", style = MaterialTheme.typography.titleMedium)
                step.type.byEffort -> Muted(stringResource(R.string.by_feel))
                else -> Text("${clock(step.fastest)}–${clock(step.slowest)} /km", style = MaterialTheme.typography.titleMedium)
            }
        }
        Rule()
    }
}

@Composable
private fun stepName(step: Step): String = if (step.type == StepType.REST) stringResource(R.string.step_rest, step.rest) else stringResource(
    when (step.type) {
        StepType.FAST, StepType.THRESHOLD -> R.string.step_fast
        StepType.GOAL -> R.string.step_goal
        StepType.JOG -> R.string.step_jog
        StepType.UPHILL -> R.string.step_uphill
        StepType.DOWNHILL -> R.string.step_downhill
        StepType.RACE -> R.string.step_race
        else -> R.string.step_easy
    },
    distance(step.meters),
)

