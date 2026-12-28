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
import java.time.ZoneOffset

@Composable
fun NewPlanScreen(today: LocalDate, replaces: Boolean, onBack: () -> Unit, onCreate: (Plan) -> Unit) {
    var reference by rememberSaveable { mutableStateOf(RaceDistance.TEN_K) }
    var target by rememberSaveable { mutableStateOf(RaceDistance.TEN_K) }
    var time by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    var date by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    var tried by rememberSaveable { mutableStateOf(false) }

    val seconds = parseClock(time)?.takeIf { PlanGenerator.isPlausible(reference, it) }
    val tooSoon = date?.let { PlanGenerator.weeksUntil(today, it) < target.minWeeks } ?: false

    Screen(actions = {
        PrimaryButton(stringResource(R.string.create_plan)) {
            tried = true
            val raceDate = date
            if (seconds != null && raceDate != null && !tooSoon) {
                onCreate(
                    PlanGenerator.generate(target, raceDate, reference, seconds, name, today, System.currentTimeMillis()),
                )
            }
        }
    }) {
        BackRow(stringResource(R.string.back), onBack)
        Text(stringResource(R.string.new_plan), style = MaterialTheme.typography.headlineLarge)
        if (replaces) Muted(stringResource(R.string.replaces_plan))

        SectionTitle(stringResource(R.string.recent_result))
        DistanceChoice(reference) { reference = it }
        OutlinedTextField(
            time, { time = it },
            Modifier.fillMaxWidth().padding(top = 4.dp),
            label = { Text(stringResource(R.string.time_label)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
            singleLine = true,
            isError = tried && seconds == null,
            supportingText = if (tried && seconds == null) ({ Text(stringResource(R.string.result_error)) }) else null,
            shape = RoundedCornerShape(12.dp),
        )

        SectionTitle(stringResource(R.string.target_race))
        DistanceChoice(target) { target = it }
        DateButton(date, today) { date = it }
        if (tooSoon) Text(stringResource(R.string.too_soon, target.minWeeks), color = Line.Error)
        if (tried && date == null) Text(stringResource(R.string.date_error), color = Line.Error)
        OutlinedTextField(
            name, { name = it.take(40) },
            Modifier.fillMaxWidth().padding(vertical = 8.dp),
            label = { Text(stringResource(R.string.race_name)) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DistanceChoice(selected: RaceDistance, onSelect: (RaceDistance) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        RaceDistance.entries.forEach {
            FilterChip(
                selected = it == selected,
                onClick = { onSelect(it) },
                label = { Text(stringResource(raceName(it))) },
                modifier = Modifier.heightIn(min = 48.dp),
            )
        }
    }
}

/** Shows the chosen race day and opens a calendar to change it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateButton(date: LocalDate?, today: LocalDate, onPick: (LocalDate) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    OutlinedButton(
        onClick = { open = true },
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp).heightIn(min = 52.dp),
        shape = RoundedCornerShape(12.dp),
    ) { Text(date?.long() ?: stringResource(R.string.pick_race_date)) }

    if (open) {
        // The picker works with midnight UTC.
        fun millis(day: LocalDate) = day.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
        val picker = rememberDatePickerState(
            initialSelectedDateMillis = date?.let(::millis),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis > millis(today)
            },
        )
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(onClick = {
                    picker.selectedDateMillis?.let { onPick(LocalDate.ofEpochDay(it / 86_400_000)) }
                    open = false
                }) { Text(stringResource(R.string.accept)) }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text(stringResource(R.string.cancel)) } },
        ) { DatePicker(picker) }
    }
}
