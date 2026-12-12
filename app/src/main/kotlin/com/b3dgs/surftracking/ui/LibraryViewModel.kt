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

import android.app.Application
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.b3dgs.surftracking.data.InvalidSessionsFileException
import com.b3dgs.surftracking.data.Library
import com.b3dgs.surftracking.data.LibraryRepository
import com.b3dgs.surftracking.data.LibrarySnapshot
import com.b3dgs.surftracking.data.Session
import com.b3dgs.surftracking.data.SessionChange
import com.b3dgs.surftracking.data.SessionStats
import com.b3dgs.surftracking.data.SessionsChangedException
import com.b3dgs.surftracking.data.buildLibrary
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class LibraryError { FOLDER, FILE }

/** Why a session could not be changed: the sessions file was modified meanwhile, or it could not be written. */
enum class EditError { CHANGED, FAILED }

/**
 * @property library the sessions, or `null` as long as nothing was read.
 * @property refreshing the sessions folder is being read on behalf of the user.
 */
data class LibraryUiState(
    val hasFolder: Boolean = false,
    val library: Library? = null,
    val refreshing: Boolean = false,
    val error: LibraryError? = null,
)

class LibraryViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = LibraryRepository(application)
    // Sessions are read as soon as the application shows up, see sync().
    private val mutableState = MutableStateFlow(
        LibraryUiState(hasFolder = repository.folder != null, refreshing = repository.folder != null),
    )
    private var snapshot: LibrarySnapshot? = null
    private var loading: Job? = null

    val state: StateFlow<LibraryUiState> = mutableState.asStateFlow()

    /** The sessions folder, as a place the folder picker can start from. */
    val folder: Uri? get() = repository.folderDocument

    /** Whether sessions can be changed, or the folder has to be chosen again to allow it. */
    val canEdit: Boolean get() = repository.canEdit

    /**
     * Use another sessions folder, or the same one with more access to it.
     *
     * @return whether it is the folder already used, what is shown staying as it is.
     */
    fun selectFolder(uri: Uri): Boolean {
        if (uri == repository.folder) {
            try {
                repository.selectFolder(uri)
            } catch (e: SecurityException) {
                Log.w(TAG, "No more access given to the sessions folder", e)
            }
            sync()
            return true
        }
        loading?.cancel()
        val selected = runCatching { repository.selectFolder(uri) }.isSuccess
        snapshot = null
        mutableState.value = LibraryUiState(hasFolder = repository.folder != null, refreshing = selected)
        if (selected) load(force = true)
        return false
    }

    /** Read the whole sessions folder again. */
    fun refresh() = load(force = true)

    /** Quietly pick up what changed in the sessions folder since last time. */
    fun sync() {
        if (loading?.isActive != true) load(force = false)
    }

    /** Whether the position of pictures can be read, or has to be allowed first. */
    val canReadLocations: Boolean get() = repository.canReadLocations

    /** Where the session took place, if its pictures tell. */
    suspend fun location(session: Session): Pair<Double, Double>? = repository.location(session)

    /**
     * Set the stats of a session.
     *
     * @param slot position of the session among the sessions of its day, `null` to create a session.
     * @return what went wrong, `null` once the session is saved.
     */
    suspend fun save(date: LocalDate, slot: Int?, stats: SessionStats): EditError? =
        change(SessionChange.Save(date, slot, stats))

    /** Remove the stats of a session, which only stays if it has pictures or videos. */
    suspend fun delete(session: Session): EditError? = change(SessionChange.Delete(session.date, session.index))

    /** The change goes on even if the screen that asked for it is left. */
    private suspend fun change(change: SessionChange): EditError? = viewModelScope.async {
        loading?.cancelAndJoin()
        val known = snapshot ?: return@async EditError.FAILED
        try {
            show(repository.change(known, change))
            null
        } catch (e: SessionsChangedException) {
            EditError.CHANGED
        } catch (e: IOException) {
            Log.w(TAG, "Sessions file not changed", e)
            EditError.FAILED
        } catch (e: RuntimeException) {
            Log.w(TAG, "Sessions file not changed", e)
            EditError.FAILED
        } finally {
            // Whatever was being read is read again, and so is the sessions file if it changed elsewhere.
            load(force = false)
        }
    }.await()

    private fun load(force: Boolean) {
        if (repository.folder == null) return
        loading?.cancel()
        loading = viewModelScope.launch {
            mutableState.update { it.copy(refreshing = force || it.library == null, error = null) }
            if (snapshot == null) {
                val start = SystemClock.elapsedRealtime()
                repository.cached()?.let { cached ->
                    show(cached)
                    mutableState.update { it.copy(refreshing = force) }
                    Log.i(TAG, "Known sessions shown in ${SystemClock.elapsedRealtime() - start} ms")
                }
            }
            val error = try {
                val start = SystemClock.elapsedRealtime()
                show(repository.scan(snapshot, force))
                Log.i(TAG, "Sessions folder read in ${SystemClock.elapsedRealtime() - start} ms")
                null
            } catch (e: InvalidSessionsFileException) {
                LibraryError.FILE
            } catch (e: IOException) {
                LibraryError.FOLDER
            }
            mutableState.update { it.copy(refreshing = false, error = error) }
        }
    }

    private suspend fun show(loaded: LibrarySnapshot) {
        if (loaded == snapshot && mutableState.value.library != null) return
        val library = withContext(Dispatchers.Default) { buildLibrary(loaded) }
        snapshot = loaded
        mutableState.update { it.copy(library = library) }
    }

    private companion object {
        const val TAG = "SurfTracking"
    }
}
