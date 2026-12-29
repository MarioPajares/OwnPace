package com.ownpace.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.res.stringResource
import com.ownpace.app.R
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ownpace.app.domain.clock
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

private const val SHOWN = 3

/** A time picked by spinning three wheels: hours, minutes and seconds. [compact] leaves room for more fields. */
@Composable
fun TimeWheel(seconds: Int, compact: Boolean = false, onChange: (Int) -> Unit) {
    val total by rememberUpdatedState(seconds)
    val report by rememberUpdatedState(onChange)
    val units = listOf(R.string.unit_hours, R.string.unit_minutes, R.string.unit_seconds).map { stringResource(it) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        listOf(3600 to 9, 60 to 59, 1 to 59).forEachIndexed { index, (size, last) ->
            val value = seconds / size % if (size == 3600) 10 else 60
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Wheel(value, last, units[index], compact, Modifier.fillMaxWidth()) { picked ->
                    val current = total / size % if (size == 3600) 10 else 60
                    report(total + (picked - current) * size)
                }
                Muted(units[index])
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Wheel(value: Int, last: Int, unit: String, compact: Boolean, modifier: Modifier, onPick: (Int) -> Unit) {
    val row = if (compact) 40.dp else 64.dp
    val list = rememberLazyListState(value)
    val scope = rememberCoroutineScope()
    val shown by rememberUpdatedState(value)
    val pick by rememberUpdatedState(onPick)
    val half = with(androidx.compose.ui.platform.LocalDensity.current) { row.toPx() / 2 }
    val centre by remember { derivedStateOf { list.firstVisibleItemIndex + if (list.firstVisibleItemScrollOffset > half) 1 else 0 } }

    // Follows a time set from outside, such as the default of another distance.
    LaunchedEffect(value) {
        if (!list.isScrollInProgress && centre != value) list.scrollToItem(value)
    }
    // Reports once the wheel comes to rest, so passing numbers are not picks.
    LaunchedEffect(list) {
        snapshotFlow { list.isScrollInProgress }.drop(1).collect { moving ->
            if (!moving && centre != shown) pick(centre)
        }
    }

    Box(modifier.height(row * SHOWN).semantics { contentDescription = "$value $unit" }, contentAlignment = Alignment.Center) {
        Column(Modifier.fillMaxWidth().height(row), verticalArrangement = Arrangement.SpaceBetween) {
            HorizontalDivider(thickness = 3.dp, color = Line.Text)
            HorizontalDivider(thickness = 3.dp, color = Line.Text)
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            state = list,
            flingBehavior = rememberSnapFlingBehavior(list),
            contentPadding = PaddingValues(vertical = row * (SHOWN / 2)),
        ) {
            items(last + 1) { number ->
                Box(
                    Modifier.fillMaxWidth().height(row).clickable { scope.launch { list.animateScrollToItem(number) } },
                    contentAlignment = Alignment.Center,
                ) {
                    val big = if (compact) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.displayMedium
                    Text(
                        if (number < 10 && last > 9) "0$number" else "$number",
                        color = if (number == centre) Line.Text else Line.Muted,
                        style = if (number == centre) big else MaterialTheme.typography.titleLarge,
                    )
                }
            }
        }
    }
}

/** Where each wheel starts for a distance, before the runner moves it. */
fun usualSeconds(meters: Int): Int = when {
    meters <= 5_000 -> 30 * 60
    meters <= 10_000 -> 60 * 60
    meters <= 22_000 -> 2 * 3600
    else -> 4 * 3600 + 30 * 60
}
