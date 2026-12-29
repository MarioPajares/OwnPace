package com.ownpace.app.ui

import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.Color
import com.ownpace.app.domain.Plan
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.zIndex
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ownpace.app.R
import com.ownpace.app.data.PlanData
import com.ownpace.app.domain.*
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.launch

@Composable
fun PlanScreen(
    state: UiState, onOpen: (String) -> Unit, onActivity: (String) -> Unit, onSave: (Map<String, LocalDate>) -> Unit,
    onEdit: (LocalDate) -> Unit, onPlanChange: (Plan) -> Unit,
) {
    val (data, today) = state
    // Calendar changes not saved yet.
    var draft by rememberSaveable { mutableStateOf(HashMap<String, LocalDate>()) }
    val editing = draft.isNotEmpty()
    var monthly by rememberSaveable { mutableStateOf(false) }
    val plan = data.plan.withMoves(draft)
    val current = plan.weekOf(today)
    // One week per item; the list starts at the current week.
    val list = rememberLazyListState(initialFirstVisibleItemIndex = current - 1)
    val scope = rememberCoroutineScope()
    val week by remember(plan.weeks) {
        derivedStateOf { if (list.canScrollForward) (list.firstVisibleItemIndex + 1).coerceAtMost(plan.weeks) else plan.weeks }
    }
    val daysLeft = plan.raceDate?.let { ChronoUnit.DAYS.between(today, it).toInt() } ?: -1

    fun move(id: String, date: LocalDate) {
        val saved = data.plan.workouts.associate { it.id to it.date }
        draft = HashMap((draft + plan.movesFor(id, date)).filter { (key, value) -> saved[key] != value })
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        val race = plan.raceDate?.let {
            if (plan.name.isBlank()) stringResource(R.string.race_on, it.dayMonth()) else "${plan.name} · ${it.dayMonth()}"
        }
        ScreenHeader(race, stringResource(R.string.plan_title))

        if (plan.isEmpty) {
            Muted(stringResource(R.string.no_plan))
            MonthView(state, onOpen, onActivity, Modifier.weight(1f))
            return@Column
        }

        // No view switching with unsaved changes: the month only shows what is saved.
        if (!editing) ViewTabs(monthly) { monthly = it }

        if (monthly) {
            MonthView(state, onOpen, onActivity, Modifier.weight(1f))
        } else {
            WeekStrip(plan, week, current) { scope.launch { list.animateScrollToItem(it - 1) } }

            LazyColumn(Modifier.weight(1f), state = list) {
                items(plan.weeks, key = { it }) { index ->
                    val n = index + 1
                    val monday = plan.weekStart(n)
                    val workouts = plan.inWeek(n)
                    Column {
                        Heading(
                            "${monday.format("d MMM")} – ${monday.plusDays(6).format("d MMM")}",
                            stringResource(
                                R.string.week_progress,
                                km(workouts.sumOf { data.logs[it.id]?.meters ?: 0 }), km(workouts.sumOf { it.meters }),
                            ),
                            top = if (index == 0) 14.dp else 28.dp,
                        )
                        // With pending changes the detail is not opened: it still shows the saved day.
                        WeekDays(
                            data, monday, workouts, today, { if (draft.isEmpty()) onOpen(it) }, ::move,
                            // Workouts are added before race day, once calendar changes are saved.
                            canAdd = { draft.isEmpty() && plan.raceDate?.let { race -> it < race } == true },
                            onAdd = onEdit,
                        )
                        if (draft.isEmpty() && n < plan.weeks && workouts.any { it.kind != Kind.RACE }) {
                            TextButton(onClick = { onPlanChange(plan.copyWeek(n, System.currentTimeMillis())) }) {
                                Text(stringResource(R.string.copy_week))
                            }
                        }
                    }
                }
                if (daysLeft >= 0) {
                    item {
                        Rule(strong = true)
                        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), Arrangement.SpaceBetween) {
                            Text(stringResource(R.string.race))
                            Text(
                                if (daysLeft == 0) stringResource(R.string.today) else stringResource(R.string.days_left, daysLeft),
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                    }
                }
            }

        }

        if (editing) {
            Muted(stringResource(R.string.unsaved_changes), Modifier.align(Alignment.CenterHorizontally).padding(vertical = 4.dp))
            PrimaryButton(stringResource(R.string.save_changes)) {
                onSave(draft)
                draft = HashMap()
            }
            LineButton(stringResource(R.string.cancel), Modifier.fillMaxWidth().padding(bottom = 8.dp)) { draft = HashMap() }
        }
    }
}

