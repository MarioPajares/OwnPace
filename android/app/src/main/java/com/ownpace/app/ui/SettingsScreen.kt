package com.ownpace.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ownpace.app.R
import com.ownpace.app.domain.Kind

/** The plan and the watch, each in its own group. */
@Composable
fun SettingsScreen(
    state: UiState,
    onBack: () -> Unit,
    onNewPlan: () -> Unit,
    onModifyPlan: () -> Unit,
    onCancelPlan: () -> Unit,
    onSend: () -> Unit,
    onImport: () -> Unit,
    viewModel: CorosViewModel = viewModel(),
) {
    val (data, today) = state
    val plan = data.plan
    val race = plan.workouts.lastOrNull { it.kind == Kind.RACE }
    val hasKey by viewModel.hasKey.collectAsStateWithLifecycle()
    var confirming by remember { mutableStateOf(false) }

    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(stringResource(R.string.cancel_plan)) },
            text = { Text(stringResource(R.string.cancel_plan_confirm)) },
            confirmButton = {
                TextButton(onClick = { confirming = false; onCancelPlan() }) {
                    Text(stringResource(R.string.cancel_plan), color = Line.Error)
                }
            },
            dismissButton = { TextButton(onClick = { confirming = false }) { Text(stringResource(R.string.keep_plan)) } },
        )
    }

    Screen {
        BackRow(stringResource(R.string.back), onBack)
        Text(stringResource(R.string.settings), Modifier.padding(bottom = 8.dp), style = MaterialTheme.typography.headlineLarge)

        SectionTitle(stringResource(R.string.settings_plan), top = 20.dp)
        Group {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                if (plan.isEmpty) {
                    Muted(stringResource(R.string.no_active_plan))
                } else {
                    Text(
                        plan.name.ifBlank { stringResource(R.string.soon_title) },
                        style = MaterialTheme.typography.titleMedium,
                    )
                    race?.let { Muted(it.date.long()) }
                }
            }
            HorizontalDivider(color = Line.Divider)
            // Only a plan with a race still ahead can be changed.
            if (race != null && race.date > today) {
                SettingsRow(stringResource(R.string.modify_plan), onModifyPlan)
                HorizontalDivider(color = Line.Divider)
            }
            SettingsRow(stringResource(R.string.new_plan), onNewPlan)
            if (!plan.isEmpty) {
                HorizontalDivider(color = Line.Divider)
                SettingsRow(stringResource(R.string.cancel_plan), { confirming = true }, color = Line.Error)
            }
        }

        SectionTitle(stringResource(R.string.settings_watch), top = 20.dp)
        Group {
            SettingsRow(
                stringResource(R.string.send_coros), onSend,
                detail = if (hasKey) {
                    stringResource(R.string.pending_count, workoutsToSend(data, today).size)
                } else {
                    stringResource(R.string.not_connected)
                },
            )
            HorizontalDivider(color = Line.Divider)
            SettingsRow(stringResource(R.string.import_runs), onImport)
        }
    }
}

@Composable
private fun Group(content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Line.Raised), content = content)

@Composable
private fun SettingsRow(label: String, onClick: () -> Unit, detail: String? = null, color: Color = Line.Text) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(label, Modifier.weight(1f), color = color, style = MaterialTheme.typography.bodyLarge)
        detail?.let { Muted(it) }
        Icon(painterResource(R.drawable.ic_next), contentDescription = null, tint = Line.Rail)
    }
}
