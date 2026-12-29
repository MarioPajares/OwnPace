package com.ownpace.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.ownpace.app.R
import com.ownpace.app.domain.*
import java.time.LocalDate
import kotlin.math.roundToInt

private fun defaults(kind: Kind, paces: Paces) = when (kind) {
    Kind.EASY -> WorkoutSpec(kind, paces.easy, 8000)
    Kind.LONG -> WorkoutSpec(kind, paces.easy, 14_000)
    Kind.INTERVALS -> WorkoutSpec(kind, paces.interval, 800, 6, 90, warmupMeters = 2000, cooldownMeters = 2000)
    Kind.HILLS -> WorkoutSpec(kind, (paces.interval * 1.2).roundToInt(), 300, 8, warmupMeters = 2000, cooldownMeters = 2000)
    Kind.THRESHOLD -> WorkoutSpec(kind, paces.threshold, 2000, 3, 120, warmupMeters = 2000, cooldownMeters = 2000)
    Kind.RACE_PACE, Kind.RACE -> WorkoutSpec(Kind.RACE_PACE, paces.goal, 3000, 2, 120, warmupMeters = 2000, cooldownMeters = 2000)
}

/** Creates the workout of a day, or edits the one already there. */
@Composable
fun EditWorkoutScreen(plan: Plan, date: LocalDate, onBack: () -> Unit, onSave: (Plan) -> Unit, onDelete: (Plan) -> Unit) {
    val paces = plan.paces ?: return
    val existing = plan.on(date)
    var kind by rememberSaveable { mutableStateOf(existing?.kind ?: Kind.EASY) }
    var tried by rememberSaveable { mutableStateOf(false) }

    Screen(actions = {}) {
        BackRow(date.long(), onBack)
        Text(
            stringResource(if (existing == null) R.string.add_workout else R.string.edit_workout),
            style = MaterialTheme.typography.headlineLarge,
        )
        KindChoice(kind) { kind = it }

        // The fields start over when the type changes.
        key(kind) {
            val start = existing?.takeIf { it.kind == kind }?.let(WorkoutSpec::from) ?: defaults(kind, paces)
            val repeated = kind != Kind.EASY && kind != Kind.LONG
            var distance by rememberSaveable { mutableStateOf(km(start.meters)) }
            var reps by rememberSaveable { mutableStateOf("${start.reps}") }
            var repMeters by rememberSaveable { mutableStateOf("${start.meters}") }
            var rest by rememberSaveable { mutableStateOf("${start.restSeconds}") }
            var pace by rememberSaveable { mutableStateOf(clock(start.pace)) }
            var finish by rememberSaveable { mutableStateOf(km(start.finishMeters)) }
            var warmup by rememberSaveable { mutableStateOf(km(start.warmupMeters)) }
            var cooldown by rememberSaveable { mutableStateOf(km(start.cooldownMeters)) }

            /** Empty and zero mean "none". */
            fun optionalKm(text: String) = if (text.isBlank() || text.trim() == "0") 0 else parseKm(text)

            val meters = if (repeated) repMeters.toIntOrNull()?.takeIf { it in 50..20_000 } else parseKm(distance)
            val count = if (repeated) reps.toIntOrNull()?.takeIf { it in 1..40 } else 1
            val restSeconds = if (repeated && kind != Kind.HILLS) rest.toIntOrNull()?.takeIf { it in 0..900 } else 0
            // Hills are run by effort.
            val target = if (kind == Kind.HILLS) start.pace else parsePace(pace)
            val finishMeters = if (kind == Kind.LONG || kind == Kind.EASY) optionalKm(finish)?.takeIf { meters == null || it < meters } else 0
            val warmupMeters = if (repeated) optionalKm(warmup) else 0
            val cooldownMeters = if (repeated) optionalKm(cooldown) else 0

            if (repeated) {
                NumberField(reps, { reps = it }, R.string.reps_label, tried && count == null)
                NumberField(repMeters, { repMeters = it }, R.string.rep_meters_label, tried && meters == null)
                if (kind != Kind.HILLS) NumberField(rest, { rest = it }, R.string.rest_label, tried && restSeconds == null)
            } else {
                NumberField(distance, { distance = it }, R.string.distance_label, tried && meters == null)
            }
            if (kind != Kind.HILLS) PaceField(pace, { pace = it }, R.string.target_pace, tried)
            if (kind == Kind.LONG || kind == Kind.EASY) NumberField(finish, { finish = it }, R.string.finish_label, tried && finishMeters == null)
            if (repeated) {
                NumberField(warmup, { warmup = it }, R.string.warmup_label, tried && warmupMeters == null)
                NumberField(cooldown, { cooldown = it }, R.string.cooldown_label, tried && cooldownMeters == null)
            }

            Spacer(Modifier.height(12.dp))
            PrimaryButton(stringResource(R.string.save)) {
                tried = true
                if (meters != null && count != null && restSeconds != null && target != null &&
                    finishMeters != null && warmupMeters != null && cooldownMeters != null
                ) {
                    val spec = WorkoutSpec(kind, target, meters, count, restSeconds, finishMeters, warmupMeters, cooldownMeters)
                    val id = existing?.id ?: "p${System.currentTimeMillis()}-$date"
                    onSave(plan.withWorkout(Workout(id, date, plan.weekOf(date), kind, spec.blocks(existing?.let { WorkoutSpec.pacesOf(it, paces) } ?: paces))))
                }
            }
        }

        if (existing != null) {
            TextButton(
                onClick = { onDelete(plan.without(existing.id)) },
                colors = ButtonDefaults.textButtonColors(contentColor = Line.Error),
            ) { Text(stringResource(R.string.delete_workout)) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KindChoice(selected: Kind, onSelect: (Kind) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Kind.entries.filter { it != Kind.RACE }.forEach {
            FilterChip(
                selected = it == selected,
                onClick = { onSelect(it) },
                label = { Text(if (it == Kind.LONG) stringResource(R.string.long_run) else kindName(it)) },
                modifier = Modifier.heightIn(min = 48.dp),
            )
        }
    }
}

/** Intervals and race pace share a tag with other types, so the editor names them apart. */
@Composable
private fun kindName(kind: Kind) = if (kind == Kind.INTERVALS) stringResource(R.string.intervals_name) else kindLabel(kind)

@Composable
private fun NumberField(value: String, onChange: (String) -> Unit, label: Int, error: Boolean) {
    OutlinedTextField(
        value, onChange,
        Modifier.fillMaxWidth().padding(top = 4.dp),
        label = { Text(stringResource(label)) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        isError = error,
        shape = RoundedCornerShape(12.dp),
    )
}
