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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.b3dgs.surftracking.R
import com.b3dgs.surftracking.data.LibraryRepository
import com.b3dgs.surftracking.data.Session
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

/** The application: years, then a session, then its pictures and videos. */
@Composable
fun SurfTrackingApp(viewModel: LibraryViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val navigation = rememberNavController()
    val context = LocalContext.current
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) viewModel.selectFolder(uri)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.sync() }

    NavHost(navigation, startDestination = HomeRoute) {
        composable<HomeRoute> {
            HomeScreen(
                state = state,
                onChooseFolder = { folderPicker.launch(null) },
                onRefresh = viewModel::refresh,
                onSessionClick = { navigation.navigate(SessionRoute(it.id)) },
            )
        }
        composable<SessionRoute> { entry ->
            val route = entry.toRoute<SessionRoute>()
            WithSession(state, route.session, onMissing = navigation::popBackStack) { session ->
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
                    onBack = navigation::popBackStack,
                    onShowMap = {
                        if (canLocate) {
                            showMap(context, location, title)
                        } else {
                            locationAccess.launch(LibraryRepository.locationPermissions.toTypedArray())
                        }
                    },
                    onMediaClick = { navigation.navigate(ViewerRoute(session.id, it)) },
                )
            }
        }
        composable<ViewerRoute> { entry ->
            val route = entry.toRoute<ViewerRoute>()
            WithSession(state, route.session, onMissing = navigation::popBackStack) { session ->
                if (session.media.isEmpty()) {
                    LaunchedEffect(Unit) { navigation.popBackStack() }
                } else {
                    MediaViewerScreen(session.media, route.index, onBack = navigation::popBackStack)
                }
            }
        }
    }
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
        library != null || !state.hasFolder -> LaunchedEffect(Unit) { onMissing() }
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