/** The seven days. Long press and drag a pending workout to another day; if taken, they swap. */
@Composable
private fun WeekDays(
    data: PlanData, monday: LocalDate, workouts: List<Workout>, today: LocalDate,
    onOpen: (String) -> Unit, onMove: (String, LocalDate) -> Unit,
    canAdd: (LocalDate) -> Boolean, onAdd: (LocalDate) -> Unit,
) {
    // Vertical position of each row, to know which day it is dropped on.
    val rows = remember { mutableStateMapOf<LocalDate, ClosedFloatingPointRange<Float>>() }
    var dragged by remember(monday) { mutableStateOf<LocalDate?>(null) }
    var distance by remember(monday) { mutableFloatStateOf(0f) }
    val days = (0L..6L).map { monday.plusDays(it) }
    val currentWorkouts by rememberUpdatedState(workouts)
    val currentOpen by rememberUpdatedState(onOpen)
    val currentMove by rememberUpdatedState(onMove)
    val haptics = LocalHapticFeedback.current

    fun target(): LocalDate? {
        val row = dragged?.let { rows[it] } ?: return null
        val center = (row.start + row.endInclusive) / 2 + distance
        return days.firstOrNull { day ->
            // A finished workout does not move, so it cannot be swapped either.
            day != dragged && rows[day]?.contains(center) == true &&
                currentWorkouts.none { it.date == day && data.logs.containsKey(it.id) }
        }
    }
    val over = target()

    days.forEach { date ->
        val workout = workouts.firstOrNull { it.date == date }
        Box(
            Modifier
                .onGloballyPositioned { rows[date] = it.positionInParent().y.let { top -> top..top + it.size.height } }
                .zIndex(if (dragged == date) 1f else 0f)
                .graphicsLayer { translationY = if (dragged == date) distance else 0f },
        ) {
            if (workout == null) {
                RestRow(date, highlighted = over == date, onAdd = if (canAdd(date)) ({ onAdd(date) }) else null)
            } else {
                val done = data.logs.containsKey(workout.id)
                val drag = if (done) Modifier else Modifier.pointerInput(workout.id, date) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = {
                            distance = 0f
                            dragged = date
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        },
                        onDrag = { change, amount -> change.consume(); distance += amount.y },
                        onDragEnd = {
                            target()?.let { currentMove(workout.id, it) }
                            dragged = null
                        },
                        onDragCancel = { dragged = null },
                    )
                }
                DayCard(workout, done, today, over == date, { currentOpen(it) }, drag)
            }
        }
    }
}

/** Weeks or month, with the open one underlined. */
@Composable
private fun ViewTabs(monthly: Boolean, onChange: (Boolean) -> Unit) {
    Column(Modifier.padding(bottom = 4.dp)) {
        Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            listOf(R.string.view_weeks, R.string.view_month).forEachIndexed { index, label ->
                val chosen = monthly == (index == 1)
                Column(
                    Modifier.width(IntrinsicSize.Max).selectable(selected = chosen, role = Role.Tab) { onChange(index == 1) }
                        .heightIn(min = 48.dp),
                    verticalArrangement = Arrangement.Bottom,
                ) {
                    Text(
                        stringResource(label), Modifier.padding(bottom = 4.dp),
                        color = if (chosen) Line.Text else Line.Muted, style = MaterialTheme.typography.titleMedium,
                    )
                    Box(Modifier.fillMaxWidth().height(4.dp).background(if (chosen) Line.Now else Line.Bg))
                }
            }
        }
        Rule()
    }
}

