package com.ownpace.app.ui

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

    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
        plan.raceDate?.let {
            val text = if (plan.name.isBlank()) stringResource(R.string.race_on, it.dayMonth()) else "${plan.name}, ${it.dayMonth()}"
            Muted(text, Modifier.padding(top = 4.dp))
        }
        Text(stringResource(R.string.plan_title), style = MaterialTheme.typography.headlineLarge)

        if (plan.isEmpty) {
            Muted(stringResource(R.string.no_plan))
            MonthView(state, onOpen, onActivity, Modifier.weight(1f))
            return@Column
        }

        // No view switching with unsaved changes: the month only shows what is saved.
        if (!editing) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                listOf(R.string.view_weeks, R.string.view_month).forEachIndexed { index, label ->
                    SegmentedButton(
                        selected = monthly == (index == 1),
                        onClick = { monthly = index == 1 },
                        shape = SegmentedButtonDefaults.itemShape(index, 2),
                        modifier = Modifier.heightIn(min = 48.dp),
                        icon = {},
                    ) { Text(stringResource(label)) }
                }
            }
        }

        if (monthly) {
            MonthView(state, onOpen, onActivity, Modifier.weight(1f))
        } else {
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                (1..plan.weeks).forEach { n ->
                    Column(
                        Modifier.weight(1f).clickable { scope.launch { list.animateScrollToItem(n - 1) } },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        val color = when {
                            n == current -> Line.Now
                            n < current -> Line.Rail
                            else -> Line.Divider
                        }
                        Box(Modifier.fillMaxWidth().height(6.dp).background(color, CircleShape))
                        Text(if (plan.weeks <= 14 || n % 2 == 1) "$n" else "", maxLines = 1, color = if (n == week) Line.Text else Line.Muted, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            LazyColumn(Modifier.weight(1f), state = list) {
                items(plan.weeks, key = { it }) { index ->
                    val n = index + 1
                    val monday = plan.weekStart(n)
                    val workouts = plan.inWeek(n)
                    Column {
                        // The month heads the first week that starts in it.
                        if (n == 1 || monday.month != monday.minusWeeks(1).month) {
                            Text(
                                monday.format("LLLL").replaceFirstChar { it.uppercase() },
                                Modifier.padding(top = 12.dp), style = MaterialTheme.typography.headlineSmall,
                            )
                        }
                        Text(
                            stringResource(R.string.week_header, n, monday.format("d MMM"), monday.plusDays(6).format("d MMM")),
                            Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleMedium,
                        )
                        Muted(
                            stringResource(R.string.week_progress, km(workouts.sumOf { data.logs[it.id]?.meters ?: 0 }), km(workouts.sumOf { it.meters })),
                            Modifier.padding(bottom = 4.dp),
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
                        HorizontalDivider(Modifier.padding(top = 16.dp), color = Line.Divider)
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
            OutlinedButton(
                onClick = { draft = HashMap() },
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp).heightIn(min = 52.dp),
                shape = RoundedCornerShape(12.dp),
            ) { Text(stringResource(R.string.cancel), style = MaterialTheme.typography.labelLarge) }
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

@Composable
private fun DateColumn(date: LocalDate) {
    Column(Modifier.width(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(stringResource(R.string.week_letters)[date.dayOfWeek.value - 1].toString(), color = Line.Muted, style = MaterialTheme.typography.labelSmall)
        Text("${date.dayOfMonth}", style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun RestRow(date: LocalDate, highlighted: Boolean, onAdd: (() -> Unit)?) {
    val border = if (highlighted) Modifier.border(2.dp, Line.Now, RoundedCornerShape(14.dp)) else Modifier
    val add = if (onAdd != null) Modifier.clickable(onClickLabel = stringResource(R.string.add_workout), onClick = onAdd) else Modifier
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).then(border).then(add).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        DateColumn(date)
        Muted(stringResource(R.string.rest), Modifier.weight(1f).padding(start = 14.dp))
        if (onAdd != null) Muted("+")
    }
}

@Composable
private fun DayCard(workout: Workout, done: Boolean, today: LocalDate, highlighted: Boolean, onOpen: (String) -> Unit, drag: Modifier) {
    val isToday = workout.date == today
    val open by rememberUpdatedState(onOpen)
    Card(
        // No Card(onClick): it would open the workout on release after a long press.
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
            .semantics(mergeDescendants = true) { onClick { open(workout.id); true } }
            .pointerInput(workout.id) { detectTapGestures(onLongPress = {}, onTap = { open(workout.id) }) }
            .then(drag),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Line.Raised, contentColor = Line.Text),
        border = if (isToday || highlighted) BorderStroke(2.dp, Line.Now) else null,
    ) {
        Row(Modifier.heightIn(min = 64.dp).padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            DateColumn(workout.date)
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text(title(workout), style = MaterialTheme.typography.titleMedium)
                Muted(shortLine(workout))
            }
            val (text, color) = when {
                done -> "✓ " + stringResource(R.string.done_label) to Line.Ok
                isToday -> stringResource(R.string.today_label) to Line.Now
                else -> "›" to Line.Muted
            }
            Text(text, color = color, style = MaterialTheme.typography.labelMedium)
        }
    }
}
