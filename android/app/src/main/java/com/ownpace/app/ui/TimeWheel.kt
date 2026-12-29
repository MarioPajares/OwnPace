package com.ownpace.app.ui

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

private val ROW = 52.dp
private const val SHOWN = 5

/** A time picked by spinning three wheels: hours, minutes and seconds. */
@Composable
fun TimeWheel(seconds: Int, onChange: (Int) -> Unit) {
    val total by rememberUpdatedState(seconds)
    val report by rememberUpdatedState(onChange)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        listOf(Triple(3600, 9, "h"), Triple(60, 59, "m"), Triple(1, 59, "s")).forEachIndexed { index, (size, last, unit) ->
            if (index > 0) Text(":", Modifier.padding(horizontal = 6.dp), color = Line.Muted, style = MaterialTheme.typography.headlineMedium)
            val value = seconds / size % if (size == 3600) 10 else 60
            Wheel(value, last, unit, Modifier.weight(1f)) { picked ->
                val current = total / size % if (size == 3600) 10 else 60
                report(total + (picked - current) * size)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Wheel(value: Int, last: Int, unit: String, modifier: Modifier, onPick: (Int) -> Unit) {
    val list = rememberLazyListState(value)
    val scope = rememberCoroutineScope()
    val shown by rememberUpdatedState(value)
    val pick by rememberUpdatedState(onPick)
    val half = with(androidx.compose.ui.platform.LocalDensity.current) { ROW.toPx() / 2 }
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

    Box(modifier.height(ROW * SHOWN).semantics { contentDescription = "$value $unit" }, contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxWidth().height(ROW).clip(FieldShape).background(Line.Raised))
        LazyColumn(
            Modifier.fillMaxSize(),
            state = list,
            flingBehavior = rememberSnapFlingBehavior(list),
            contentPadding = PaddingValues(vertical = ROW * (SHOWN / 2)),
        ) {
            items(last + 1) { number ->
                Box(
                    Modifier.fillMaxWidth().height(ROW).clickable { scope.launch { list.animateScrollToItem(number) } },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "$number$unit",
                        // Rows fade as they leave the middle, as on a drum.
                        Modifier.alpha(when (kotlin.math.abs(number - centre)) { 0 -> 1f; 1 -> 0.7f; else -> 0.3f }),
                        color = if (number == centre) Line.Text else Line.Muted,
                        style = if (number == centre) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleLarge,
                    )
                }
            }
        }
    }
}

/** The picked time said back, as in "10K in 48:30". */
@Composable
fun TimeSentence(text: String) = Text(
    text,
    Modifier.fillMaxWidth().padding(top = 12.dp),
    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
    color = Line.Muted,
    style = MaterialTheme.typography.titleMedium,
)

/** Where each wheel starts for a distance, before the runner moves it. */
fun usualSeconds(meters: Int): Int = when {
    meters <= 5_000 -> 30 * 60
    meters <= 10_000 -> 60 * 60
    meters <= 22_000 -> 2 * 3600
    else -> 4 * 3600 + 30 * 60
}
