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
package com.b3dgs.surftracking.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Gives access to the sessions folder chosen by the user, and remembers what was read from it. */
class LibraryRepository(context: Context) {
    private val context = context.applicationContext
    private val preferences = this.context.getSharedPreferences("library", Context.MODE_PRIVATE)
    private val cacheFile = File(this.context.filesDir, "library.bin")

    /** The sessions folder, if one was chosen. */
    val folder: Uri?
        get() = preferences.getString(KEY_FOLDER, null)?.toUri()

    /** Name of the sessions folder to show to the user. */
    val folderName: String?
        get() = folder?.let { uri ->
            runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull()
                ?.substringAfterLast(':')?.trimEnd('/')?.substringAfterLast('/')?.takeIf(String::isNotEmpty)
        }

    /** Use another sessions folder, keeping access to it across restarts. */
    fun selectFolder(uri: Uri) {
        val resolver = context.contentResolver
        val previous = folder
        resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        if (previous != null && previous != uri) {
            runCatching { resolver.releasePersistableUriPermission(previous, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        }
        preferences.edit { putString(KEY_FOLDER, uri.toString()) }
        cacheFile.delete()
    }

    /** What was read from the sessions folder last time, if anything. */
    suspend fun cached(): LibrarySnapshot? = withContext(Dispatchers.IO) {
        val uri = folder?.toString() ?: return@withContext null
        runCatching { cacheFile.inputStream().buffered().use(SnapshotCodec::read) }.getOrNull()
            ?.takeIf { it.root == uri }
    }

    /** Read the sessions folder again, reusing unchanged parts of the previous snapshot unless forced. */
    @Throws(IOException::class)
    suspend fun scan(previous: LibrarySnapshot?, force: Boolean): LibrarySnapshot {
        val uri = folder ?: throw IOException("No sessions folder")
        val snapshot = LibraryScanner(SafDocumentTree(context, uri)).scan(previous, force)
        if (snapshot != previous) {
            withContext(Dispatchers.IO) {
                val temporary = File(cacheFile.path + ".tmp")
                temporary.outputStream().buffered().use { SnapshotCodec.write(snapshot, it) }
                temporary.renameTo(cacheFile)
            }
        }
        return snapshot
    }

    /**
     * Whether the position stored in pictures can be read. Since Android 10 it is hidden from applications, unless
     * the user allows it.
     */
    val canReadLocations: Boolean
        get() = locationPermissions.all { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    /** Where the session took place, from the position stored in its pictures. */
    suspend fun location(session: Session): Pair<Double, Double>? = withContext(Dispatchers.IO) {
        session.media.asSequence().filter { !it.video }.take(MAX_LOCATION_LOOKUPS).firstNotNullOfOrNull { media ->
            runCatching {
                context.contentResolver.openInputStream(original(media.uri.toUri()))?.use { input ->
                    ExifInterface(input).latLong?.let { it[0] to it[1] }
                }
            }.getOrNull()
        }
    }

    /**
     * Address of the picture giving its untouched content. The folder picker only gives access to pictures stripped
     * from their position, the original has to be asked to the media library of the device.
     */
    private fun original(uri: Uri): Uri {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || !canReadLocations) return uri
        return runCatching { MediaStore.getMediaUri(context, uri)?.let(MediaStore::setRequireOriginal) }.getOrNull() ?: uri
    }

    companion object {
        private const val KEY_FOLDER = "folder"
        private const val MAX_LOCATION_LOOKUPS = 5

        /**
         * What the user has to allow before positions can be read: the untouched pictures of the media library, and
         * the position they hold. Nothing before Android 10, where positions are not hidden.
         */
        @SuppressLint("InlinedApi")
        val locationPermissions: List<String> = when {
            Build.VERSION.SDK_INT < Build.VERSION_CODES.Q -> emptyList()
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ->
                listOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.ACCESS_MEDIA_LOCATION)
            else -> listOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.ACCESS_MEDIA_LOCATION)
        }
    }
}
