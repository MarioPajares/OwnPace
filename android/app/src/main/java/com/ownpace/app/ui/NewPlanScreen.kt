package com.ownpace.app.ui

import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.activity.compose.BackHandler
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.clickable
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
import kotlin.math.roundToInt

@Composable
fun NewPlanScreen(
    today: LocalDate,
    replaces: Boolean,
    onBack: () -> Unit,
    onCreate: (Plan) -> Unit,
    /** The plan being changed; null when making a new one. */
    editing: Plan? = null,
    done: Set<String> = emptySet(),
) {
    val old = editing?.settings
    // A plan made before its answers were stored only tells some of them.
    val initialTarget = old?.target
        ?: editing?.workouts?.lastOrNull { it.kind == Kind.RACE }?.meters
            ?.let { meters -> RaceDistance.entries.minBy { kotlin.math.abs(it.meters - meters) } }
        ?: RaceDistance.TEN_K
    val initialDays = old?.available
        ?: editing?.workouts?.filter { it.kind != Kind.RACE && it.week == 2 }?.map { it.date.dayOfWeek }?.toSet()
            ?.takeIf { it.size >= TrainingDays.MIN }
        ?: TrainingDays.DEFAULT.days
    val initialLongRun = old?.longRun
        ?: editing?.workouts?.firstOrNull { it.kind == Kind.LONG }?.date?.dayOfWeek?.takeIf { it in initialDays }
        ?: TrainingDays.DEFAULT.longRun.takeIf { it in initialDays }
        ?: initialDays.max()

    var reference by rememberSaveable { mutableStateOf(old?.reference ?: initialTarget) }
    var target by rememberSaveable { mutableStateOf(initialTarget) }
    var time by rememberSaveable { mutableStateOf(old?.referenceSeconds) }
    var name by rememberSaveable { mutableStateOf(editing?.name.orEmpty()) }
    var date by rememberSaveable { mutableStateOf(editing?.raceDate) }
    var chosenStart by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    val start = chosenStart?.takeIf { it >= today }
        ?: old?.from ?: editing?.start ?: PlanGenerator.defaultStart(today)
    var weekly by rememberSaveable { mutableStateOf(old?.fitness?.weeklyKm?.toString().orEmpty()) }
    var longest by rememberSaveable { mutableStateOf(old?.fitness?.longestKm?.toString().orEmpty()) }
    var goalTime by rememberSaveable { mutableStateOf(old?.fitness?.goalSeconds) }
    var hasGoal by rememberSaveable { mutableStateOf(old?.fitness?.goalSeconds != null) }
    var injured by rememberSaveable { mutableStateOf(old?.fitness?.injured == true) }

    val recent = time ?: usualSeconds(reference.meters)
    // Changing a plan without a stored result, the runner has to give it: a made-up one would set the paces.
    val given = editing == null || time != null
    val seconds = recent.takeIf { given && PlanGenerator.isPlausible(reference, it) }
    val tooSoon = date?.let { PlanGenerator.weeksUntil(start, it) < target.minWeeks } == true
    val startsLate = date?.let { start >= it } == true

    // Bit 0 is Monday. The default is the plan's usual four days.
    var days by rememberSaveable { mutableIntStateOf(bits(initialDays)) }
    var longRun by rememberSaveable { mutableStateOf(initialLongRun) }
    val chosenDays = DayOfWeek.entries.filter { days and bit(it) != 0 }.toSet()
    // How many of those to run each week.
    var runs by rememberSaveable { mutableIntStateOf(old?.runs ?: initialDays.size) }

    // The goal wheels start at what the recent result predicts.
    val goalShown = goalTime ?: seconds?.let { PlanGenerator.predict(reference.meters, it, target.meters) }
        ?: usualSeconds(target.meters)
    val goalSeconds = goalShown.takeIf { hasGoal && PlanGenerator.isPlausible(target, it) }
    val goalWrong = hasGoal && goalSeconds == null

    // The race, then what you can run today, your training, then your days.
    var step by rememberSaveable { mutableIntStateOf(0) }
    var race by remember { mutableStateOf<CatalogRace?>(null) }
    var profile by remember { mutableStateOf<CourseProfile?>(null) }
    var terrain by rememberSaveable { mutableStateOf(editing?.course?.terrain) }
    // From the calendar when it has the race; otherwise from what the runner picks.
    // The calendar's total climb decides the level, so it matches the figure on the race card.
    val climbPerKm = race?.climbMeters?.let { it * 1000.0 / target.meters }
    fun level(): Terrain? = climbPerKm?.let(Course::terrain)
        ?: profile?.let { Course.of(it.heights, target.meters).terrain }
        ?: terrain
    fun course(): Course {
        // The same race keeps the course it had, which may be measured.
        val kept = editing?.course?.takeIf {
            race == null && name == editing.name && target == initialTarget && terrain == it.terrain
        }
        if (kept != null) return kept
        val measured = profile?.let { Course.of(it.heights, target.meters) }
        val level = level() ?: Terrain.FLAT
        return measured?.copy(terrain = level, climbPerKm = climbPerKm?.roundToInt() ?: measured.climbPerKm)
            ?: Course.custom(level)
    }
    // A goal beyond what there is time to gain is worth a warning, not a block.
    val raceDay = date
    // A new result or new distances count from today; the rest keeps its place in the plan.
    val sinceNow = maxOf(today, start)
    val markSince =
        if (old != null && reference == old.reference && seconds == old.referenceSeconds && start == old.from) old.markSince
        else if (editing == null) start else sinceNow
    val volumeSince =
        if (old != null && weekly.toIntOrNull() == old.fitness.weeklyKm &&
            longest.toIntOrNull() == old.fitness.longestKm && start == old.from
        ) old.volumeSince
        else if (editing == null) start else sinceNow
    val best = if (seconds == null || raceDay == null) null else PlanGenerator.bestTime(
        PlanGenerator.current(reference, seconds, target, weekly.toIntOrNull()),
        PlanGenerator.weeksUntil(markSince, raceDay), course(),
    )
    val goalTooFast = goalSeconds != null && best != null && goalSeconds < best
    fun goTo(next: Int) {
        step = next
    }
    BackHandler(enabled = step > 0) { goTo(step - 1) }
    val steps = 4

    fun create() {
        val raceDate = date ?: return
        val id = System.currentTimeMillis()
        if (tooSoon) return
        if (seconds != null && chosenDays.size >= runs) {
            val fitness = Fitness(weekly.toIntOrNull(), longest.toIntOrNull(), goalSeconds, injured)
            val settings = PlanSettings(
                target, raceDate, reference, seconds, start, chosenDays, longRun, runs, fitness,
                volumeSince, markSince,
            )
            onCreate(
                if (editing == null) PlanGenerator.build(settings, name, course(), id)
                else PlanGenerator.modify(editing, settings, name, course(), id, today, done),
            )
        }
    }

    val complete = when (step) {
        0 -> name.isNotBlank() && date?.let { it > today } == true && !startsLate && !tooSoon && level() != null
        1 -> seconds != null && !tooSoon
        2 -> !goalWrong
        else -> chosenDays.size >= runs
    }

    Screen(actions = {
        val last = step == steps - 1
        val finish = if (editing == null) R.string.create_plan else R.string.save_changes
        PrimaryButton(stringResource(if (last) finish else R.string.next_step), complete) {
            if (last) create() else goTo(step + 1)
        }
    }) {
        StepHeader(step, steps) { if (step == 0) onBack() else goTo(step - 1) }
        Text(
            stringResource(
                when {
                    step == 0 -> R.string.target_race
                    step == 2 -> R.string.your_training
                    step == 3 -> R.string.your_days
                    else -> R.string.recent_result
                },
            ),
            Modifier.padding(top = 12.dp, bottom = 20.dp),
            style = MaterialTheme.typography.headlineLarge,
        )

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (step == 0) {
                DistanceChoice(target) {
                    // A race picked for one distance does not belong to another.
                    if (it != target && race != null) {
                        race = null
                        profile = null
                        name = ""
                        date = null
                    }
                    if (it != target) goalTime = null
                    target = it
                }
                val half = when (target) {
                    RaceDistance.HALF -> true
                    RaceDistance.MARATHON -> false
                    else -> null
                }
                RaceField(half, name, { name = it }, race, known = editing?.name, onProfile = { profile = it }) {
                    if (it?.slug != race?.slug) profile = null
                    race = it
                    // Without a confirmed date the runner picks it; an earlier race's date must not stay.
                    if (it != null) date = it.date
                }
                TerrainChoice(level(), enabled = climbPerKm == null && profile == null) { terrain = it }
                Column(Modifier.fillMaxWidth().clip(FieldShape).background(Line.Raised)) {
                    DateRow(R.string.race_day, date, after = today) { date = it }
                    HorizontalDivider(color = Line.Divider)
                    DateRow(R.string.training_start, start, after = today.minusDays(1)) { chosenStart = it }
                }
                if (startsLate) Text(stringResource(R.string.start_after_race), color = Line.Error)
                if (tooSoon) Text(stringResource(R.string.too_soon, target.minWeeks), color = Line.Error)
                if (replaces) Muted(stringResource(R.string.replaces_plan))
            } else if (step == 1) {
                DistanceChoice(reference) { reference = it }
                TimeSentence(stringResource(R.string.time_sentence, "${reference.meters / 1000}K", clock(recent)))
                TimeWheel(recent) { time = it }
                if (seconds == null) Text(stringResource(R.string.result_error), color = Line.Error)
                if (tooSoon) Text(stringResource(R.string.too_soon, target.minWeeks), color = Line.Error)
            } else if (step == 2) {
                NumberField(weekly, { weekly = it }, R.string.weekly_km)
                NumberField(longest, { longest = it }, R.string.longest_km)
                Row(
                    Modifier.fillMaxWidth().toggleable(value = hasGoal, role = Role.Switch) { hasGoal = it },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.has_goal), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    Switch(checked = hasGoal, onCheckedChange = null)
                }
                if (hasGoal) TimeWheel(goalShown) { goalTime = it }
                if (goalWrong) Text(stringResource(R.string.result_error), color = Line.Error)
                if (goalTooFast) {
                    Text(stringResource(R.string.goal_too_fast, clock(best!!)), color = Line.Error)
                }
                if (goalSeconds != null && best != null && goalSeconds > best) {
                    Muted(stringResource(R.string.can_aim_for, clock(best)))
                }
                Row(
                    Modifier.fillMaxWidth().toggleable(value = injured, role = Role.Switch) { injured = it },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.injured), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    Switch(checked = injured, onCheckedChange = null)
                }
            } else {
                DaysPerWeek(runs) { runs = it }
                SectionTitle(stringResource(R.string.running_days))
                DayPicker(chosenDays, enabled = { it in chosenDays || chosenDays.size < TrainingDays.MAX }) {
                    days = days xor bit(it)
                    // The long run moves to the last training day when its own is removed.
                    if (days and bit(longRun) == 0) {
                        longRun = DayOfWeek.entries.lastOrNull { day -> days and bit(day) != 0 } ?: longRun
                    }
                }
                if (chosenDays.size < runs) {
                    Text(stringResource(R.string.days_error, runs), color = Line.Error)
                }
                SectionTitle(stringResource(R.string.long_run_day))
                DayPicker(setOf(longRun).intersect(chosenDays), enabled = { it in chosenDays }) { longRun = it }
                if (editing != null) Muted(stringResource(R.string.changes_from_today))
            }
        }
    }
}

