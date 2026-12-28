package com.ownpace.app.ui

import android.content.res.Resources
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ownpace.app.R
import com.ownpace.app.domain.*
import java.time.LocalDate
import java.time.format.DateTimeFormatter

fun LocalDate.format(pattern: String): String = DateTimeFormatter.ofPattern(pattern, appLocale).format(this)
@Composable
fun LocalDate.long(): String = format(stringResource(R.string.pattern_long)).replaceFirstChar { it.uppercase(appLocale) }

@Composable
fun LocalDate.dayMonth(): String = format(stringResource(R.string.pattern_day_month))

/** Scrollable content with the actions pinned to the bottom. */
@Composable
fun Screen(actions: @Composable ColumnScope.() -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 4.dp), content = content)
        actions()
    }
}

@Composable
fun BackRow(label: String, onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) {
            Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back))
        }
        Muted(label)
    }
}

@Composable
fun Muted(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, color = Line.Muted, style = MaterialTheme.typography.bodyMedium)

@Composable
fun SectionTitle(text: String) =
    Text(text, Modifier.padding(top = 12.dp, bottom = 4.dp), color = Line.Muted, style = MaterialTheme.typography.bodyMedium)

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit) {
    Button(onClick, Modifier.fillMaxWidth().padding(bottom = 8.dp).heightIn(min = 52.dp), shape = RoundedCornerShape(12.dp)) {
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun KindTag(kind: Kind) {
    Text(
        kindLabel(kind),
        Modifier.border(2.dp, Line.Now, CircleShape).padding(horizontal = 12.dp, vertical = 2.dp),
        color = Line.Now, style = MaterialTheme.typography.labelMedium,
    )
}

@Composable
fun kindLabel(kind: Kind) = stringResource(
    when (kind) {
        Kind.EASY -> R.string.tag_easy
        Kind.INTERVALS -> R.string.tag_speed
        Kind.HILLS -> R.string.tag_hills
        Kind.THRESHOLD -> R.string.tag_threshold
        Kind.HALF_PACE -> R.string.tag_half
        Kind.LONG, Kind.HOTSPOT, Kind.LONG_PROGRESSIVE -> R.string.tag_endurance
        Kind.PROGRESSIVE, Kind.OVER_UNDERS -> R.string.tag_tempo
        Kind.BROKEN_MILES -> R.string.tag_speed
        Kind.RACE -> R.string.tag_race
    },
)

/** 1000 -> "1 km"; 800 -> "800 m". */
fun distance(meters: Int): String = if (meters < 1000) "$meters m" else "${km(meters)} km"

/** Distance as written in English, for titles and descriptions. */
fun englishDistance(meters: Int): String = distance(meters).replace(',', '.')

@Composable
fun title(workout: Workout): String = title(workout, LocalContext.current.resources)

fun title(workout: Workout, resources: Resources): String {
    val main = workout.intervals ?: workout.blocks.firstOrNull { it.section == Section.MAIN }
    val reps = main?.repeats ?: 1
    val meters = main?.steps?.first()?.meters ?: 0
    fun name(base: String) = if (reps > 1) "$base $reps × ${englishDistance(meters)}" else "$base ${englishDistance(meters)}"
    return when (workout.kind) {
        Kind.EASY -> resources.getString(R.string.easy_run)
        Kind.LONG -> resources.getString(if (workout.intervals != null) R.string.long_run_half else R.string.long_run)
        Kind.RACE -> resources.getString(R.string.race)
        Kind.INTERVALS -> name(resources.getString(R.string.intervals_name))
        Kind.HILLS -> resources.getString(R.string.hills_title, reps)
        Kind.THRESHOLD -> name(resources.getString(R.string.threshold_name))
        Kind.HALF_PACE -> name(resources.getString(R.string.half_name))
        Kind.PROGRESSIVE -> resources.getString(R.string.progressive_title, englishDistance(main?.steps?.sumOf { it.meters } ?: 0))
        Kind.OVER_UNDERS -> resources.getString(R.string.over_unders_title, reps, englishDistance(main?.steps?.filter { it.type != StepType.JOG }?.sumOf { it.meters } ?: 0))
        Kind.BROKEN_MILES -> resources.getString(R.string.broken_miles_title, reps)
        Kind.HOTSPOT -> resources.getString(R.string.hotspot_title)
        Kind.LONG_PROGRESSIVE -> resources.getString(R.string.long_progressive_title)
    }
}

@Composable
fun summary(workout: Workout): String =
    stringResource(R.string.summary, km(workout.meters), (workout.seconds + 30) / 60)

/** Short line for lists: distance and pace, or whatever applies. */
@Composable
fun shortLine(workout: Workout): String {
    val effort = workout.mainPace?.let { "${clock(it)} /km" } ?: stringResource(R.string.by_feel)
    return "${km(workout.meters)} km, $effort"
}

/** Intensity profile: width is distance, height is pace. */
@Composable
fun Profile(workout: Workout, modifier: Modifier = Modifier) {
    val description = stringResource(R.string.profile_description)
    Row(
        modifier.fillMaxWidth().height(56.dp).semantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        workout.steps.forEach { step ->
            val (height, color) = when (step.type) {
                StepType.FAST, StepType.RACE, StepType.THRESHOLD, StepType.HALF, StepType.UPHILL, StepType.STEADY -> 1f to Line.Now
                StepType.JOG, StepType.DOWNHILL -> 0.3f to Line.Rail
                StepType.REST -> 0.15f to Line.Rail
                else -> 0.45f to Line.Rail
            }
            // A rest has no metres: it gets a fixed width.
            Box(Modifier.weight(if (step.type == StepType.REST) 200f else step.meters.toFloat()).fillMaxHeight(height).background(color, RoundedCornerShape(2.dp)))
        }
    }
}

@Composable
fun Stat(value: String, label: String, modifier: Modifier = Modifier, color: Color = Line.Text) {
    Column(modifier) {
        Text(value, color = color, style = MaterialTheme.typography.titleLarge)
        Muted(label)
    }
}
