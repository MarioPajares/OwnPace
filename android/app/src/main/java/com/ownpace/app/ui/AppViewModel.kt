package com.ownpace.app.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ownpace.app.OwnPaceApp
import com.ownpace.app.data.ApiKeyStore
import com.ownpace.app.data.HttpException
import com.ownpace.app.data.Importer
import com.ownpace.app.data.PlanData
import com.ownpace.app.data.RunLog
import com.ownpace.app.domain.Plan
import java.io.IOException
import java.security.GeneralSecurityException
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONException

data class UiState(val data: PlanData, val today: LocalDate)

sealed interface ImportState {
    data object Loading : ImportState
    data class Done(val count: Int) : ImportState
    data class Failed(val reason: SendState) : ImportState
}

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val repository = (app as OwnPaceApp).repository
    private val keys = ApiKeyStore(app)
    private val today = MutableStateFlow(LocalDate.now())

    val state = combine(repository.data, today, ::UiState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** The app may stay open across midnight. */
    fun refreshToday() { today.value = LocalDate.now() }

    fun save(log: RunLog) { viewModelScope.launch { repository.save(log) } }
    fun delete(workoutId: String) { viewModelScope.launch { repository.deleteLog(workoutId) } }
    fun move(workoutId: String, date: LocalDate) = move(mapOf(workoutId to date))

    /** Saves a new or edited plan and brings the watch up to date. */
    fun savePlan(plan: Plan) {
        viewModelScope.launch {
            repository.savePlan(plan)
            updateCoros()
        }
    }

    /** Also removes the pending workouts from the watch. */
    fun cancelPlan() {
        viewModelScope.launch {
            repository.cancelPlan()
            updateCoros()
        }
    }

    /** Progress of the COROS update after a change; null when there is nothing to report. */
    var sync by mutableStateOf<SendState?>(null)
        private set
    private val syncing = Mutex()

    fun syncShown() { sync = null }

    /** Whether there is a key to send with. */
    val hasKey = keys.key.map { it != null }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /** Set when the user asked to send and a key is needed: it was never given or was rejected. */
    var keyNeeded by mutableStateOf<SendState?>(null)
        private set

    fun keyAsked() { keyNeeded = null }

    /** Sends the pending workouts, asking for the key if that is what stops it. [newKey] is saved first. */
    fun sendToWatch(newKey: String? = null) {
        keyNeeded = null
        viewModelScope.launch {
            try {
                if (newKey != null) keys.save(newKey.trim())
            } catch (e: IOException) {
                sync = SendState.Error("Keystore")
                return@launch
            } catch (e: GeneralSecurityException) {
                sync = SendState.Error("Keystore")
                return@launch
            }
            updateCoros()
            val result = sync
            if (result == SendState.NoKey || result == SendState.BadKey) {
                keyNeeded = result
                sync = null
            }
        }
    }

    fun move(moves: Map<String, LocalDate>) {
        viewModelScope.launch {
            repository.move(moves)
            updateCoros()
        }
    }

    /** Result of importing runs; null when there is nothing to report. */
    var import by mutableStateOf<ImportState?>(null)
        private set
    private val importing = Mutex()
    private val importer = Importer(app, repository)

    fun importShown() { import = null }

    /** [asked]: the user requested it, so they are also told when there is nothing or it fails. */
    fun importRuns(asked: Boolean) {
        viewModelScope.launch {
            if (!importing.tryLock()) return@launch
            try {
                if (asked) import = ImportState.Loading
                val result = fetch()
                if (asked || result is ImportState.Done && result.count > 0) import = result
            } finally {
                importing.unlock()
            }
        }
    }

    private suspend fun fetch(): ImportState = try {
        val key = keys.key.first()
        if (key == null) ImportState.Failed(SendState.NoKey)
        else ImportState.Done(importer.import(key, LocalDate.now()))
    } catch (e: HttpException) {
        ImportState.Failed(if (e.code == 401 || e.code == 403) SendState.BadKey else SendState.Error("HTTP ${e.code}"))
    } catch (e: IOException) {
        ImportState.Failed(SendState.Offline)
    } catch (e: JSONException) {
        ImportState.Failed(SendState.Error("JSON"))
    } catch (e: GeneralSecurityException) {
        ImportState.Failed(SendState.Error("Keystore"))
    }

    /** One at a time, reading the plan inside: the last upload always carries the latest changes. */
    private suspend fun updateCoros() = syncing.withLock {
        sync = try {
            val key = keys.key.first()
            if (key == null) {
                SendState.NoKey
            } else {
                sync = SendState.Sending
                val data = repository.data.first()
                val day = today.value
                val events = plannedEvents(workoutsToSend(data, day), LanguageStore.localized(getApplication<Application>()).resources)
                upload(key, events, syncWindow(day), data.logs.keys)
            }
        } catch (e: IOException) {
            SendState.Error("Keystore")
        } catch (e: GeneralSecurityException) {
            SendState.Error("Keystore")
        }
    }
}
