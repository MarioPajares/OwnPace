package com.ownpace.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.ownpace.app.R
import com.ownpace.app.data.CatalogRace
import com.ownpace.app.data.CourseProfile
import com.ownpace.app.data.RaceCatalog
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

private const val MIN_QUERY = 3
private const val MAX_NAME = 40

/**
 * The race name, completed from the online calendar. [half] is null for distances the
 * calendar does not have, where it is a plain text field.
 */
@Composable
fun RaceField(
    half: Boolean?,
    name: String,
    onName: (String) -> Unit,
    picked: CatalogRace?,
    /** A name already chosen before, which is not searched until it is changed. */
    known: String? = null,
    onProfile: (CourseProfile) -> Unit,
    onPick: (CatalogRace?) -> Unit,
) {
    var results by remember(half) { mutableStateOf<List<CatalogRace>?>(null) }
    var busy by remember(half) { mutableStateOf(false) }
    var failed by remember(half) { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val searching = half != null && picked == null && name != known && name.trim().length >= MIN_QUERY

    // Searches once enough is typed, after a short pause so each letter is not a request.
    // Typing again cancels the search in flight, so a slow answer cannot overwrite a newer one.
    LaunchedEffect(name, half, picked) {
        results = null
        failed = false
        busy = false
        if (searching) {
            delay(600)
            busy = true
            try {
                results = RaceCatalog.search(name.trim(), half == true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failed = true
            }
            busy = false
        }
    }

    TextField(
        name,
        {
            onName(it.take(MAX_NAME))
            if (picked != null) onPick(null)
        },
        Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.race_name)) },
        singleLine = true,
        shape = FieldShape,
        colors = fieldColors(),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
    )
    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    if (failed) Text(stringResource(R.string.search_failed), color = Line.Error)
    results?.let { list ->
        if (list.isEmpty()) Muted(stringResource(R.string.no_races))
        list.take(6).forEach { race ->
            RaceRow(race) {
                focus.clearFocus()
                onName(race.name.take(MAX_NAME))
                onPick(race)
            }
        }
    }

    if (picked != null) {
        var profile by remember(picked.slug) { mutableStateOf<CourseProfile?>(null) }
        LaunchedEffect(picked.slug) {
            profile = try {
                RaceCatalog.profile(picked.slug)?.also(onProfile)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null // The chart is extra: without it the race is still chosen.
            }
        }
        // Without any data about the course there is nothing for the card to show.
        if (picked.climbMeters != null || profile != null) {
            val climb = picked.climbMeters?.let { " · " + stringResource(R.string.climb, it) }.orEmpty()
            val uri = LocalUriHandler.current
            Column(Modifier.fillMaxWidth().background(Line.Raised, FieldShape).padding(start = 16.dp, end = 16.dp, bottom = 10.dp)) {
                // The link shares the line with the city, so the card leaves room for the fields below.
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Muted("${picked.city}$climb", Modifier.weight(1f))
                    TextButton(onClick = { uri.openUri(picked.url) }, contentPadding = PaddingValues(0.dp)) {
                        Text(stringResource(R.string.race_source), style = MaterialTheme.typography.labelMedium)
                    }
                }
                profile?.let { ProfileChart(it) }
            }
        }
    }
}

@Composable
private fun RaceRow(race: CatalogRace, onClick: () -> Unit) {
    val climb = race.climbMeters?.let { " · " + stringResource(R.string.climb, it) }.orEmpty()
    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Line.Raised)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text(race.name, style = MaterialTheme.typography.titleMedium)
        val date = race.date?.let { "${it.dayMonth()} ${it.year}" } ?: stringResource(R.string.date_unconfirmed)
        Muted("${race.city} · $date$climb")
    }
}

@Composable
private fun ProfileChart(profile: CourseProfile) {
    val low = profile.heights.min()
    val high = profile.heights.max()
    val range = stringResource(R.string.heights_range, low.roundToInt(), high.roundToInt())
    // A flat course must look flat, so the chart never spans less than 100 m.
    val span = maxOf(high - low, 100f)
    Canvas(Modifier.fillMaxWidth().height(72.dp).semantics { contentDescription = range }) {
        val step = size.width / (profile.heights.size - 1)
        val line = Path()
        profile.heights.forEachIndexed { index, height ->
            val y = size.height * (1f - 0.1f - 0.85f * (height - low) / span)
            if (index == 0) line.moveTo(0f, y) else line.lineTo(index * step, y)
        }
        val area = Path().apply {
            addPath(line)
            lineTo(size.width, size.height)
            lineTo(0f, size.height)
            close()
        }
        drawPath(area, Line.Now.copy(alpha = 0.2f))
        drawPath(line, Line.Now, style = Stroke(width = 2.dp.toPx()))
    }
}
