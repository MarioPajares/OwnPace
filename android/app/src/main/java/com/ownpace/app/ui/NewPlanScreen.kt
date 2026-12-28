package com.ownpace.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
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
    var own by rememberSaveable { mutableStateOf(false) }
    var easy by rememberSaveable { mutableStateOf("") }
    var threshold by rememberSaveable { mutableStateOf("") }
    var interval by rememberSaveable { mutableStateOf("") }
    var goal by rememberSaveable { mutableStateOf("") }

    val seconds = parseClock(clockFromDigits(time))?.takeIf { PlanGenerator.isPlausible(reference, it) }
    val tooSoon = !own && date?.let { PlanGenerator.weeksUntil(today, it) < target.minWeeks } == true
    val typed = listOf(easy, threshold, interval, goal).map { parsePace(clockFromDigits(it)) }
    val paces = if (typed.all { it != null }) Paces(typed[0]!!, typed[1]!!, typed[2]!!, typed[3]!!) else null

    // Three steps: how to build the plan, what you can run today, and the race.
    var step by rememberSaveable { mutableIntStateOf(0) }
    fun goTo(next: Int) {
        step = next
        tried = false
    }
    BackHandler(enabled = step > 0) { goTo(step - 1) }

    Screen(actions = {
        if (step == 1) {
            PrimaryButton(stringResource(R.string.next_step)) {
                tried = true
                if (if (own) paces != null else seconds != null) goTo(2)
            }
        } else if (step == 2) {
            PrimaryButton(stringResource(R.string.create_plan)) {
                tried = true
                val raceDate = date
                val id = System.currentTimeMillis()
                if (raceDate != null && !tooSoon) {
                    if (own) {
                        paces?.let { onCreate(PlanGenerator.blank(target, raceDate, it, name, today, id)) }
                    } else if (seconds != null) {
                        onCreate(PlanGenerator.generate(target, raceDate, reference, seconds, name, today, id))
                    }
                }
            }
        }
    }) {
        BackRow(stringResource(R.string.step_of, step + 1, STEPS)) { if (step == 0) onBack() else goTo(step - 1) }
        StepProgress(step)
        Text(
            stringResource(
                when (step) {
                    0 -> R.string.how_to_plan
                    1 -> if (own) R.string.your_paces else R.string.recent_result
                    else -> R.string.target_race
                },
            ),
            Modifier.padding(top = 20.dp, bottom = 20.dp),
            style = MaterialTheme.typography.headlineLarge,
        )

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when {
                step == 0 -> {
                    ModeCard(R.string.plan_automatic, R.string.plan_automatic_help) { own = false; goTo(1) }
                    ModeCard(R.string.plan_own, R.string.plan_own_help) { own = true; goTo(1) }
                    if (replaces) Muted(stringResource(R.string.replaces_plan))
                }
                step == 1 && own -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PaceField(easy, { easy = it }, R.string.tag_easy, tried, Modifier.weight(1f))
                        PaceField(threshold, { threshold = it }, R.string.tag_threshold, tried, Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PaceField(interval, { interval = it }, R.string.intervals_name, tried, Modifier.weight(1f))
                        PaceField(goal, { goal = it }, R.string.tag_race_pace, tried, Modifier.weight(1f))
                    }
                    Muted(stringResource(R.string.paces_unit))
                }
                step == 1 -> {
                    DistanceChoice(reference) { reference = it }
                    OutlinedTextField(
                        time, { time = digitsOnly(it, 6) },
                        Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.time_label)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        visualTransformation = ClockTransformation,
                        singleLine = true,
                        isError = tried && seconds == null,
                        supportingText = if (tried && seconds == null) ({ Text(stringResource(R.string.result_error)) }) else null,
                        shape = RoundedCornerShape(12.dp),
                    )
                }
                else -> {
                    DistanceChoice(target) { target = it }
                    DateButton(date, today) { date = it }
                    if (tooSoon) Text(stringResource(R.string.too_soon, target.minWeeks), color = Line.Error)
                    if (tried && date == null) Text(stringResource(R.string.date_error), color = Line.Error)
                    OutlinedTextField(
                        name, { name = it.take(40) },
                        Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.race_name)) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                    )
                }
            }
        }
    }
}

