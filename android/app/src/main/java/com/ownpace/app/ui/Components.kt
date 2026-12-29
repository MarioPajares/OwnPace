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
import androidx.compose.ui.unit.Dp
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

/** Scrollable content with the actions pinned to the bottom; they step aside while the keyboard is up. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Screen(actions: @Composable ColumnScope.() -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 4.dp), content = content)
        if (!WindowInsets.isImeVisible) actions()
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
fun SectionTitle(text: String, top: Dp = 12.dp) =
    Text(text, Modifier.padding(top = top, bottom = 6.dp), color = Line.Muted, style = MaterialTheme.typography.bodyMedium)

/** The heading of a main screen: a line of context above its title, clear of what follows. */
@Composable
fun ScreenHeader(context: String?, title: String) =
    // The end stays free for the settings button.
    Column(Modifier.padding(top = 12.dp, end = 48.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        context?.let { Muted(it) }
        Text(title, style = MaterialTheme.typography.headlineLarge)
    }

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit) = PrimaryButton(text, true, onClick)

@Composable
fun PrimaryButton(text: String, enabled: Boolean, onClick: () -> Unit) {
    Button(
        onClick,
        Modifier.fillMaxWidth().padding(vertical = 8.dp).heightIn(min = 54.dp),
        enabled = enabled,
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(disabledContainerColor = Line.Raised, disabledContentColor = Line.Rail),
    ) { Text(text, style = MaterialTheme.typography.labelLarge) }
}

/** Filled, borderless text fields for forms. */
@Composable
fun fieldColors() = TextFieldDefaults.colors(
    focusedContainerColor = Line.Raised,
    unfocusedContainerColor = Line.Raised,
    errorContainerColor = Line.Raised,
    focusedIndicatorColor = Color.Transparent,
    unfocusedIndicatorColor = Color.Transparent,
    errorIndicatorColor = Line.Error,
)

val FieldShape = RoundedCornerShape(16.dp)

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
        Kind.RACE_PACE -> R.string.tag_race_pace
        Kind.LONG -> R.string.tag_endurance
        Kind.RACE -> R.string.tag_race
    },
)

/** 1000 -> "1 km"; 800 -> "800 m". */
fun distance(meters: Int): String = if (meters < 1000) "$meters m" else "${km(meters)} km"

@Composable
fun title(workout: Workout): String = title(workout, LocalContext.current.resources)

fun title(workout: Workout, resources: Resources): String {
    val main = workout.intervals ?: workout.blocks.firstOrNull { it.section == Section.MAIN }
    val reps = main?.repeats ?: 1
    val meters = main?.steps?.first()?.meters ?: 0
    fun name(base: Int) = resources.getString(base).let {
        if (reps > 1) "$it $reps × ${distance(meters)}" else "$it ${distance(meters)}"
    }
    return when (workout.kind) {
        Kind.EASY -> resources.getString(
            if (workout.steps.any { it.type == StepType.GOAL }) R.string.progression_run else R.string.easy_run,
        )
        Kind.LONG -> resources.getString(
            if (workout.steps.any { it.type == StepType.GOAL }) R.string.long_run_goal else R.string.long_run,
        )
        Kind.RACE -> resources.getString(raceName(RaceDistance.entries.firstOrNull { it.meters == workout.meters }))
        Kind.INTERVALS -> name(R.string.intervals_name)
        Kind.HILLS -> resources.getString(R.string.hills_title, reps, distance(meters))
        Kind.THRESHOLD -> name(R.string.threshold_name)
        Kind.RACE_PACE -> name(R.string.race_pace_name)
    }
}

fun raceName(distance: RaceDistance?): Int = when (distance) {
    RaceDistance.FIVE_K -> R.string.race_5k
    RaceDistance.TEN_K -> R.string.race_10k
    RaceDistance.HALF -> R.string.race_half
    RaceDistance.MARATHON -> R.string.race_marathon
    null -> R.string.race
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
                StepType.FAST, StepType.RACE, StepType.THRESHOLD, StepType.GOAL, StepType.UPHILL -> 1f to Line.Now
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
