package com.ownpace.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ownpace.app.R
import com.ownpace.app.domain.*

@Composable
fun CorosScreen(state: UiState, onBack: () -> Unit, viewModel: CorosViewModel = viewModel()) {
    val (data, today) = state
    val window = syncWindow(today)
    val pending = workoutsToSend(data, today)
    val events = plannedEvents(pending, LocalContext.current.resources)
    val hasKey by viewModel.hasKey.collectAsStateWithLifecycle()
    // No rememberSaveable: the key must not end up in the activity's saved state.
    var key by remember { mutableStateOf("") }
    val status = viewModel.state

    Screen(actions = {
        PrimaryButton(stringResource(if (status == SendState.Sending) R.string.sending else R.string.send)) {
            if (hasKey || key.isNotBlank()) {
                viewModel.send(key, events, window, data.logs.keys)
                key = ""
            }
        }
    }) {
        BackRow(stringResource(R.string.back), onBack)
        Text(stringResource(R.string.send_coros), style = MaterialTheme.typography.headlineLarge)
        // Only needed to connect for the first time.
        if (!hasKey) Muted(stringResource(R.string.coros_help))

        val message = when (status) {
            SendState.Idle, SendState.Sending, SendState.NoKey -> null
            is SendState.Sent -> stringResource(R.string.sent, status.count) to Line.Ok
            SendState.BadKey -> stringResource(R.string.bad_key) to Line.Error
            SendState.Offline -> stringResource(R.string.offline) to Line.Error
            is SendState.Error -> stringResource(R.string.send_error, status.detail) to Line.Error
        }
        message?.let { (text, color) -> Text(text, Modifier.padding(top = 12.dp), color = color) }

        if (!viewModel.keyFromFile) {
            OutlinedTextField(
                key, { key = it },
                Modifier.fillMaxWidth().padding(top = 12.dp),
                label = { Text(stringResource(if (hasKey) R.string.key_saved else R.string.key_label)) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                shape = RoundedCornerShape(12.dp),
            )
            if (hasKey) {
                TextButton(onClick = viewModel::forget) { Text(stringResource(R.string.forget_key)) }
            }
        }

        SectionTitle(stringResource(R.string.to_send, pending.size))
        pending.forEach {
            Text("${it.date.format("EEE d MMM")}: ${title(it)}", Modifier.padding(vertical = 4.dp))
        }
    }
}
