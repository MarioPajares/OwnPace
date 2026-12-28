package com.ownpace.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ownpace.app.R
import com.ownpace.app.data.RunLog
import com.ownpace.app.domain.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

fun Long.toLocalDate(): LocalDate = Instant.ofEpochSecond(this).atZone(ZoneId.systemDefault()).toLocalDate()

/** An imported run: totals and laps. */
@Composable
fun ActivityScreen(log: RunLog, name: String, onBack: () -> Unit, onDelete: () -> Unit) {
    var deleting by rememberSaveable { mutableStateOf(false) }
    val laps = remember(log.laps) { Fit.decodeLaps(log.laps.orEmpty()) }
    val average = paceOf(log.meters, log.seconds)

    Screen {
        BackRow(log.startedAt?.toLocalDate()?.long().orEmpty(), onBack)
        Text(name, style = MaterialTheme.typography.headlineLarge)
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), Arrangement.SpaceBetween) {
            Stat(km(log.meters), "km")
            Stat(clock(log.seconds), stringResource(R.string.time))
            Stat(clock(average), "/km")
        }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), Arrangement.spacedBy(32.dp)) {
            log.avgHeartRate?.let { Stat("$it", stringResource(R.string.avg_hr)) }
            log.maxHeartRate?.let { Stat("$it", stringResource(R.string.max_hr)) }
            log.ascent?.let { Stat("$it m", stringResource(R.string.ascent)) }
        }

        if (laps.isNotEmpty()) {
            SectionTitle(stringResource(R.string.laps))
            LapRow("#", "km", stringResource(R.string.time), "/km", stringResource(R.string.hr_short), header = true)
            laps.forEachIndexed { index, lap ->
                val pace = if (lap.meters > 0) paceOf(lap.meters, lap.seconds) else 0
                // Fast lap: clearly quicker than the average pace.
                val fast = lap.meters >= 200 && pace < average * 0.9
                HorizontalDivider(color = Line.Divider)
                LapRow(
                    "${index + 1}", km2(lap.meters), clock(lap.seconds),
                    if (lap.meters >= 50) clock(pace) else "–", lap.heartRate?.toString() ?: "–",
                    fast = fast,
                )
            }
        }

        TextButton(onClick = { deleting = true }, colors = ButtonDefaults.textButtonColors(contentColor = Line.Error)) {
            Text(stringResource(R.string.delete_activity))
        }
    }

    if (deleting) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text(stringResource(R.string.delete_activity)) },
            text = { Text(stringResource(R.string.delete_activity_confirm)) },
            confirmButton = {
                TextButton(onClick = { deleting = false; onDelete() }) { Text(stringResource(R.string.delete), color = Line.Error) }
            },
            dismissButton = { TextButton(onClick = { deleting = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun LapRow(n: String, distance: String, time: String, pace: String, heart: String, header: Boolean = false, fast: Boolean = false) {
    val color = when {
        header -> Line.Muted
        fast -> Line.Now
        else -> Line.Text
    }
    val style = if (fast) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge
    Row(Modifier.fillMaxWidth().heightIn(min = 36.dp).padding(vertical = 6.dp)) {
        Text(n, Modifier.weight(0.6f), color = color, style = style)
        listOf(distance, time, pace, heart).forEach {
            Text(it, Modifier.weight(1f), color = color, style = style, textAlign = TextAlign.End)
        }
    }
}