@Composable
private fun NumberField(value: String, onChange: (String) -> Unit, label: Int) {
    TextField(
        value, { onChange(digitsOnly(it, 3)) },
        Modifier.fillMaxWidth(),
        label = { Text(stringResource(label)) },
        keyboardOptions = numberKeyboard,
        keyboardActions = closeKeyboard(),
        singleLine = true,
        shape = FieldShape,
        colors = fieldColors(),
    )
}

private val numberKeyboard = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done)

/** "Done" drops the focus, which brings the button back. */
@Composable
private fun closeKeyboard(): KeyboardActions {
    val focus = LocalFocusManager.current
    return KeyboardActions(onDone = { focus.clearFocus() })
}

private fun bit(day: DayOfWeek) = 1 shl (day.value - 1)

private fun bits(days: Set<DayOfWeek>) = days.fold(0) { all, day -> all or bit(day) }

/** How many days a week to run, set with a button on each side of the number. */
@Composable
private fun DaysPerWeek(count: Int, onChange: (Int) -> Unit) {
    @Composable
    fun Step(sign: String, label: Int, to: Int) {
        val name = stringResource(label)
        val possible = to in TrainingDays.MIN..TrainingDays.MAX
        Box(
            Modifier.size(52.dp)
                .clip(CircleShape)
                .background(Line.Divider)
                .clickable(enabled = possible, role = Role.Button) { onChange(to) }
                .semantics { contentDescription = name },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                sign,
                Modifier.clearAndSetSemantics {},
                color = if (possible) Line.Now else Line.Rail,
                style = MaterialTheme.typography.headlineLarge,
            )
        }
    }
    Row(
        Modifier.fillMaxWidth().background(Line.Raised, FieldShape).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Step("−", R.string.fewer_days, count - 1)
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("$count", style = MaterialTheme.typography.displayMedium, color = Line.Text)
            Muted(stringResource(R.string.days_per_week))
        }
        Step("+", R.string.more_days, count + 1)
    }
}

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

