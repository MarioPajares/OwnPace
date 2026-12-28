package com.ownpace.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.ownpace.app.R
import com.ownpace.app.domain.*

/** The workout written as plain text, to paste somewhere else. */
@Composable
private fun description(workout: Workout): String {
    val parts = mutableListOf(title(workout))
    workout.blocks.forEach { block ->
        val lines = block.steps.map { stepLine(it) }
        parts += if (block.repeats > 1) {
            (listOf(stringResource(R.string.desc_repeat, block.repeats), "----------") + lines + "----------").joinToString("\n")
        } else {
            lines.joinToString("\n")
        }
    }
    return parts.joinToString("\n\n")
}

@Composable
private fun stepLine(step: Step): String {
    val distance = englishDistance(step.meters)
    val range = "${clock(step.fastest)}–${clock(step.slowest)}"
    return when (step.type) {
        StepType.WARMUP -> stringResource(R.string.desc_warmup, distance, range)
        StepType.COOLDOWN -> stringResource(R.string.desc_cooldown, distance, range)
        StepType.EASY, StepType.LONG, StepType.TO_HILLS, StepType.FROM_HILLS -> stringResource(R.string.desc_easy, distance, range)
        StepType.JOG -> stringResource(R.string.desc_jog, distance)
        StepType.REST -> stringResource(R.string.desc_rest, step.rest)
        StepType.UPHILL -> stringResource(R.string.desc_uphill, distance)
        StepType.DOWNHILL -> stringResource(R.string.desc_downhill, distance)
        StepType.FAST, StepType.THRESHOLD, StepType.HALF, StepType.STEADY, StepType.RACE ->
            stringResource(R.string.desc_at, distance, clock(step.pace))
    }
}

@Composable
fun Description(workout: Workout) {
    val text = description(workout)
    val clipboard = LocalClipboardManager.current
    var copied by remember(text) { mutableStateOf(false) }

    SectionTitle(stringResource(R.string.description))
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Line.Raised).padding(14.dp)) {
        SelectionContainer { Text(text) }
        TextButton(onClick = { clipboard.setText(AnnotatedString(text)); copied = true }, Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Text(stringResource(if (copied) R.string.copied else R.string.copy))
        }
    }
}
