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

import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryBuilderTest {
    private fun media(name: String) = Media(name, "file:///$name", name.endsWith(".mp4"))

    private fun folder(vararg names: String, thumbnail: String? = null) =
        DayFolder(1, names.map(::media), thumbnail)

    private fun session(year: Int, month: Int, day: Int, start: String = "", minutes: Int? = null, waves: Int? = null) =
        XmlSession(year, month, day, SessionStats(start = start, durationMinutes = minutes, waves = waves))

    private fun library(sessions: List<XmlSession>, folders: Map<String, DayFolder> = emptyMap()) =
        buildLibrary(LibrarySnapshot(root = "root", xmlSessions = sessions, folders = folders))

    @Test
    fun ordersYearsMonthsAndDaysMostRecentFirst() {
        val library = library(
            listOf(session(2023, 12, 31), session(2024, 1, 5), session(2024, 7, 2), session(2024, 7, 14)),
        )

        assertEquals(listOf(2024, 2023), library.years.map { it.year })
        assertEquals(listOf(YearMonth.of(2024, 7), YearMonth.of(2024, 1)), library.years[0].months.map { it.month })
        assertEquals(listOf(14, 2), library.years[0].months[0].sessions.map { it.date.dayOfMonth })
    }

    @Test
    fun attachesFolderOfTheDay() {
        val library = library(
            listOf(session(2024, 7, 14)),
            mapOf(folderKey(2024, 7, 14, null) to folder("a.jpg", "b.mp4")),
        )

        val session = library.session("2024-07-14-1")!!
        assertEquals(LocalDate.of(2024, 7, 14), session.date)
        assertEquals(1, session.count)
        assertEquals(listOf("a.jpg", "b.mp4"), session.media.map { it.name })
        assertEquals("a.jpg", session.thumbnail?.name)
    }

    @Test
    fun usesCoverNamedByTheFolderWhateverTheCase() {
        val library = library(
            listOf(session(2024, 7, 14)),
            mapOf(folderKey(2024, 7, 14, null) to folder("a.jpg", "b.jpg", thumbnail = "B.JPG")),
        )

        assertEquals("b.jpg", library.session("2024-07-14-1")?.thumbnail?.name)
    }

    @Test
    fun numbersSessionsOfTheSameDayInFileOrder() {
        val library = library(
            listOf(session(2024, 7, 14, start = "09:00"), session(2024, 7, 14, start = "18:00")),
            mapOf(
                folderKey(2024, 7, 14, 1) to folder("morning.jpg"),
                folderKey(2024, 7, 14, 2) to folder("evening.jpg"),
            ),
        )

        val sessions = library.years.single().months.single().sessions
        assertEquals(listOf(2, 1), sessions.map { it.index })
        assertEquals(listOf(2, 2), sessions.map { it.count })
        assertEquals(listOf("18:00", "09:00"), sessions.map { it.stats?.start })
        assertEquals(listOf("evening.jpg", "morning.jpg"), sessions.map { it.thumbnail?.name })
    }

    @Test
    fun firstSessionOfTheDayFallsBackToPlainFolder() {
        val library = library(
            listOf(session(2024, 7, 14), session(2024, 7, 14)),
            mapOf(
                folderKey(2024, 7, 14, null) to folder("first.jpg"),
                folderKey(2024, 7, 14, 2) to folder("second.jpg"),
            ),
        )

        assertEquals("first.jpg", library.session("2024-07-14-1")?.thumbnail?.name)
        assertEquals("second.jpg", library.session("2024-07-14-2")?.thumbnail?.name)
    }

    @Test
    fun showsFoldersWithoutDeclaredSession() {
        val library = library(
            listOf(session(2024, 7, 14)),
            mapOf(
                folderKey(2024, 7, 14, null) to folder("a.jpg"),
                folderKey(2024, 7, 14, 2) to folder("b.jpg"),
                folderKey(2021, 3, 9, null) to folder("c.jpg"),
            ),
        )

        assertEquals(listOf(2024, 2021), library.years.map { it.year })
        assertNull(library.session("2024-07-14-2")!!.stats)
        assertEquals(2, library.session("2024-07-14-2")!!.count)
        assertNull(library.session("2021-03-09-1")!!.stats)
    }

    @Test
    fun keepsSessionWithoutFolder() {
        val session = library(listOf(session(2024, 7, 14))).session("2024-07-14-1")!!

        assertTrue(session.media.isEmpty())
        assertNull(session.thumbnail)
    }

    @Test
    fun ignoresImpossibleDates() {
        val library = library(listOf(session(2024, 2, 30)), mapOf(folderKey(2024, 13, 1, null) to folder("a.jpg")))

        assertTrue(library.isEmpty)
    }

    @Test
    fun sumsUpTheYear() {
        val library = library(
            listOf(
                session(2024, 7, 14, minutes = 90, waves = 12),
                session(2024, 7, 15, minutes = 45, waves = 3),
                session(2024, 7, 16),
            ),
        )

        assertEquals(YearSummary(sessions = 3, minutes = 135, waves = 15), library.years.single().summary)
    }
}
