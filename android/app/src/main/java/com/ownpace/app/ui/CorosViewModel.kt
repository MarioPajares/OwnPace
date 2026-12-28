package com.ownpace.app.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ownpace.app.data.ApiKeyStore
import com.ownpace.app.data.PlannedEvent
import java.io.IOException
import java.security.GeneralSecurityException
import java.time.LocalDate
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class CorosViewModel(app: Application) : AndroidViewModel(app) {
    private val keys = ApiKeyStore(app)

    /** The key comes from the file: nothing to type or forget. */
    val keyFromFile = keys.fileKey != null

    /** We only need to know whether there is a key: the screen never shows it again. */
    val hasKey = keys.key.map { it != null }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    var state by mutableStateOf<SendState>(SendState.Idle)
        private set

    fun forget() {
        viewModelScope.launch { keys.clear(); state = SendState.Idle }
    }

    fun send(newKey: String, events: List<PlannedEvent>, window: ClosedRange<LocalDate>, keep: Set<String>) {
        if (state == SendState.Sending) return
        state = SendState.Sending
        viewModelScope.launch {
            state = try {
                if (newKey.isNotBlank()) keys.save(newKey.trim())
                val key = keys.key.first()
                if (key == null) SendState.BadKey else upload(key, events, window, keep)
            } catch (e: IOException) {
                SendState.Error("Keystore")
            } catch (e: GeneralSecurityException) {
                SendState.Error("Keystore")
            }
        }
    }
}