private const val STEPS = 3

@Composable
private fun StepProgress(step: Int) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(STEPS) {
            Box(Modifier.weight(1f).height(6.dp).background(if (it <= step) Line.Now else Line.Raised, CircleShape))
        }
    }
}

/** A way of building the plan; tapping it moves to the next step. */
@Composable
private fun ModeCard(title: Int, help: Int, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(Line.Raised).clickable(role = Role.Button, onClick = onClick).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(stringResource(title), style = MaterialTheme.typography.titleLarge)
        Muted(stringResource(help))
    }
}

private fun digitsOnly(text: String, max: Int) = text.filter { it in '0'..'9' }.take(max)

/** Shows typed digits as a time while the field keeps only the digits. */
private val ClockTransformation = VisualTransformation { text ->
    val shown = clockFromDigits(text.text)
    // The colons sit at the same distance from the end, so offsets are counted in digits.
    val digitAt = shown.indices.filter { shown[it] != ':' }
    TransformedText(
        AnnotatedString(shown),
        object : OffsetMapping {
            override fun originalToTransformed(offset: Int) = if (offset < digitAt.size) digitAt[offset] else shown.length
            override fun transformedToOriginal(offset: Int) = digitAt.count { it < offset }
        },
    )
}

/** One numbered step of the form, on a raised card. */
@Composable
private fun StepCard(number: Int, title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(top = 12.dp)
            .background(Line.Raised, RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(28.dp).background(Line.Now, CircleShape), contentAlignment = Alignment.Center) {
                Text("$number", color = Line.OnNow, style = MaterialTheme.typography.titleMedium)
            }
            Text(title, Modifier.padding(start = 10.dp), style = MaterialTheme.typography.titleMedium)
        }
        content()
    }
}

/** The four distances in one bar, with the full name of the chosen one below. */
@Composable
fun DistanceChoice(selected: RaceDistance, onSelect: (RaceDistance) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            Modifier.fillMaxWidth()
                .background(Line.Raised, RoundedCornerShape(14.dp))
                .padding(4.dp)
                .selectableGroup(),
        ) {
            RaceDistance.entries.forEach {
                val chosen = it == selected
                val name = stringResource(raceName(it))
                Box(
                    Modifier.weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (chosen) Line.Now else Color.Transparent)
                        .selectable(selected = chosen, role = Role.RadioButton) { onSelect(it) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "${it.meters / 1000}K",
                        Modifier.clearAndSetSemantics { contentDescription = name },
                        color = if (chosen) Line.OnNow else Line.Muted,
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
        }
        val full = stringResource(raceName(selected))
        // "10K" is already on the bar, so the short distances only spell out the kilometres.
        val caption = if (selected.meters <= 10_000) distance(selected.meters) else "$full · ${distance(selected.meters)}"
        Muted(caption, Modifier.align(Alignment.CenterHorizontally))
    }
}

/** Shows the chosen race day and opens a calendar to change it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateButton(date: LocalDate?, today: LocalDate, onPick: (LocalDate) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    OutlinedButton(
        onClick = { open = true },
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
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

/** A pace as "m:ss" per kilometre, between 2:30 and 10:00; null otherwise. */
fun parsePace(text: String): Int? = parseClock(text)?.takeIf { it in 150..600 }

@Composable
fun PaceField(value: String, onChange: (String) -> Unit, label: Int, tried: Boolean, modifier: Modifier = Modifier) {
    val error = tried && parsePace(clockFromDigits(value)) == null
    OutlinedTextField(
        value, { onChange(digitsOnly(it, 4)) },
        modifier,
        label = { Text(stringResource(label), maxLines = 1) },
        placeholder = { Text("m:ss") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        visualTransformation = ClockTransformation,
        singleLine = true,
        isError = error,
        supportingText = if (error) ({ Text(stringResource(R.string.pace_error)) }) else null,
        shape = RoundedCornerShape(12.dp),
    )
}
