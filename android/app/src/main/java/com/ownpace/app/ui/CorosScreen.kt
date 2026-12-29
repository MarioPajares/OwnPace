package com.ownpace.app.ui

import androidx.compose.ui.res.pluralStringResource
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Alignment
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ownpace.app.R
import com.ownpace.app.domain.*

@Composable
fun CorosScreen(state: UiState, onBack: () -> Unit, viewModel: CorosViewModel = viewModel()) {
    val (data, today) = state
    val window = syncWindow(today)
    val pending = workoutsToSend(data, today)
    val events = plannedEvents(pending, LocalContext.current.resources)
    val hasKey by viewModel.hasKey.collectAsStateWithLifecycle()
    // No rememberSaveable: the key must not end up in the activity's saved state.
    var key by remember { mutableStateOf("") }
    val status = viewModel.state

    Screen(actions = {
        PrimaryButton(stringResource(if (status == SendState.Sending) R.string.sending else R.string.send)) {
            if (hasKey || key.isNotBlank()) {
                viewModel.send(key, events, window, data.logs.keys)
                key = ""
            }
        }
    }) {
        BackRow(onBack)
        Title(stringResource(R.string.send_coros))
        // Only needed to connect for the first time.
        if (!hasKey) {
            Heading(stringResource(R.string.in_intervals), top = 0.dp)
            listOf(R.string.coros_step_1, R.string.coros_step_2, R.string.coros_step_3).forEachIndexed { index, step ->
                Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${index + 1}", Modifier.width(30.dp), style = MaterialTheme.typography.headlineSmall)
                    Text(stringResource(step))
                }
                Rule()
            }
        }

        val message = when (status) {
            SendState.Idle, SendState.Sending, SendState.NoKey -> null
            is SendState.Sent -> stringResource(R.string.sent, status.count) to Line.Ok
            SendState.BadKey -> stringResource(R.string.bad_key) to Line.Error
            SendState.Offline -> stringResource(R.string.offline) to Line.Error
            is SendState.Error -> stringResource(R.string.send_error, status.detail) to Line.Error
        }
        message?.let { (text, color) -> Text(text, Modifier.padding(top = 12.dp), color = color) }

        if (!viewModel.keyFromFile) {
            LineField(
                key, { key = it },
                stringResource(if (hasKey) R.string.key_saved else R.string.key_label),
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
            )
            if (hasKey) {
                TextButton(onClick = viewModel::forget) { Text(stringResource(R.string.forget_key)) }
            }
        }

        Heading(stringResource(R.string.to_send_title), pluralStringResource(R.plurals.workout_count, pending.size, pending.size))
        var open by rememberSaveable { mutableIntStateOf(0) }
        // By week, so weeks of plan do not turn into one endless list.
        pending.groupBy { it.week }.toSortedMap().forEach { (week, workouts) ->
            val from = data.plan.weekStart(week)
            val range = "${from.format("d MMM")} – ${from.plusDays(6).format("d MMM")}"
            LinkRow(
                stringResource(R.string.week_number, week) + " · " + range,
                { open = if (open == week) 0 else week },
                detail = pluralStringResource(R.plurals.workout_count, workouts.size, workouts.size),
            )
            if (open == week) {
                workouts.forEach { Text("${it.date.format("EEE d")}: ${title(it)}", Modifier.padding(vertical = 6.dp)) }
            }
        }
    }
}
