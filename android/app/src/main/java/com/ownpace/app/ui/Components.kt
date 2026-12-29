package com.ownpace.app.ui

import android.content.res.Resources
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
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
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 4.dp), content = content)
        if (!WindowInsets.isImeVisible) actions()
    }
}

@Composable
fun BackRow(onBack: () -> Unit) {
    val label = stringResource(R.string.back)
    Row(
        Modifier.clickable(role = Role.Button, onClick = onBack).heightIn(min = 48.dp).padding(end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(painterResource(R.drawable.ic_back), contentDescription = null)
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

/** The title of a screen with its context underneath. */
@Composable
fun Title(title: String, context: String? = null, modifier: Modifier = Modifier) =
    Column(modifier.padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.headlineLarge)
        context?.let { Muted(it) }
    }

/** The title of a main screen; its end stays free for the settings button. */
@Composable
fun ScreenHeader(context: String?, title: String) = Title(title, context, Modifier.padding(top = 8.dp, end = 48.dp))

@Composable
fun Muted(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, color = Line.Muted, style = MaterialTheme.typography.bodyMedium)

/** A small label over a control. */
@Composable
fun SectionTitle(text: String, top: Dp = 14.dp) =
    Text(text, Modifier.padding(top = top, bottom = 6.dp), color = Line.Muted, style = MaterialTheme.typography.bodyMedium)

/** The heading of a part of a screen, with a figure at its end and a strong rule below. */
@Composable
fun Heading(text: String, end: String? = null, top: Dp = 24.dp) {
    Column(Modifier.fillMaxWidth().padding(top = top)) {
        Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.Bottom) {
            Text(text, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            end?.let { Text(it, style = MaterialTheme.typography.titleMedium) }
        }
        Rule(strong = true)
    }
}

@Composable
fun Rule(strong: Boolean = false) =
    HorizontalDivider(thickness = if (strong) 2.dp else 1.dp, color = if (strong) Line.Text else Line.Divider)

/** A figure under its label. */
@Composable
fun Stat(value: String, label: String, modifier: Modifier = Modifier, color: Color = Line.Text, style: TextStyle? = null) {
    Column(modifier) {
        Muted(label)
        Text(value, color = color, style = style ?: MaterialTheme.typography.headlineSmall)
    }
}

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit) = PrimaryButton(text, true, onClick)

@Composable
fun PrimaryButton(text: String, enabled: Boolean, onClick: () -> Unit) {
    Button(
        onClick,
        Modifier.fillMaxWidth().padding(vertical = 8.dp).heightIn(min = 56.dp),
        enabled = enabled,
        shape = RectangleShape,
        colors = ButtonDefaults.buttonColors(disabledContainerColor = Line.Raised, disabledContentColor = Line.Muted),
    ) { Text(text, style = MaterialTheme.typography.labelLarge) }
}

/** A secondary action: outlined, never filled. */
@Composable
fun LineButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    OutlinedButton(
        onClick,
        modifier.heightIn(min = 52.dp),
        shape = RectangleShape,
        border = BorderStroke(2.dp, Line.Text),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = Line.Text),
        contentPadding = PaddingValues(horizontal = 8.dp),
    ) { Text(text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center) }
}

/** A text field drawn as a label, its value and a rule. */
@Composable
fun LineField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    minLines: Int = 1,
    error: String? = null,
) {
    BasicTextField(
        value, onChange, modifier.fillMaxWidth(),
        textStyle = MaterialTheme.typography.titleLarge.copy(color = Line.Text),
        cursorBrush = SolidColor(Line.Now),
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        visualTransformation = visualTransformation,
        singleLine = minLines == 1,
        minLines = minLines,
        decorationBox = { field ->
            Column(Modifier.padding(top = 10.dp)) {
                Muted(label)
                Box(Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 6.dp)) { field() }
                HorizontalDivider(thickness = 2.dp, color = if (error != null) Line.Error else Line.Text)
                error?.let { Text(it, color = Line.Error, style = MaterialTheme.typography.bodySmall) }
            }
        },
    )
}

/** One choice out of a few, side by side in one frame. */
@Composable
fun <T> Choice(
    options: List<T>,
    selected: T?,
    label: (T) -> String,
    spoken: (T) -> String,
    onSelect: (T) -> Unit,
    enabled: Boolean = true,
) {
    Row(Modifier.fillMaxWidth().border(2.dp, Line.Text).padding(2.dp).selectableGroup()) {
        options.forEach {
            val chosen = it == selected
            val name = spoken(it)
            Box(
                Modifier.weight(1f)
                    .heightIn(min = 48.dp)
                    .background(if (chosen) Line.Text else Color.Transparent)
                    .selectable(selected = chosen, enabled = enabled, role = Role.RadioButton) { onSelect(it) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label(it),
                    Modifier.clearAndSetSemantics { contentDescription = name },
                    color = if (chosen) Line.Bg else Line.Text,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }
}

/** A square switch with its sentence. */
@Composable
fun SwitchRow(text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Column {
        Row(
            Modifier.fillMaxWidth().toggleable(value = checked, role = Role.Switch, onValueChange = onChange).heightIn(min = 60.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text, Modifier.weight(1f).padding(end = 12.dp), style = MaterialTheme.typography.bodyLarge)
            Box(
                Modifier.size(52.dp, 28.dp).border(2.dp, Line.Text).padding(5.dp),
                contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart,
            ) {
                Box(Modifier.size(18.dp).background(if (checked) Line.Now else Line.Text))
            }
        }
        Rule()
    }
}

/** A row that opens something, with an optional detail before the arrow. */
@Composable
fun LinkRow(label: String, onClick: () -> Unit, detail: String? = null, color: Color = Line.Text, height: Dp = 56.dp) {
    Column {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = height).padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(label, Modifier.weight(1f), color = color, style = MaterialTheme.typography.bodyLarge)
            detail?.let { Muted(it) }
            Icon(painterResource(R.drawable.ic_next), contentDescription = null, tint = Line.Muted)
        }
        Rule()
    }
}

/** Pace of the main part of a workout: its range, or a single value. */
@Composable
fun paceLine(workout: Workout): String {
    val step = workout.blocks.let { blocks ->
        // In runs with a faster finish the easy opening pace leads, not the fast section.
        if (workout.kind == Kind.LONG || workout.kind == Kind.EASY) blocks.firstOrNull()
        else blocks.firstOrNull { it.section == Section.MAIN }
    }?.steps?.firstOrNull()
    return when {
        step == null || step.type.byEffort || workout.mainPace == null -> stringResource(R.string.by_feel)
        step.fastest == step.slowest -> "${clock(step.fastest)} /km"
        else -> "${clock(step.fastest)}–${clock(step.slowest)} /km"
    }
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

/** Intensity profile: width is distance, height is pace. */
@Composable
fun Profile(workout: Workout, modifier: Modifier = Modifier) {
    val description = stringResource(R.string.profile_description)
    Row(
        modifier.fillMaxWidth().height(72.dp).semantics { contentDescription = description },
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
            Box(Modifier.weight(if (step.type == StepType.REST) 200f else step.meters.toFloat()).fillMaxHeight(height).background(color))
        }
    }
}

