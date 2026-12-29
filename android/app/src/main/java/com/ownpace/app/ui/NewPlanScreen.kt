package com.ownpace.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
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
import com.ownpace.app.data.CatalogRace
import com.ownpace.app.data.CourseProfile
import com.ownpace.app.domain.*
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.TextStyle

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

    var weekly by rememberSaveable { mutableStateOf("") }
    var longest by rememberSaveable { mutableStateOf("") }
    var goalTime by rememberSaveable { mutableStateOf("") }
    var injured by rememberSaveable { mutableStateOf(false) }

    val seconds = parseClock(clockFromDigits(time))?.takeIf { PlanGenerator.isPlausible(reference, it) }
    val tooSoon = !own && date?.let { PlanGenerator.weeksUntil(today, it) < target.minWeeks } == true
    val typed = listOf(easy, threshold, interval, goal).map { parsePace(clockFromDigits(it)) }
    val paces = if (typed.all { it != null }) Paces(typed[0]!!, typed[1]!!, typed[2]!!, typed[3]!!) else null

    // Bit 0 is Monday. The default is the plan's usual four days.
    var days by rememberSaveable { mutableIntStateOf(bits(TrainingDays.DEFAULT.days)) }
    var longRun by rememberSaveable { mutableStateOf(TrainingDays.DEFAULT.longRun) }
    val chosenDays = DayOfWeek.entries.filter { days and bit(it) != 0 }.toSet()

    val goalSeconds = parseClock(clockFromDigits(goalTime))?.takeIf { PlanGenerator.isPlausible(target, it) }
    val goalWrong = goalTime.isNotEmpty() && goalSeconds == null

    // The race, then what you can run today, your training, then your days. An own plan is filled in by hand, so it has no days step.
    var step by rememberSaveable { mutableIntStateOf(0) }
    var race by remember { mutableStateOf<CatalogRace?>(null) }
    var profile by remember { mutableStateOf<CourseProfile?>(null) }
    var terrain by rememberSaveable { mutableStateOf(Terrain.FLAT) }
    // From the calendar's profile when there is one; otherwise from what the runner picks.
    fun course(): Course {
        val climb = race?.climbMeters
        return profile?.let { Course.of(it.heights, target.meters) }
            ?: Course.custom(if (climb != null) Course.terrain(climb * 1000.0 / target.meters) else terrain)
    }
    // A goal beyond what there is time to gain is worth a warning, not a block.
    val raceDay = date
    val best = if (seconds == null || raceDay == null) null else PlanGenerator.bestTime(
        PlanGenerator.current(reference, seconds, target, weekly.toIntOrNull()),
        PlanGenerator.weeksUntil(today, raceDay), course(),
    )
    val goalTooFast = goalSeconds != null && best != null && goalSeconds < best
    fun goTo(next: Int) {
        step = next
        tried = false
    }
    BackHandler(enabled = step > 0) { goTo(step - 1) }
    val steps = if (own) 2 else 4

    fun create() {
        val raceDate = date ?: return
        val id = System.currentTimeMillis()
        if (tooSoon) return
        if (own) {
            paces?.let { onCreate(PlanGenerator.blank(target, raceDate, it, name, today, id)) }
        } else if (seconds != null && chosenDays.size >= TrainingDays.MIN) {
            val training = TrainingDays(chosenDays, longRun)
            val fitness = Fitness(weekly.toIntOrNull(), longest.toIntOrNull(), goalSeconds, injured)
            onCreate(PlanGenerator.generate(target, raceDate, reference, seconds, name, today, id, training, fitness, course()))
        }
    }

    Screen(actions = {
        val last = step == steps - 1
        PrimaryButton(stringResource(if (last) R.string.create_plan else R.string.next_step)) {
            tried = true
            val ready = when (step) {
                0 -> name.isNotBlank() && date != null
                1 -> if (own) paces != null else seconds != null && !tooSoon
                2 -> !goalWrong
                else -> true
            }
            if (ready) {
                if (last) create() else goTo(step + 1)
            }
        }
    }) {
        BackRow(stringResource(R.string.step_of, step + 1, steps)) { if (step == 0) onBack() else goTo(step - 1) }
        StepProgress(step, steps)
        Text(
            stringResource(
                when {
                    step == 0 -> R.string.target_race
                    step == 2 -> R.string.your_training
                    step == 3 -> R.string.your_days
                    own -> R.string.your_paces
                    else -> R.string.recent_result
                },
            ),
            Modifier.padding(top = 20.dp, bottom = 20.dp),
            style = MaterialTheme.typography.headlineLarge,
        )

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (step == 0) {
                if (replaces) Muted(stringResource(R.string.replaces_plan))
                DistanceChoice(target) {
                    // A race picked for one distance does not belong to another.
                    if (it != target && race != null) {
                        race = null
                        profile = null
                        name = ""
                        date = null
                    }
                    target = it
                }
                val half = when (target) {
                    RaceDistance.HALF -> true
                    RaceDistance.MARATHON -> false
                    else -> null
                }
                RaceField(half, name, { name = it }, race, missing = tried && name.isBlank(), onProfile = { profile = it }) {
                    if (it?.slug != race?.slug) profile = null
                    race = it
                    if (it != null) date = it.date
                }
                DateButton(date, today) { date = it }
                if (race == null && !own) TerrainChoice(terrain) { terrain = it }
                if (tooSoon) Text(stringResource(R.string.too_soon, target.minWeeks), color = Line.Error)
                if (tried && date == null) Text(stringResource(R.string.date_error), color = Line.Error)
            } else if (step == 1) {
                if (own) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PaceField(easy, { easy = it }, R.string.tag_easy, tried, Modifier.weight(1f))
                        PaceField(threshold, { threshold = it }, R.string.tag_threshold, tried, Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PaceField(interval, { interval = it }, R.string.intervals_name, tried, Modifier.weight(1f))
                        PaceField(goal, { goal = it }, R.string.tag_race_pace, tried, Modifier.weight(1f))
                    }
                } else {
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
                    if (tooSoon) Text(stringResource(R.string.too_soon, target.minWeeks), color = Line.Error)
                }
                TextButton(onClick = { own = !own; tried = false }) {
                    Text(stringResource(if (own) R.string.use_result else R.string.use_own_paces))
                }
            } else if (step == 2) {
                NumberField(weekly, { weekly = it }, R.string.weekly_km)
                NumberField(longest, { longest = it }, R.string.longest_km)
                OutlinedTextField(
                    goalTime, { goalTime = digitsOnly(it, 6) },
                    Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.goal_time)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    visualTransformation = ClockTransformation,
                    singleLine = true,
                    isError = goalWrong,
                    supportingText = if (goalWrong) ({ Text(stringResource(R.string.result_error)) }) else null,
                    shape = RoundedCornerShape(12.dp),
                )
                if (goalTooFast) {
                    Text(stringResource(R.string.goal_too_fast, clock(best!!)), color = Line.Error)
                }
                Row(
                    Modifier.fillMaxWidth().toggleable(value = injured, role = Role.Switch) { injured = it },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.injured), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    Switch(checked = injured, onCheckedChange = null)
                }
            } else {
                SectionTitle(stringResource(R.string.running_days))
                DayPicker(chosenDays, enabled = { it in chosenDays || chosenDays.size < TrainingDays.MAX }) {
                    days = days xor bit(it)
                    // The long run moves to the last training day when its own is removed.
                    if (days and bit(longRun) == 0) {
                        longRun = DayOfWeek.entries.lastOrNull { day -> days and bit(day) != 0 } ?: longRun
                    }
                }
                if (chosenDays.size < TrainingDays.MIN) {
                    Text(stringResource(R.string.days_error, TrainingDays.MIN), color = Line.Error)
                }
                SectionTitle(stringResource(R.string.long_run_day))
                DayPicker(setOf(longRun).intersect(chosenDays), enabled = { it in chosenDays }) { longRun = it }
            }
        }
    }
}

