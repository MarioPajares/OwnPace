package com.ownpace.app.ui

import android.app.Activity
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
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

private val SECTION_GAP = 14.dp
private val ROW = 48.dp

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

    val context = LocalContext.current

    Screen(actions = {
        if (!plan.isEmpty) {
            TextButton(onClick = { confirming = true }, Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.cancel_plan), color = Line.Error)
            }
        }
    }) {
        BackRow(onBack)
        Title(stringResource(R.string.settings))

        Heading(stringResource(R.string.settings_plan), top = 4.dp)
        Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
            if (plan.isEmpty) {
                Muted(stringResource(R.string.no_active_plan))
            } else {
                Text(plan.name.ifBlank { stringResource(R.string.soon_title) }, style = MaterialTheme.typography.titleLarge)
                race?.let {
                    Muted("${it.date.long()} · " + pluralStringResource(R.plurals.plan_weeks, plan.weeks, plan.weeks))
                }
            }
        }
        Rule()
        // Only a plan with a race still ahead can be changed.
        if (race != null && race.date > today) LinkRow(stringResource(R.string.modify_plan), onModifyPlan, height = ROW)
        LinkRow(stringResource(R.string.new_plan), onNewPlan, height = ROW)

        Heading(stringResource(R.string.settings_watch), top = SECTION_GAP)
        LinkRow(
            stringResource(R.string.send_coros), onSend,
            detail = if (hasKey) {
                stringResource(R.string.pending_count, workoutsToSend(data, today).size)
            } else {
                stringResource(R.string.not_connected)
            },
            height = ROW,
        )
        LinkRow(stringResource(R.string.import_runs), onImport, height = ROW)

        Heading(stringResource(R.string.language), top = SECTION_GAP)
        Box(Modifier.padding(top = 8.dp)) {
            val auto = stringResource(R.string.language_auto)
            // Each language is named in itself, so it can be found from the other one.
            val names = mapOf(AppLanguage.AUTO to auto, AppLanguage.SPANISH to "Español", AppLanguage.ENGLISH to "English")
            Choice(AppLanguage.entries, LanguageStore.chosen, { names.getValue(it) }, { names.getValue(it) }, {
                if (it != LanguageStore.chosen) {
                    LanguageStore.choose(context, it)
                    (context as? Activity)?.recreate()
                }
            })
        }

        Heading(stringResource(R.string.appearance), top = SECTION_GAP)
        Box(Modifier.padding(top = 8.dp)) {
            val names = Appearance.entries.associateWith {
                stringResource(
                    when (it) {
                        Appearance.AUTO -> R.string.appearance_auto
                        Appearance.LIGHT -> R.string.appearance_light
                        Appearance.DARK -> R.string.appearance_dark
                    },
                )
            }
            Choice(Appearance.entries, AppearanceStore.chosen, { names.getValue(it) }, { names.getValue(it) }, {
                AppearanceStore.choose(context, it)
            })
        }
    }
}
