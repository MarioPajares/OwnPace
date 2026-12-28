package com.ownpace.app.ui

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
fun DetailScreen(state: UiState, workout: Workout, onBack: () -> Unit, onLog: () -> Unit, onMove: (LocalDate) -> Unit, onActivity: () -> Unit) {
    val log = state.data.logs[workout.id]
    val freeDays = state.data.plan.freeDaysFor(workout)
    var moving by rememberSaveable { mutableStateOf(false) }

    Screen(actions = {
        PrimaryButton(stringResource(if (log == null) R.string.mark_done else R.string.edit_result), onLog)
        if (log?.startedAt != null) {
            TextButton(onClick = onActivity, Modifier.fillMaxWidth()) { Text(stringResource(R.string.see_activity)) }
        }
        if (log == null && freeDays.isNotEmpty()) {
            OutlinedButton(
                onClick = { moving = true },
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp).heightIn(min = 48.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Line.Text),
            ) { Text(stringResource(R.string.move_day), style = MaterialTheme.typography.labelLarge) }
        }
    }) {
        BackRow(workout.date.long(), onBack)
        KindTag(workout.kind)
        Text(title(workout), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.headlineLarge)
        Muted(summary(workout))
        log?.let {
            Text("✓ " + stringResource(R.string.done_result, km(it.meters), clock(it.seconds)), color = Line.Ok)
        }
        Profile(workout, Modifier.padding(top = 12.dp))

        workout.blocks.forEach { block ->
            SectionTitle(
                stringResource(
                    when (block.section) {
                        Section.WARMUP -> R.string.section_warmup
                        Section.MAIN -> R.string.section_main
                        Section.COOLDOWN -> R.string.section_cooldown
                    },
                ),
            )
            BlockCard(block)
        }


        Description(workout)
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

@Composable
private fun BlockCard(block: Block) {
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min)
            .clip(RoundedCornerShape(14.dp)).background(Line.Raised),
    ) {
        val accent = if (block.section == Section.MAIN) Line.Now else Line.Rail
        Box(Modifier.width(6.dp).fillMaxHeight().background(accent))
        Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
            if (block.repeats > 1) {
                Text(stringResource(R.string.repeat, block.repeats), color = Line.Now, style = MaterialTheme.typography.titleMedium)
            }
            block.steps.forEachIndexed { index, step ->
                if (index > 0) HorizontalDivider(color = Line.Divider)
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stepName(step), style = MaterialTheme.typography.titleMedium)
                        Muted(stepNote(step))
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        if (step.type == StepType.REST) {
                            Text(clock(step.rest), style = MaterialTheme.typography.titleMedium)
                            Muted("min")
                        } else if (step.type.byEffort) {
                            Muted(stringResource(R.string.by_feel))
                        } else {
                            Text("${clock(step.fastest)}–${clock(step.slowest)}", style = MaterialTheme.typography.titleMedium)
                            Muted("/km")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun stepName(step: Step): String = if (step.type == StepType.REST) stringResource(R.string.step_rest, step.rest) else stringResource(
    when (step.type) {
        StepType.FAST, StepType.THRESHOLD -> R.string.step_fast
        StepType.HALF -> R.string.step_half
        StepType.STEADY -> R.string.step_steady
        StepType.JOG -> R.string.step_jog
        StepType.UPHILL -> R.string.step_uphill
        StepType.DOWNHILL -> R.string.step_downhill
        StepType.RACE -> R.string.step_race
        else -> R.string.step_easy
    },
    distance(step.meters),
)

@Composable
private fun stepNote(step: Step): String = stringResource(
    when (step.type) {
        StepType.WARMUP -> R.string.note_warmup
        StepType.FAST -> R.string.note_fast
        StepType.THRESHOLD -> R.string.note_threshold
        StepType.HALF -> R.string.note_half
        StepType.STEADY -> R.string.note_steady
        StepType.REST -> R.string.note_rest
        StepType.JOG -> R.string.note_jog
        StepType.COOLDOWN -> R.string.note_cooldown
        StepType.EASY -> R.string.note_easy
        StepType.LONG -> R.string.note_long
        StepType.RACE -> R.string.note_race
        StepType.TO_HILLS -> R.string.note_to_hills
        StepType.UPHILL -> R.string.note_uphill
        StepType.DOWNHILL -> R.string.note_downhill
        StepType.FROM_HILLS -> R.string.note_from_hills
    },
)

