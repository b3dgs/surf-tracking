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
import java.nio.charset.Charset
import java.time.LocalDate

/** A change of the sessions asked by the user. */
sealed interface SessionChange {
    val date: LocalDate

    /**
     * Set the stats of a session.
     *
     * @property slot position of the session among the sessions of its day (starting at 1), `null` for a new session,
     * which comes after the ones already declared that day.
     */
    data class Save(override val date: LocalDate, val slot: Int?, val stats: SessionStats) : SessionChange

    /** Remove the stats of a session. Its pictures and videos stay, and so does the session if it has some. */
    data class Delete(override val date: LocalDate, val slot: Int) : SessionChange
}

/** The sessions file is not what was last read: it was changed outside of the application. */
class SessionsChangedException : IOException("Sessions file changed since it was read")

/**
 * Apply a change to the text of the sessions file, given what is known of the sessions folder.
 *
 * @param text content of the sessions file, `null` if there is none yet.
 */
@Throws(IOException::class)
fun LibrarySnapshot.edit(text: String?, change: SessionChange): String {
    val date = change.date
    val declared = xmlSessions.count {
        it.year == date.year && it.month == date.monthValue && it.day == date.dayOfMonth
    }
    return when (change) {
        is SessionChange.Save -> SessionsXmlEditor.save(text, date, change.slot ?: (declared + 1), change.stats)
        is SessionChange.Delete -> {
            // Removing a session moves the next ones of the day up, away from their folders: keep its place if so.
            val day = folderKey(date.year, date.monthValue, date.dayOfMonth, null)
            val foldersAfter = folders.keys.any { key ->
                key.substringBefore('#') == day && (key.substringAfter('#', "1").toIntOrNull() ?: 1) >= change.slot
            }
            val keepSlot = change.slot < declared && foldersAfter
            SessionsXmlEditor.delete(text.orEmpty(), date, change.slot, keepSlot)
        }
    }
}

/**
 * The sessions file of a sessions folder, when it has to be changed. The content it had before the last change is
 * kept next to it, in [BACKUP_NAME].
 */
class SessionsFile(private val tree: DocumentTree) {
    /** @property lastModified modification date of the file once written. */
    class Written(val sessions: List<XmlSession>, val lastModified: Long)

    /**
     * @param known the sessions last read from the file, the change being made for them.
     * @param change gives the new content of the file from the current one, `null` if there is no file yet.
     * @throws SessionsChangedException if the file does not hold the known sessions anymore, nothing being written.
     */
    @Throws(IOException::class)
    fun change(known: List<XmlSession>, change: (String?) -> String): Written {
        val root = tree.root()
        val content = tree.list(root)
        val file = content.firstOrNull { !it.directory && it.name.equals(SessionsXmlParser.FILE_NAME, true) }
        val bytes = file?.let { tree.open(it).use { input -> input.readBytes() } }
        val charset = bytes?.let(::charsetOf) ?: Charsets.UTF_8
        val text = bytes?.toString(charset)
        if (text != null && !text.toByteArray(charset).contentEquals(bytes)) {
            throw IOException("Sessions file not readable as $charset")
        }
        if ((if (text.isNullOrBlank()) emptyList() else SessionsXmlParser.parse(text)) != known) {
            throw SessionsChangedException()
        }

        val changed = change(text)
        val sessions = SessionsXmlParser.parse(changed)
        val changedBytes = changed.toByteArray(charset)
        if (bytes != null) {
            val backup = content.firstOrNull { !it.directory && it.name.equals(BACKUP_NAME, true) }
                ?: tree.create(root, BACKUP_NAME, "application/octet-stream")
            tree.write(backup, bytes)
        }
        val target = file ?: tree.create(root, SessionsXmlParser.FILE_NAME, "text/xml")
        tree.write(target, changedBytes)
        if (!tree.open(target).use { it.readBytes() }.contentEquals(changedBytes)) {
            throw IOException("Sessions file not written as expected")
        }
        val lastModified = tree.list(root).firstOrNull { it.id == target.id }?.lastModified ?: 0
        return Written(sessions, lastModified)
    }

    /** Encoding from the byte order mark or the XML declaration, UTF-8 otherwise. */
    private fun charsetOf(bytes: ByteArray): Charset {
        fun startsWith(vararg mark: Int) =
            bytes.size >= mark.size && mark.indices.all { bytes[it] == mark[it].toByte() }
        return when {
            startsWith(0xEF, 0xBB, 0xBF) -> Charsets.UTF_8
            startsWith(0xFF, 0xFE) -> Charsets.UTF_16LE
            startsWith(0xFE, 0xFF) -> Charsets.UTF_16BE
            else -> {
                val head = String(bytes, 0, minOf(bytes.size, 200), Charsets.ISO_8859_1)
                val declared = DECLARED_ENCODING.find(head.substringBefore("?>", ""))?.groupValues?.get(1)
                declared?.let { runCatching { Charset.forName(it) }.getOrNull() } ?: Charsets.UTF_8
            }
        }
    }

    companion object {
        const val BACKUP_NAME = "sessions.xml.bak"
        private val DECLARED_ENCODING = Regex("""encoding\s*=\s*["']([A-Za-z0-9._-]+)["']""")
    }
}
