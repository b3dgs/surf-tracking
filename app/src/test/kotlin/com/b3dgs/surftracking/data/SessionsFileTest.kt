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

import java.io.File
import java.time.LocalDate
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SessionsFileTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val july14 = LocalDate.of(2024, 7, 14)
    private val file get() = File(folder.root, "sessions.xml")
    private val backup get() = File(folder.root, "sessions.xml.bak")

    private fun snapshot(folders: Map<String, DayFolder> = emptyMap()) = LibrarySnapshot(
        root = folder.root.path,
        xmlSessions = if (file.exists()) SessionsXmlParser.parse(file.inputStream()) else emptyList(),
        folders = folders,
    )

    private fun change(snapshot: LibrarySnapshot, change: SessionChange) =
        SessionsFile(FileDocumentTree(folder.root)).change(snapshot.xmlSessions) { snapshot.edit(it, change) }

    @Test
    fun createsTheFileWithTheFirstSession() {
        val written = change(snapshot(), SessionChange.Save(july14, null, SessionStats(score = 3)))

        assertEquals(listOf(XmlSession(2024, 7, 14, SessionStats(score = 3))), written.sessions)
        assertEquals(written.sessions, SessionsXmlParser.parse(file.inputStream()))
        assertEquals(file.lastModified(), written.lastModified)
        assertFalse(backup.exists())
    }

    @Test
    fun keepsThePreviousContentAside() {
        val original = "<sessions>\n  <_2024>\n    <session date=\"07-14\" S=\"1\"/>\n  </_2024>\n</sessions>\n"
        file.writeText(original)

        change(snapshot(), SessionChange.Save(july14, 1, SessionStats(score = 2)))
        assertEquals(original.replace("S=\"1\"", "S=\"2\""), file.readText())
        assertEquals(original, backup.readText())

        change(snapshot(), SessionChange.Save(july14, null, SessionStats(score = 5)))
        assertEquals(original.replace("S=\"1\"", "S=\"2\""), backup.readText())
        assertEquals(listOf(2, 5), SessionsXmlParser.parse(file.inputStream()).map { it.stats.score })
    }

    @Test
    fun keepsTheEncodingOfTheFile() {
        val original = "<?xml version=\"1.0\" encoding=\"ISO-8859-1\"?>\n<!-- été -->\n" +
            "<s><_2024><session date=\"07-14\"/></_2024></s>"
        file.writeBytes(original.toByteArray(Charsets.ISO_8859_1))

        change(snapshot(), SessionChange.Save(july14, 1, SessionStats(score = 2)))

        assertArrayEquals(
            original.replace("date=\"07-14\"", "date=\"07-14\" S=\"2\"").toByteArray(Charsets.ISO_8859_1),
            file.readBytes(),
        )
    }

    @Test
    fun refusesToChangeFileModifiedMeanwhile() {
        file.writeText("<s><_2024><session date=\"07-14\" S=\"1\"/></_2024></s>")
        val known = snapshot()
        val modified = "<s><_2024><session date=\"07-14\" S=\"1\"/><session date=\"07-15\"/></_2024></s>"
        file.writeText(modified)

        assertThrows(SessionsChangedException::class.java) {
            change(known, SessionChange.Save(july14, 1, SessionStats(score = 2)))
        }
        assertEquals(modified, file.readText())
        assertFalse(backup.exists())
    }

    @Test
    fun leavesTheFileAsItIsWhenTheChangeFails() {
        val original = "<s><_2024><session date=\"07-14\"/></_2024></s>"
        file.writeText(original)

        assertThrows(java.io.IOException::class.java) { change(snapshot(), SessionChange.Delete(july14, 2)) }
        assertEquals(original, file.readText())
        assertFalse(backup.exists())
    }

    @Test
    fun removedSessionKeepsItsPlaceOnlyWhenFoldersFollow() {
        val original = "<s><_2024>\n<session date=\"07-14\" S=\"1\"/>\n<session date=\"07-14\" S=\"2\"/>\n</_2024></s>"
        val media = DayFolder(0, listOf(Media("a.jpg", "a", false)))

        file.writeText(original)
        change(snapshot(), SessionChange.Delete(july14, 1))
        assertEquals("<s><_2024>\n<session date=\"07-14\" S=\"2\"/>\n</_2024></s>", file.readText())

        file.writeText(original)
        change(snapshot(mapOf(folderKey(2024, 7, 14, 2) to media)), SessionChange.Delete(july14, 1))
        assertEquals(
            "<s><_2024>\n<session date=\"07-14\"/>\n<session date=\"07-14\" S=\"2\"/>\n</_2024></s>",
            file.readText(),
        )

        file.writeText(original)
        change(snapshot(mapOf(folderKey(2024, 7, 14, null) to media)), SessionChange.Delete(july14, 1))
        assertTrue(file.readText().contains("<session date=\"07-14\"/>"))

        file.writeText(original)
        change(snapshot(mapOf(folderKey(2024, 7, 14, 2) to media)), SessionChange.Delete(july14, 2))
        assertEquals("<s><_2024>\n<session date=\"07-14\" S=\"1\"/>\n</_2024></s>", file.readText())
    }
}
