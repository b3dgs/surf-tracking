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

/**
 * Assemble the sessions from what was read in the sessions folder.
 *
 * A day can hold several sessions: the n-th one declared that day in the sessions file gets the folder `DD-n`
 * (or `DD` for the first one if there is no `DD-1`). Folders without a declared session are shown too, without stats.
 */
fun buildLibrary(snapshot: LibrarySnapshot): Library {
    val statsByDay = HashMap<LocalDate, MutableList<SessionStats>>()
    for (session in snapshot.xmlSessions) {
        val date = dateOrNull(session.year, session.month, session.day) ?: continue
        statsByDay.getOrPut(date) { ArrayList() } += session.stats
    }

    val foldersByDay = HashMap<LocalDate, MutableMap<Int, DayFolder>>()
    for ((key, folder) in snapshot.folders) {
        val (date, index) = parseFolderKey(key) ?: continue
        foldersByDay.getOrPut(date) { HashMap() }[index ?: PLAIN_FOLDER] = folder
    }

    val sessions = (statsByDay.keys + foldersByDay.keys).flatMap { date ->
        val stats = statsByDay[date].orEmpty()
        val folders = foldersByDay[date].orEmpty()
        val slots = (1..maxOf(stats.size, folders.keys.maxOrNull() ?: 0, 1)).mapNotNull { index ->
            val sessionStats = stats.getOrNull(index - 1)
            val folder = folders[index] ?: folders[PLAIN_FOLDER].takeIf { index == 1 }
            if (sessionStats == null && folder == null) null else Triple(index, sessionStats, folder)
        }
        slots.map { (index, sessionStats, folder) ->
            val media = folder?.media.orEmpty()
            Session(
                date = date,
                index = index,
                count = slots.size,
                stats = sessionStats,
                media = media,
                thumbnail = media.firstOrNull { it.name.equals(folder?.thumbnail, true) } ?: media.firstOrNull(),
            )
        }
    }

    val years = sessions.groupBy { it.date.year }.map { (year, ofYear) ->
        YearSessions(
            year = year,
            months = ofYear.groupBy { YearMonth.from(it.date) }
                .map { (month, ofMonth) ->
                    MonthSessions(month, ofMonth.sortedWith(compareBy({ it.date }, { it.index })).asReversed())
                }
                .sortedByDescending { it.month },
            summary = YearSummary(
                sessions = ofYear.size,
                minutes = ofYear.sumOf { it.stats?.durationMinutes ?: 0 },
                waves = ofYear.sumOf { it.stats?.waves ?: 0 },
            ),
        )
    }.sortedByDescending { it.year }

    return Library(years)
}

private const val PLAIN_FOLDER = 0

private fun dateOrNull(year: Int, month: Int, day: Int): LocalDate? =
    runCatching { LocalDate.of(year, month, day) }.getOrNull()

private fun parseFolderKey(key: String): Pair<LocalDate, Int?>? {
    val parts = key.substringBefore('#').split('-').map { it.toIntOrNull() ?: return null }
    if (parts.size != 3) return null
    val date = dateOrNull(parts[0], parts[1], parts[2]) ?: return null
    return date to key.substringAfter('#', "").toIntOrNull()
}
