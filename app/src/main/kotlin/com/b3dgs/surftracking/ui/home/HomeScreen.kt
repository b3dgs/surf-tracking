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
package com.b3dgs.surftracking.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Surfing
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.b3dgs.surftracking.R
import com.b3dgs.surftracking.data.Library
import com.b3dgs.surftracking.data.Session
import com.b3dgs.surftracking.ui.LibraryError
import com.b3dgs.surftracking.ui.LibraryUiState
import kotlinx.coroutines.launch

/** Entry screen: the sessions of each year, behind one tab per year, and a button to add a session. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: LibraryUiState,
    onChooseFolder: () -> Unit,
    onRefresh: () -> Unit,
    onSessionClick: (Session) -> Unit,
    onAddSession: () -> Unit,
) {
    val canAdd = state.hasFolder && state.library != null
    Scaffold(
        floatingActionButton = {
            if (canAdd) {
                FloatingActionButton(onClick = onAddSession) {
                    Icon(Icons.Rounded.Add, stringResource(R.string.new_session))
                }
            }
        },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    if (state.hasFolder) {
                        IconButton(onClick = onRefresh, enabled = !state.refreshing) {
                            Icon(Icons.Rounded.Refresh, stringResource(R.string.refresh))
                        }
                        MoreOptions(onChooseFolder)
                    }
                },
            )
        },
    ) { padding ->
        val direction = LocalLayoutDirection.current
        val library = state.library
        Column(
            Modifier
                .fillMaxSize()
                .padding(
                    start = padding.calculateStartPadding(direction),
                    top = padding.calculateTopPadding(),
                    end = padding.calculateEndPadding(direction),
                ),
        ) {
            val bottom = padding.calculateBottomPadding()
            when {
                !state.hasFolder -> Message(
                    icon = Icons.Rounded.Surfing,
                    title = stringResource(R.string.welcome_title),
                    text = stringResource(R.string.welcome_text),
                    bottomPadding = bottom,
                    onChooseFolder = onChooseFolder,
                )

                library == null || library.isEmpty -> when {
                    state.refreshing -> Loading(bottom)
                    state.error != null -> Message(
                        icon = Icons.Rounded.ErrorOutline,
                        title = stringResource(state.error.message),
                        text = stringResource(R.string.empty_text),
                        bottomPadding = bottom,
                        onChooseFolder = onChooseFolder,
                    )

                    else -> Message(
                        icon = Icons.Rounded.FolderOpen,
                        title = stringResource(R.string.empty_title),
                        text = stringResource(R.string.empty_text),
                        bottomPadding = bottom,
                        onChooseFolder = onChooseFolder,
                    )
                }

                else -> {
                    if (state.error != null) ErrorBanner(stringResource(state.error.message))
                    Years(library, state.refreshing, bottom + FAB_SPACE, onSessionClick)
                }
            }
        }
    }
}

/** Room left under the sessions, so that the last ones can be scrolled clear of the button adding a session. */
private val FAB_SPACE = 72.dp

private val LibraryError.message: Int
    get() = when (this) {
        LibraryError.FOLDER -> R.string.error_folder
        LibraryError.FILE -> R.string.error_file
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Years(library: Library, refreshing: Boolean, bottomPadding: Dp, onSessionClick: (Session) -> Unit) {
    val years = library.years
    val pager = rememberPagerState { years.size }
    val scope = rememberCoroutineScope()
    val selected = pager.currentPage.coerceIn(0, years.lastIndex)

    PrimaryScrollableTabRow(selectedTabIndex = selected, edgePadding = 12.dp) {
        years.forEachIndexed { index, year ->
            Tab(
                selected = index == selected,
                onClick = { scope.launch { pager.animateScrollToPage(index) } },
                text = { Text(year.year.toString()) },
            )
        }
    }
    Box(Modifier.fillMaxWidth().height(4.dp)) {
        if (refreshing) LinearProgressIndicator(Modifier.fillMaxWidth())
    }
    HorizontalPager(
        state = pager,
        key = { years[it].year },
        modifier = Modifier.fillMaxSize(),
    ) { page ->
        YearPage(years[page], bottomPadding, onSessionClick)
    }
}

@Composable
private fun MoreOptions(onChooseFolder: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(Icons.Rounded.MoreVert, stringResource(R.string.more_options))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.change_folder)) },
                leadingIcon = { Icon(Icons.Rounded.FolderOpen, null) },
                onClick = {
                    expanded = false
                    onChooseFolder()
                },
            )
        }
    }
}

@Composable
private fun ErrorBanner(message: String) {
    Surface(color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.ErrorOutline, null, Modifier.size(20.dp))
            Text(message, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun Loading(bottomPadding: Dp) {
    Column(
        Modifier.fillMaxSize().padding(bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator()
        Text(stringResource(R.string.loading), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Message(
    icon: ImageVector,
    title: String,
    text: String,
    bottomPadding: Dp,
    onChooseFolder: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 32.dp, top = 32.dp, end = 32.dp, bottom = bottomPadding + 32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, Modifier.size(72.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(24.dp))
        Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Spacer(Modifier.height(12.dp))
        Text(
            text,
            modifier = Modifier.widthIn(max = 420.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(32.dp))
        Button(onClick = onChooseFolder) {
            Icon(Icons.Rounded.FolderOpen, null, Modifier.size(18.dp))
            Spacer(Modifier.size(8.dp))
            Text(stringResource(R.string.choose_folder))
        }
    }
}