/** Back, how far along the steps are, and their count. */
@Composable
private fun StepHeader(step: Int, steps: Int, onBack: () -> Unit) {
    val description = stringResource(R.string.step_of, step + 1, steps)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        IconButton(onClick = onBack) {
            Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back))
        }
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(steps) {
                Box(Modifier.weight(1f).height(4.dp).background(if (it <= step) Line.Now else Line.Raised, CircleShape))
            }
        }
        Text(
            "${step + 1}/$steps",
            Modifier.clearAndSetSemantics { contentDescription = description },
            color = Line.Muted,
            style = MaterialTheme.typography.labelMedium,
        )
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

/** The four distances in one bar. */
@Composable
fun DistanceChoice(selected: RaceDistance, onSelect: (RaceDistance) -> Unit) {
    val names = RaceDistance.entries.associateWith { stringResource(raceName(it)) }
    SegmentBar(RaceDistance.entries, selected, { "${it.meters / 1000}K" }, { names.getValue(it) }, onSelect)
}

/** How hilly the race is: shown when the calendar knows it, chosen by the runner when not. */
@Composable
private fun TerrainChoice(selected: Terrain?, enabled: Boolean, onSelect: (Terrain) -> Unit) {
    val names = Terrain.entries.associateWith {
        stringResource(
            when (it) {
                Terrain.FLAT -> R.string.terrain_flat
                Terrain.MODERATE -> R.string.terrain_moderate
                Terrain.HILLY -> R.string.terrain_hilly
            },
        )
    }
    Column {
        SectionTitle(stringResource(R.string.terrain))
        SegmentBar(Terrain.entries, selected, { names.getValue(it) }, { names.getValue(it) }, onSelect, enabled)
    }
}

