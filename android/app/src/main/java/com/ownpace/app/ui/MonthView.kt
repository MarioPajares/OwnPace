package com.ownpace.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.dp
import com.ownpace.app.R
import com.ownpace.app.data.RunLog
import com.ownpace.app.domain.*
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.launch

private enum class Mark { DONE, PLANNED, MISSED, RACE }

/** The month at a glance: planned and run. Tap a day to see its detail. */
@Composable
fun MonthView(state: UiState, onOpen: (String) -> Unit, onActivity: (String) -> Unit, modifier: Modifier = Modifier) {
    val (data, today) = state
    val plan = data.plan
    var selected by rememberSaveable { mutableStateOf(today) }
    val month = YearMonth.from(selected)

    val workouts = plan.workouts.associateBy { it.id }
    val runs: Map<LocalDate, List<RunLog>> = data.logs.values
        .filter { it.meters > 0 }
        .mapNotNull { log -> dateOf(log, workouts[log.workoutId], data.moves)?.let { it to log } }
        .groupBy({ it.first }, { it.second })
    val first = minOf(YearMonth.from(today), runs.keys.minOrNull()?.let(YearMonth::from) ?: YearMonth.from(today))
    val last = maxOf(YearMonth.from(today), YearMonth.from(plan.raceDate ?: today))

    // One month per page: swipe sideways or use the arrows.
    fun pageOf(other: YearMonth) = ChronoUnit.MONTHS.between(first, other).toInt()
    val pager = rememberPagerState(initialPage = pageOf(month)) { pageOf(last) + 1 }
    val scope = rememberCoroutineScope()
    // Importing old runs changes the first month, so the page has to be repositioned.
    LaunchedEffect(first) { pager.scrollToPage(pageOf(month)) }
    LaunchedEffect(pager.settledPage) {
        val shown = first.plusMonths(pager.settledPage.toLong())
        if (shown != YearMonth.from(selected)) {
            selected = if (shown == YearMonth.from(today)) today else shown.atDay(1)
        }
    }

    Column(modifier.verticalScroll(rememberScrollState())) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } }, enabled = month > first) {
                Icon(painterResource(R.drawable.ic_back), stringResource(R.string.previous_month))
            }
            Text(
                month.atDay(1).format("LLLL yyyy").replaceFirstChar { it.uppercase() },
                Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                style = MaterialTheme.typography.headlineSmall,
            )
            IconButton(onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } }, enabled = month < last) {
                Icon(painterResource(R.drawable.ic_next), stringResource(R.string.next_month))
            }
        }

        val inMonth = runs.filterKeys { YearMonth.from(it) == month }.values.flatten()
        Muted(
            stringResource(R.string.month_summary, km(inMonth.sumOf { it.meters }), inMonth.size),
            Modifier.align(Alignment.CenterHorizontally),
        )

        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            stringResource(R.string.week_letters).forEach {
                Text(
                    it.toString(), Modifier.weight(1f), color = Line.Muted,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center, style = MaterialTheme.typography.labelSmall,
                )
            }
        }
        // Always room for six weeks, so the selected day's workout stays in the same place in every month.
        HorizontalPager(pager, Modifier.fillMaxWidth().height(48.dp * 6), verticalAlignment = Alignment.Top) { page ->
            val shown = first.plusMonths(page.toLong())
            // Blanks up to the weekday on which the month starts.
            val blanks = shown.atDay(1).dayOfWeek.value - 1
            val cells = List<LocalDate?>(blanks) { null } + (1..shown.lengthOfMonth()).map(shown::atDay)
            Column {
                cells.chunked(7).forEach { week ->
                    Row(Modifier.fillMaxWidth()) {
                        (0 until 7).forEach { index ->
                            val date = week.getOrNull(index)
                            if (date == null) {
                                Spacer(Modifier.weight(1f))
                            } else {
                                val workout = plan.on(date)
                                val mark = when {
                                    date in runs -> Mark.DONE
                                    workout == null -> null
                                    workout.kind == Kind.RACE -> Mark.RACE
                                    date < today -> Mark.MISSED
                                    else -> Mark.PLANNED
                                }
                                Day(date, mark, date == today, date == selected, Modifier.weight(1f)) { selected = date }
                            }
                        }
                    }
                }
            }
        }

        Heading(selected.long(), top = 16.dp)
        val workout = plan.on(selected)
        val done = runs[selected].orEmpty()
        // The planned workout, unless it is already listed below as done.
        if (workout != null && done.none { it.workoutId == workout.id }) {
            Entry(title(workout), "${km(workout.meters)} km · ${paceLine(workout)}", null) { onOpen(workout.id) }
        }
        done.sortedBy { it.startedAt }.forEach { log ->
            val own = workouts[log.workoutId]
            Entry(
                own?.let { title(it) } ?: stringResource(R.string.free_run),
                "${km(log.meters)} km en ${clock(log.seconds)}, ${clock(paceOf(log.meters, log.seconds))} /km",
                "✓ " + stringResource(R.string.done_label),
            ) { if (log.startedAt != null || own == null) onActivity(log.workoutId) else onOpen(log.workoutId) }
        }
        if (workout == null && done.isEmpty()) Muted(stringResource(R.string.rest))
    }
}

@Composable
private fun Day(date: LocalDate, mark: Mark?, isToday: Boolean, isSelected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val description = listOfNotNull(
        date.long(),
        if (isToday) stringResource(R.string.today) else null,
        when (mark) {
            Mark.DONE -> stringResource(R.string.done)
            Mark.PLANNED, Mark.MISSED -> stringResource(R.string.planned)
            Mark.RACE -> stringResource(R.string.tag_race)
            null -> null
        },
    ).joinToString(", ")
    // The selected day is filled; race day is filled in the accent colour.
    val race = mark == Mark.RACE
    val background = when {
        race -> Line.Now
        isSelected -> Line.Text
        else -> Color.Transparent
    }
    val color = when {
        race -> Line.OnNow
        isSelected -> Line.Bg
        isToday -> Line.Now
        else -> Line.Text
    }
    Column(
        modifier.height(48.dp).padding(1.dp).background(background)
            .then(if (race && isSelected) Modifier.border(2.dp, Line.Text) else Modifier)
            .selectable(selected = isSelected, onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = description
                selected = isSelected
                onClick { onClick(); true }
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("${date.dayOfMonth}", color = color, style = MaterialTheme.typography.titleMedium)
        // The bar below says what happened; its space is always reserved so numbers do not jump.
        val bar = when (mark) {
            Mark.DONE -> Line.Ok
            Mark.PLANNED -> Line.Now
            Mark.MISSED -> Line.Rail
            Mark.RACE, null -> Color.Transparent
        }
        Box(Modifier.size(18.dp, 4.dp).background(bar))
    }
}

@Composable
private fun Entry(name: String, detail: String, status: String?, onClick: () -> Unit) {
    Surface(onClick = onClick, modifier = Modifier.fillMaxWidth(), color = Line.Bg, contentColor = Line.Text) {
        Column {
            Row(Modifier.heightIn(min = 64.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 14.dp)) {
                    Text(name, style = MaterialTheme.typography.titleMedium)
                    Muted(detail)
                }
                Text(status ?: "›", color = if (status != null) Line.Ok else Line.Muted, style = MaterialTheme.typography.labelMedium)
            }
            Rule()
        }
    }
}