@Composable
private fun NumberField(value: String, onChange: (String) -> Unit, label: Int) {
    OutlinedTextField(
        value, { onChange(digitsOnly(it, 3)) },
        Modifier.fillMaxWidth(),
        label = { Text(stringResource(label)) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
    )
}

private fun bit(day: DayOfWeek) = 1 shl (day.value - 1)

private fun bits(days: Set<DayOfWeek>) = days.fold(0) { all, day -> all or bit(day) }

/** The seven weekdays as round toggles, Monday first. */
@Composable
private fun DayPicker(selected: Set<DayOfWeek>, enabled: (DayOfWeek) -> Boolean, onToggle: (DayOfWeek) -> Unit) {
    val letters = stringResource(R.string.week_letters)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        DayOfWeek.entries.forEach { day ->
            val chosen = day in selected
            val name = day.getDisplayName(TextStyle.FULL, appLocale)
            Box(
                Modifier.weight(1f)
                    .aspectRatio(1f)
                    .clip(CircleShape)
                    .background(if (chosen) Line.Now else Line.Raised)
                    .toggleable(value = chosen, enabled = enabled(day), role = Role.Checkbox) { onToggle(day) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    letters[day.value - 1].toString(),
                    Modifier.clearAndSetSemantics { contentDescription = name },
                    color = when {
                        chosen -> Line.OnNow
                        enabled(day) -> Line.Text
                        else -> Line.Divider
                    },
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }
}

@Composable
private fun StepProgress(step: Int, steps: Int) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(steps) {
            Box(Modifier.weight(1f).height(6.dp).background(if (it <= step) Line.Now else Line.Raised, CircleShape))
        }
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

/** The four distances in one bar, with the full name of the chosen one below. */
@Composable
fun DistanceChoice(selected: RaceDistance, onSelect: (RaceDistance) -> Unit) {
    Column {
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
    }
}

/** How hilly a race outside the calendar is. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TerrainChoice(selected: Terrain, onSelect: (Terrain) -> Unit) {
    SectionTitle(stringResource(R.string.terrain))
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        Terrain.entries.forEachIndexed { index, terrain ->
            SegmentedButton(
                selected = terrain == selected,
                onClick = { onSelect(terrain) },
                shape = SegmentedButtonDefaults.itemShape(index, Terrain.entries.size),
            ) {
                Text(
                    stringResource(
                        when (terrain) {
                            Terrain.FLAT -> R.string.terrain_flat
                            Terrain.MODERATE -> R.string.terrain_moderate
                            Terrain.HILLY -> R.string.terrain_hilly
                        },
                    ),
                )
            }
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