/** One choice out of a few, side by side. */
@Composable
private fun <T> SegmentBar(
    options: List<T>,
    selected: T?,
    label: (T) -> String,
    spoken: (T) -> String,
    onSelect: (T) -> Unit,
    enabled: Boolean = true,
) {
    Row(Modifier.fillMaxWidth().background(Line.Raised, FieldShape).padding(4.dp).selectableGroup()) {
        options.forEach {
            val chosen = it == selected
            val name = spoken(it)
            Box(
                Modifier.weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (chosen) Line.Now else Color.Transparent)
                    .selectable(selected = chosen, enabled = enabled, role = Role.RadioButton) { onSelect(it) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label(it),
                    Modifier.clearAndSetSemantics { contentDescription = name },
                    color = if (chosen) Line.OnNow else Line.Muted,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }
}

/** A labelled date that opens a calendar to pick one later than [after]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateRow(label: Int, date: LocalDate?, after: LocalDate, onPick: (LocalDate) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    Row(
        Modifier.fillMaxWidth()
            .clickable(role = Role.Button) {
                focus.clearFocus()
                open = true
            }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Muted(stringResource(label))
            Text(
                date?.long() ?: stringResource(R.string.choose_date),
                color = if (date == null) Line.Now else Line.Text,
                style = MaterialTheme.typography.titleMedium,
            )
        }
        Icon(painterResource(R.drawable.ic_plan), contentDescription = null, tint = Line.Muted)
    }

    if (open) {
        // The picker works with midnight UTC.
        fun millis(day: LocalDate) = day.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
        val picker = rememberDatePickerState(
            initialSelectedDateMillis = date?.let(::millis),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis > millis(after)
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
    TextField(
        value, { onChange(digitsOnly(it, 4)) },
        modifier,
        label = { Text(stringResource(label), maxLines = 1) },
        placeholder = { Text("m:ss") },
        keyboardOptions = numberKeyboard,
        keyboardActions = closeKeyboard(),
        visualTransformation = ClockTransformation,
        singleLine = true,
        isError = error,
        supportingText = if (error) ({ Text(stringResource(R.string.pace_error)) }) else null,
        shape = FieldShape,
        colors = fieldColors(),
    )
}
