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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LibraryScannerTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private val root: File get() = temporary.root

    private fun file(path: String, content: String = "") = File(root, path).apply {
        parentFile!!.mkdirs()
        writeText(content)
    }

    private suspend fun scan(
        previous: LibrarySnapshot? = null,
        force: Boolean = false,
        tree: FileDocumentTree = FileDocumentTree(root),
    ) =
        LibraryScanner(tree, Dispatchers.Unconfined).scan(previous, force)

    @Test
    fun readsSessionsFileAndSessionFolders() = runTest {
        file("sessions.xml", """<s><_2024><session date="07-14" start="10:30"/></_2024></s>""")
        file("2024/07/14/IMG_2.JPG")
        file("2024/07/14/IMG_1.jpg")
        file("2024/07/14/clip.mp4")
        file("2024/07/14/notes.txt")
        file("2024/07/14/.hidden.jpg")
        file("2024/07/20-1/a.jpg")
        file("2024/07/20-2/b.jpg")
        file("2024/7/3/c.png")

        val snapshot = scan()

        assertEquals(listOf(XmlSession(2024, 7, 14, SessionStats(start = "10:30"))), snapshot.xmlSessions)
        assertEquals(setOf("2024-7-14", "2024-7-20#1", "2024-7-20#2", "2024-7-3"), snapshot.folders.keys)
        val media = snapshot.folders.getValue("2024-7-14").media
        assertEquals(listOf("clip.mp4", "IMG_1.jpg", "IMG_2.JPG"), media.map { it.name })
        assertEquals(listOf(true, false, false), media.map { it.video })
        assertTrue(media.all { it.uri.startsWith("file:") && it.lastModified > 0 })
        assertNull(snapshot.folders.getValue("2024-7-14").thumbnail)
    }

    @Test
    fun readsCoverName() = runTest {
        file("2024/07/14/a.jpg")
        file("2024/07/14/b.jpg")
        file("2024/07/14/thumb.txt", "b.jpg\nignored\n")

        assertEquals("b.jpg", scan().folders.getValue("2024-7-14").thumbnail)
    }

    @Test
    fun ignoresWhatIsNotASessionFolder() = runTest {
        file("2024/07/14.jpg")
        file("2024/07/thumbs/a.jpg")
        file("2024/13/01/a.jpg")
        file("2024/07/32/a.jpg")
        file("backup/07/14/a.jpg")
        file("2024/07/14/sub/a.jpg")

        val snapshot = scan()

        assertEquals(setOf("2024-7-14"), snapshot.folders.keys)
        assertTrue(snapshot.folders.getValue("2024-7-14").media.isEmpty())
        assertEquals(LibrarySnapshot.NO_FILE, snapshot.xmlModified)
    }

    @Test
    fun readsOnlyWhatChangedSinceLastTime() = runTest {
        file("sessions.xml", """<s><_2024><session date="07-14"/></_2024></s>""")
        file("2024/07/14/a.jpg")
        file("2024/07/15/a.jpg")
        val first = scan()

        // Same content: session folders and sessions file are not read again.
        val tree = FileDocumentTree(root)
        val second = scan(first, tree = tree)
        assertEquals(first, second)
        assertEquals(setOf("", "2024", "2024/07"), tree.listed.toSet())
        assertSame(first.xmlSessions, second.xmlSessions)

        // A new picture changes its folder only.
        file("2024/07/15/b.jpg")
        File(root, "2024/07/15").setLastModified(first.folders.getValue("2024-7-15").lastModified + 5000)
        val changed = FileDocumentTree(root)
        val third = scan(second, tree = changed)
        assertEquals(setOf("", "2024", "2024/07", "2024/07/15"), changed.listed.toSet())
        assertEquals(listOf("a.jpg", "b.jpg"), third.folders.getValue("2024-7-15").media.map { it.name })
        assertSame(first.folders.getValue("2024-7-14"), third.folders.getValue("2024-7-14"))
    }

    @Test
    fun readsEverythingAgainWhenForced() = runTest {
        file("2024/07/14/a.jpg")
        val first = scan()

        val tree = FileDocumentTree(root)
        scan(first, force = true, tree = tree)

        assertTrue("2024/07/14" in tree.listed)
    }

    @Test
    fun forgetsRemovedFolders() = runTest {
        file("2024/07/14/a.jpg")
        file("2024/07/15/a.jpg")
        val first = scan()

        File(root, "2024/07/15").deleteRecursively()

        assertFalse("2024-7-15" in scan(first).folders)
    }

    @Test
    fun doesNotTrustSnapshotOfAnotherFolder() = runTest {
        file("2024/07/14/a.jpg")
        val first = scan().copy(root = "elsewhere")

        val tree = FileDocumentTree(root)
        scan(first, tree = tree)

        assertTrue("2024/07/14" in tree.listed)
    }

    @Test
    fun reportsInvalidSessionsFile() {
        file("sessions.xml", "<sessions>")

        assertThrows(InvalidSessionsFileException::class.java) { runTest { scan() } }
    }
}