/** The weeks of the plan as large boxes to swipe through; the one on screen is filled. */
@Composable
private fun WeekStrip(plan: Plan, shown: Int, current: Int, onPick: (Int) -> Unit) {
    val strip = rememberLazyListState(initialFirstVisibleItemIndex = (shown - 2).coerceAtLeast(0))
    LaunchedEffect(shown) { strip.animateScrollToItem((shown - 2).coerceAtLeast(0)) }
    LazyRow(Modifier.fillMaxWidth().padding(top = 10.dp), strip, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(plan.weeks) { index ->
            val n = index + 1
            val chosen = n == shown
            val color = if (chosen) Line.Bg else Line.Text
            Column(
                Modifier.width(72.dp).height(64.dp).background(if (chosen) Line.Text else Line.Raised)
                    .selectable(selected = chosen) { onPick(n) },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // The week that is running keeps a mark, whichever one is being looked at.
                Box(Modifier.fillMaxWidth().height(4.dp).background(if (n == current) Line.Now else Color.Transparent))
                Text("$n", color = color, style = MaterialTheme.typography.titleLarge)
                Text(plan.weekStart(n).format("d MMM"), color = color, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun DateColumn(date: LocalDate, highlighted: Boolean = false) {
    val color = if (highlighted) Line.Now else Line.Text
    Column(Modifier.width(34.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            stringResource(R.string.week_letters)[date.dayOfWeek.value - 1].toString(),
            color = if (highlighted) Line.Now else Line.Muted, style = MaterialTheme.typography.labelSmall,
        )
        Text("${date.dayOfMonth}", color = color, style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun RestRow(date: LocalDate, highlighted: Boolean, onAdd: (() -> Unit)?) {
    val border = if (highlighted) Modifier.border(2.dp, Line.Now) else Modifier
    val add = if (onAdd != null) Modifier.clickable(onClickLabel = stringResource(R.string.add_workout), onClick = onAdd) else Modifier
    Column(Modifier.fillMaxWidth().then(border).then(add)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            DateColumn(date)
            Muted(stringResource(R.string.rest), Modifier.weight(1f).padding(start = 14.dp))
            if (onAdd != null) Muted("+", Modifier.padding(end = 4.dp))
        }
        Rule()
    }
}

@Composable
private fun DayCard(workout: Workout, done: Boolean, today: LocalDate, highlighted: Boolean, onOpen: (String) -> Unit, drag: Modifier) {
    val isToday = workout.date == today
    val open by rememberUpdatedState(onOpen)
    Column(
        // No clickable: it would open the workout on release after a long press.
        Modifier.fillMaxWidth()
            // Opaque, so a dragged row covers the ones it passes over.
            .background(Line.Bg)
            .then(if (highlighted) Modifier.border(2.dp, Line.Now) else Modifier)
            .semantics(mergeDescendants = true) { onClick { open(workout.id); true } }
            .pointerInput(workout.id) { detectTapGestures(onLongPress = {}, onTap = { open(workout.id) }) }
            .then(drag),
    ) {
        Row(Modifier.heightIn(min = 68.dp).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            DateColumn(workout.date, isToday)
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text(title(workout), style = MaterialTheme.typography.titleMedium)
                Muted(paceLine(workout))
                if (done) Text("✓ " + stringResource(R.string.done_label), color = Line.Ok, style = MaterialTheme.typography.labelMedium)
                else if (isToday) Text(stringResource(R.string.today_label), color = Line.Now, style = MaterialTheme.typography.labelMedium)
            }
            Text(km(workout.meters), style = MaterialTheme.typography.titleLarge)
            Text(" km", style = MaterialTheme.typography.labelMedium)
        }
        Rule()
    }
}
