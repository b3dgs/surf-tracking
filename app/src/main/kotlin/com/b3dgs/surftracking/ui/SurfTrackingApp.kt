/*
 * Copyright (C) 2018-2026 Byron 3D Games Studio (www.b3dgs.com) Pierre-Alexandre (contact@b3dgs.com)
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */
package com.b3dgs.surftracking.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.b3dgs.surftracking.R
import com.b3dgs.surftracking.data.LibraryRepository
import com.b3dgs.surftracking.data.Session
import com.b3dgs.surftracking.ui.edit.SessionEditorScreen
import com.b3dgs.surftracking.ui.home.HomeScreen
import com.b3dgs.surftracking.ui.session.SessionScreen
import com.b3dgs.surftracking.ui.viewer.MediaViewerScreen
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
private object HomeRoute

@Serializable
private data class SessionRoute(val session: String)

@Serializable
private data class ViewerRoute(val session: String, val index: Int)

/** @property session the session to change, `null` to create one. */
@Serializable
private data class EditRoute(val session: String? = null)

/** The application: years, then a session, then its pictures and videos; sessions can be added and changed. */
@Composable
fun SurfTrackingApp(viewModel: LibraryViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val navigation = rememberNavController()
    val context = LocalContext.current
    var askingAccess by rememberSaveable { mutableStateOf(false) }
    // What waits for the access to be given: the session to change, or an empty text for a new session.
    var waitingEdit by rememberSaveable { mutableStateOf<String?>(null) }
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        val waiting = waitingEdit
        waitingEdit = null
        if (uri != null && viewModel.selectFolder(uri) && waiting != null && viewModel.canEdit) {
            navigation.navigate(EditRoute(waiting.ifEmpty { null }))
        }
    }
    // Changing sessions needs more access to the folder than what was asked before sessions could be changed.
    val edit: (Session?) -> Unit = { session ->
        if (viewModel.canEdit) {
            navigation.navigate(EditRoute(session?.id))
        } else {
            waitingEdit = session?.id.orEmpty()
            askingAccess = true
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.sync() }

    NavHost(navigation, startDestination = HomeRoute) {
        composable<HomeRoute> {
            HomeScreen(
                state = state,
                onChooseFolder = { folderPicker.launch(null) },
                onRefresh = viewModel::refresh,
                onSessionClick = { navigation.navigate(SessionRoute(it.id)) },
                onAddSession = { edit(null) },
            )
        }
        composable<SessionRoute> { entry ->
            val route = entry.toRoute<SessionRoute>()
            val back = { navigation.back(entry) }
            WithSession(state, route.session, onMissing = back) { session ->
                val title = formatFullDate(session.date)
                var canLocate by remember { mutableStateOf(viewModel.canReadLocations) }
                val location by produceState<Pair<Double, Double>?>(null, session.id, canLocate) {
                    value = if (canLocate) viewModel.location(session) else null
                }
                val scope = rememberCoroutineScope()
                val locationAccess = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestMultiplePermissions(),
                ) {
                    canLocate = viewModel.canReadLocations
                    if (canLocate) {
                        scope.launch { showMap(context, viewModel.location(session), title) }
                    } else {
                        Toast.makeText(context, R.string.location_denied, Toast.LENGTH_LONG).show()
                    }
                }
                SessionScreen(
                    session = session,
                    // As long as positions can not be read, any picture may hold one.
                    hasLocation = if (canLocate) location != null else session.media.any { !it.video },
                    onBack = back,
                    onShowMap = {
                        if (canLocate) {
                            showMap(context, location, title)
                        } else {
                            locationAccess.launch(LibraryRepository.locationPermissions.toTypedArray())
                        }
                    },
                    onEdit = { edit(session) },
                    onMediaClick = { navigation.navigate(ViewerRoute(session.id, it)) },
                )
            }
        }
        composable<ViewerRoute> { entry ->
            val route = entry.toRoute<ViewerRoute>()
            val back = { navigation.back(entry) }
            WithSession(state, route.session, onMissing = back) { session ->
                if (session.media.isEmpty()) {
                    LaunchedEffect(Unit) { back() }
                } else {
                    MediaViewerScreen(session.media, route.index, onBack = back)
                }
            }
        }
        composable<EditRoute> { entry ->
            val route = entry.toRoute<EditRoute>()
            val back = { navigation.back(entry) }
            val scope = rememberCoroutineScope()
            var saving by remember { mutableStateOf(false) }
            val editor: @Composable (Session?) -> Unit = { session ->
                SessionEditorScreen(
                    session = session,
                    saving = saving,
                    onClose = back,
                    onSave = { date, stats ->
                        scope.launch {
                            saving = true
                            val error = viewModel.save(date, session?.index, stats)
                            saving = false
                            if (error == null) {
                                back()
                            } else {
                                Toast.makeText(context, error.message, Toast.LENGTH_LONG).show()
                            }
                        }
                    },
                    onDelete = {
                        scope.launch {
                            saving = true
                            val error = session?.let { viewModel.delete(it) }
                            saving = false
                            when {
                                error != null -> Toast.makeText(context, error.message, Toast.LENGTH_LONG).show()
                                // A session without pictures is gone with its stats: its screens leave by themselves.
                                session != null && viewModel.state.value.library?.session(session.id) != null -> back()
                            }
                        }
                    },
                )
            }
            if (route.session == null) editor(null) else WithSession(state, route.session, onMissing = back, editor)
        }
    }

    if (askingAccess) {
        val refuse = {
            askingAccess = false
            waitingEdit = null
        }
        AlertDialog(
            onDismissRequest = refuse,
            title = { Text(stringResource(R.string.edit_access_title)) },
            text = { Text(stringResource(R.string.edit_access_text)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        askingAccess = false
                        folderPicker.launch(viewModel.folder)
                    },
                ) {
                    Text(stringResource(R.string.choose_folder))
                }
            },
            dismissButton = {
                TextButton(onClick = refuse) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

private val EditError.message: Int
    get() = when (this) {
        EditError.CHANGED -> R.string.edit_changed
        EditError.FAILED -> R.string.edit_failed
    }

/** Leave a screen, unless it is already being left: going back twice would leave the screen behind it too. */
private fun NavController.back(from: NavBackStackEntry) {
    if (from.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) popBackStack()
}

/** Show a session once the sessions are known, or leave if it is no longer there. */
@Composable
private fun WithSession(
    state: LibraryUiState,
    id: String,
    onMissing: () -> Unit,
    content: @Composable (Session) -> Unit,
) {
    val library = state.library
    val session = library?.session(id)
    when {
        session != null -> content(session)
        library != null || !state.hasFolder -> {
            // Only once the screen is the one shown: it may still be arriving, or already leaving.
            val owner = LocalLifecycleOwner.current
            LaunchedEffect(owner) { owner.repeatOnLifecycle(Lifecycle.State.RESUMED) { onMissing() } }
        }
    }
}

private fun showMap(context: Context, location: Pair<Double, Double>?, label: String) {
    if (location == null) {
        Toast.makeText(context, R.string.no_location, Toast.LENGTH_SHORT).show()
        return
    }
    val (latitude, longitude) = location
    val uri = "geo:$latitude,$longitude?q=$latitude,$longitude(${Uri.encode(label)})".toUri()
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, uri))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, R.string.no_map_application, Toast.LENGTH_SHORT).show()
    }
}
