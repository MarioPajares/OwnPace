package com.ownpace.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.ownpace.app.R
import com.ownpace.app.data.RunLog
import java.time.LocalDate

private data class Tab(val route: String, val label: Int, val icon: Int)

private val tabs = listOf(
    Tab("today", R.string.tab_today, R.drawable.ic_today),
    Tab("plan", R.string.tab_plan, R.drawable.ic_plan),
    Tab("progress", R.string.tab_progress, R.drawable.ic_progress),
)

@Composable
fun App(viewModel: AppViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshToday()
        viewModel.importRuns(asked = false)
    }

    val nav = rememberNavController()
    val route = nav.currentBackStackEntryAsState().value?.destination?.route

    val snackbar = remember { SnackbarHostState() }
    val sync = viewModel.sync
    val message = when (sync) {
        null, SendState.Idle -> null
        SendState.Sending -> stringResource(R.string.coros_updating)
        is SendState.Sent -> stringResource(R.string.coros_updated)
        SendState.NoKey -> stringResource(R.string.coros_not_connected)
        SendState.BadKey -> stringResource(R.string.coros_failed, stringResource(R.string.bad_key))
        SendState.Offline -> stringResource(R.string.coros_failed, stringResource(R.string.offline))
        is SendState.Error -> stringResource(R.string.coros_failed, stringResource(R.string.send_error, sync.detail))
    }
    LaunchedEffect(sync) {
        if (message == null) return@LaunchedEffect
        val duration = if (sync == SendState.Sending) SnackbarDuration.Indefinite else SnackbarDuration.Long
        snackbar.showSnackbar(message, duration = duration)
        viewModel.syncShown()
    }

    viewModel.keyNeeded?.let {
        KeyDialog(rejected = it == SendState.BadKey, onDismiss = viewModel::keyAsked, onSave = viewModel::sendToWatch)
    }

    val import = viewModel.import
    val importMessage = when (import) {
        null -> null
        ImportState.Loading -> stringResource(R.string.importing)
        is ImportState.Done ->
            if (import.count == 0) stringResource(R.string.import_none) else stringResource(R.string.imported, import.count)
        is ImportState.Failed -> when (val reason = import.reason) {
            SendState.NoKey -> stringResource(R.string.import_no_key)
            SendState.BadKey -> stringResource(R.string.bad_key)
            SendState.Offline -> stringResource(R.string.offline)
            is SendState.Error -> stringResource(R.string.send_error, reason.detail)
            else -> null
        }
    }
    LaunchedEffect(import) {
        if (importMessage == null) return@LaunchedEffect
        val duration = if (import == ImportState.Loading) SnackbarDuration.Indefinite else SnackbarDuration.Long
        snackbar.showSnackbar(importMessage, duration = duration)
        viewModel.importShown()
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (tabs.any { it.route == route }) {
                Column(Modifier.background(Line.Bg).navigationBarsPadding()) {
                    Rule()
                    Row(Modifier.fillMaxWidth().selectableGroup()) {
                        tabs.forEach { tab ->
                            val chosen = route == tab.route
                            val color = if (chosen) Line.Text else Line.Muted
                            Column(
                                Modifier.weight(1f).selectable(selected = chosen, role = Role.Tab) {
                                    nav.navigate(tab.route) {
                                        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }.heightIn(min = 64.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                // The open tab is marked with a bar on top, not only by its colour.
                                Box(Modifier.fillMaxWidth().height(4.dp).background(if (chosen) Line.Now else Line.Bg))
                                Icon(painterResource(tab.icon), contentDescription = null, Modifier.padding(top = 8.dp), tint = color)
                                Text(stringResource(tab.label), color = color, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()) {
            val ui = state
            if (ui == null) {
                CircularProgressIndicator(Modifier.align(Alignment.Center))
                return@Box
            }
            val open = { id: String -> nav.navigate("workout/$id") }
            NavHost(nav, startDestination = "today") {
                composable("today") {
                    TodayScreen(ui, open, onActivity = { nav.navigate("activity/$it") }, onNewPlan = { nav.navigate("new") })
                }
                composable("plan") {
                    PlanScreen(
                        ui, open, onActivity = { nav.navigate("activity/$it") }, onSave = viewModel::move,
                        onEdit = { nav.navigate("edit/$it") }, onPlanChange = viewModel::savePlan,
                    )
                }
                composable("edit/{date}") { entry ->
                    val date = entry.arguments?.getString("date")?.let(LocalDate::parse) ?: return@composable
                    EditWorkoutScreen(
                        ui.data.plan, date,
                        onBack = { nav.popBackStack() },
                        onSave = { viewModel.savePlan(it); nav.popBackStack() },
                        // The detail of a deleted workout no longer exists: go back to the plan.
                        onDelete = { viewModel.savePlan(it); nav.popBackStack("plan", false) || nav.popBackStack() },
                    )
                }
                composable("new") {
                    NewPlanScreen(
                        ui.today, replaces = !ui.data.plan.isEmpty,
                        onBack = { nav.popBackStack() },
                        onCreate = { viewModel.savePlan(it); nav.popBackStack() },
                    )
                }
                composable("modify") {
                    NewPlanScreen(
                        ui.today, replaces = false,
                        onBack = { nav.popBackStack() },
                        onCreate = { viewModel.savePlan(it); nav.popBackStack() },
                        editing = ui.data.plan, done = ui.data.logs.keys,
                    )
                }
                composable("settings") {
                    SettingsScreen(
                        ui,
                        onBack = { nav.popBackStack() },
                        onNewPlan = { nav.navigate("new") },
                        onModifyPlan = { nav.navigate("modify") },
                        onCancelPlan = viewModel::cancelPlan,
                        onSend = { viewModel.sendToWatch() },
                        hasKey = viewModel.hasKey.collectAsStateWithLifecycle().value,
                        onImport = { viewModel.importRuns(asked = true) },
                    )
                }
                composable("progress") {
                    ProgressScreen(ui, open, onActivity = { nav.navigate("activity/$it") })
                }
                composable("activity/{id}") { entry ->
                    val log = ui.data.logs[entry.arguments?.getString("id")] ?: return@composable
                    val workout = ui.data.plan.workouts.firstOrNull { it.id == log.workoutId }
                    ActivityScreen(
                        log, workout?.let { title(it) } ?: stringResource(R.string.free_run),
                        onBack = { nav.popBackStack() },
                        onDelete = { nav.popBackStack(); viewModel.delete(log.workoutId) },
                    )
                }
                composable("workout/{id}") { entry ->
                    val id = entry.arguments?.getString("id")
                    val workout = ui.data.plan.workouts.firstOrNull { it.id == id } ?: return@composable
                    DetailScreen(
                        ui, workout,
                        onBack = { nav.popBackStack() },
                        onLog = { nav.navigate("log/${workout.id}") },
                        onMove = { viewModel.move(workout.id, it) },
                        onActivity = { nav.navigate("activity/${workout.id}") },
                        onEdit = { nav.navigate("edit/${workout.date}") },
                    )
                }
                composable("log/{id}") { entry ->
                    val id = entry.arguments?.getString("id")
                    val workout = ui.data.plan.workouts.firstOrNull { it.id == id } ?: return@composable
                    LogScreen(
                        workout, ui.data.logs[workout.id],
                        onBack = { nav.popBackStack() },
                        onSave = { viewModel.save(it); nav.popBackStack() },
                        onDelete = { viewModel.delete(workout.id); nav.popBackStack() },
                    )
                }
            }
            if (tabs.any { it.route == route }) {
                IconButton(
                    onClick = { nav.navigate("settings") },
                    modifier = Modifier.align(Alignment.TopEnd).padding(top = 14.dp, end = 8.dp),
                ) {
                    Icon(painterResource(R.drawable.ic_settings), stringResource(R.string.settings))
                }
            }
        }
    }
}
