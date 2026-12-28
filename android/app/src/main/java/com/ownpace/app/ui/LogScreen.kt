package com.ownpace.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.ownpace.app.R
import com.ownpace.app.data.RunLog
import com.ownpace.app.domain.*

@Composable
fun LogScreen(workout: Workout, existing: RunLog?, onBack: () -> Unit, onSave: (RunLog) -> Unit, onDelete: () -> Unit) {
    var distance by rememberSaveable { mutableStateOf(km(existing?.meters ?: workout.meters)) }
    var time by rememberSaveable { mutableStateOf(existing?.let { clock(it.seconds) } ?: "") }
    var effort by rememberSaveable { mutableIntStateOf(existing?.effort ?: 1) }
    var note by rememberSaveable { mutableStateOf(existing?.note ?: "") }
    var tried by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }

    val meters = parseKm(distance)
    val seconds = parseClock(time)

    Screen(actions = {
        PrimaryButton(stringResource(R.string.save)) {
            tried = true
            if (meters != null && seconds != null) {
                // Editing an imported activity keeps its laps and heart rate.
                val log = existing?.copy(meters = meters, seconds = seconds, effort = effort, note = note.trim())
                onSave(log ?: RunLog(workout.id, meters, seconds, effort, note.trim()))
            }
        }
    }) {
        BackRow(title(workout), onBack)
        Text(stringResource(R.string.how_was_it), style = MaterialTheme.typography.headlineLarge)

        Field(distance, { distance = it }, R.string.distance_label, KeyboardType.Decimal,
            if (tried && meters == null) R.string.distance_error else null)
        // Text keyboard: the numeric one on many phones cannot type ":".
        Field(time, { time = it }, R.string.time_label, KeyboardType.Ascii,
            if (tried && seconds == null) R.string.time_error else null)

        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Muted(stringResource(R.string.average_pace))
            Text(
                if (meters != null && seconds != null) "${clock(paceOf(meters, seconds))} /km" else "–",
                style = MaterialTheme.typography.titleLarge,
            )
        }
        HorizontalDivider(color = Line.Divider)

        SectionTitle(stringResource(R.string.effort))
        val options = stringArrayResource(R.array.efforts)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            options.forEachIndexed { index, label ->
                SegmentedButton(
                    selected = effort == index,
                    onClick = { effort = index },
                    shape = SegmentedButtonDefaults.itemShape(index, options.size),
                    modifier = Modifier.heightIn(min = 48.dp),
                    icon = {},
                ) { Text((if (effort == index) "✓ " else "") + label, style = MaterialTheme.typography.labelMedium) }
            }
        }

        SectionTitle(stringResource(R.string.note_label))
        OutlinedTextField(note, { note = it.take(500) }, Modifier.fillMaxWidth(), minLines = 3, shape = RoundedCornerShape(12.dp))

        if (existing != null) {
            TextButton(onClick = { deleting = true }, colors = ButtonDefaults.textButtonColors(contentColor = Line.Error)) {
                Text(stringResource(R.string.delete_result))
            }
        }
    }

    if (deleting) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text(stringResource(R.string.delete_result)) },
            text = { Text(stringResource(R.string.delete_confirm)) },
            confirmButton = {
                TextButton(onClick = { deleting = false; onDelete() }) { Text(stringResource(R.string.delete), color = Line.Error) }
            },
            dismissButton = { TextButton(onClick = { deleting = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun Field(value: String, onChange: (String) -> Unit, label: Int, keyboard: KeyboardType, error: Int?) {
    OutlinedTextField(
        value, onChange,
        Modifier.fillMaxWidth().padding(top = 8.dp),
        label = { Text(stringResource(label)) },
        textStyle = MaterialTheme.typography.headlineSmall,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        singleLine = true,
        isError = error != null,
        supportingText = error?.let { { Text(stringResource(it)) } },
        shape = RoundedCornerShape(12.dp),
    )
}
