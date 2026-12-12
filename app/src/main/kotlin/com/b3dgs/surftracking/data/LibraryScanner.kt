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

import java.io.IOException
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Content of a session folder, kept with the folder modification date to skip unchanged folders. */
data class DayFolder(
    val lastModified: Long,
    val media: List<Media>,
    val thumbnail: String? = null,
)

/**
 * Everything read from the sessions folder. It is cached between launches, so that the sessions show up at once and
 * only what changed is read again.
 *
 * @property folders session folders by [folderKey].
 */
data class LibrarySnapshot(
    val root: String,
    val xmlModified: Long = NO_FILE,
    val xmlSessions: List<XmlSession> = emptyList(),
    val folders: Map<String, DayFolder> = emptyMap(),
) {
    companion object {
        const val NO_FILE = -1L
    }
}

/** Key of a session folder: `2024-7-14` for `2024/07/14`, `2024-7-14#2` for `2024/07/14-2`. */
fun folderKey(year: Int, month: Int, day: Int, index: Int?): String =
    if (index == null) "$year-$month-$day" else "$year-$month-$day#$index"

/**
 * Reads the sessions folder:
 * ```
 * sessions.xml
 * 2024/07/14/     pictures and videos of the session, optional thumb.txt naming the cover
 * 2024/07/20-1/   first session of the day
 * 2024/07/20-2/   second session of the day
 * ```
 */
class LibraryScanner(
    private val tree: DocumentTree,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(4),
) {
    /**
     * @param previous last known snapshot, unchanged parts are taken from it.
     * @param force read everything again, whatever the previous snapshot.
     */
    @Throws(IOException::class)
    suspend fun scan(previous: LibrarySnapshot? = null, force: Boolean = false): LibrarySnapshot =
        withContext(dispatcher) {
            val known = previous?.takeIf { !force && it.root == tree.id }
            val content = tree.list(tree.root())

            val xml = content.firstOrNull { !it.directory && it.name.equals(SessionsXmlParser.FILE_NAME, true) }
            val xmlSessions = when {
                xml == null -> emptyList()
                known != null && xml.lastModified > 0 && xml.lastModified == known.xmlModified -> known.xmlSessions
                else -> tree.open(xml).use(SessionsXmlParser::parse)
            }

            val folders = coroutineScope {
                content.numbered(1900..2999).map { (year, yearNode) ->
                    async {
                        tree.list(yearNode).numbered(1..12).map { (month, monthNode) ->
                            async { scanMonth(year, month, monthNode, known) }
                        }.awaitAll().flatten()
                    }
                }.awaitAll().flatten().toMap()
            }

            LibrarySnapshot(
                root = tree.id,
                xmlModified = xml?.lastModified ?: LibrarySnapshot.NO_FILE,
                xmlSessions = xmlSessions,
                folders = folders,
            )
        }

    private suspend fun scanMonth(
        year: Int,
        month: Int,
        monthNode: DocNode,
        known: LibrarySnapshot?,
    ): List<Pair<String, DayFolder>> = tree.list(monthNode).mapNotNull { node ->
        coroutineContext.ensureActive()
        val match = DAY_FOLDER.matchEntire(node.name)?.takeIf { node.directory } ?: return@mapNotNull null
        val day = match.groupValues[1].toInt().takeIf { it in 1..31 } ?: return@mapNotNull null
        val key = folderKey(year, month, day, match.groupValues[2].toIntOrNull())
        val cached = known?.folders?.get(key)
        key to if (cached != null && node.lastModified > 0 && node.lastModified == cached.lastModified) {
            cached
        } else {
            scanDay(node)
        }
    }

    private fun scanDay(node: DocNode): DayFolder {
        val files = tree.list(node).filter { !it.directory && !it.name.startsWith('.') }
        val media = files.mapNotNull { file ->
            val extension = file.name.substringAfterLast('.', "").lowercase()
            val video = extension in VIDEO_EXTENSIONS
            if (video || extension in IMAGE_EXTENSIONS) Media(file.name, file.uri, video, file.lastModified) else null
        }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
        val thumbnail = files.firstOrNull { it.name.equals(THUMBNAIL_FILE, true) }?.let { file ->
            runCatching {
                tree.open(file).bufferedReader().use { it.readLine() }?.trim()?.takeIf(String::isNotEmpty)
            }.getOrNull()
        }
        return DayFolder(node.lastModified, media, thumbnail)
    }

    private fun List<DocNode>.numbered(range: IntRange): List<Pair<Int, DocNode>> = mapNotNull { node ->
        node.name.toIntOrNull()?.takeIf { node.directory && it in range }?.let { it to node }
    }

    companion object {
        const val THUMBNAIL_FILE = "thumb.txt"
        private val DAY_FOLDER = Regex("""(\d{1,2})(?:-(\d{1,2}))?""")
        private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "heic", "heif")
        private val VIDEO_EXTENSIONS = setOf("mp4", "m4v", "mov", "3gp", "webm", "mkv")
    }
}
