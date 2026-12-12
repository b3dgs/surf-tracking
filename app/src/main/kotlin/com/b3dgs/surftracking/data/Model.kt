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
import kotlin.math.floor

/**
 * Compass direction a swell or the wind is coming from.
 *
 * @property code how it is written in the sessions file.
 */
enum class Direction(val degrees: Int, val code: String) {
    N(0, "_N"), NE(45, "NE"), E(90, "_E"), SE(135, "SE"), S(180, "_S"), SW(225, "SO"), W(270, "_O"), NW(315, "NO");

    companion object {
        /** Read a direction from its code, as English (`NW`) or French (`NO`), with optional `_` padding. */
        fun fromCode(code: String): Direction? = when (code.trim().trim('_').uppercase()) {
            "N" -> N
            "NE" -> NE
            "E" -> E
            "SE" -> SE
            "S" -> S
            "SO", "SW" -> SW
            "O", "W" -> W
            "NO", "NW" -> NW
            else -> null
        }
    }
}

/**
 * Conditions and results of a session, as described in the sessions file.
 *
 * @property duration time spent in the water, as written in the file.
 * @property durationMinutes [duration] in minutes, if it could be understood.
 */
data class SessionStats(
    val start: String = "",
    val duration: String = "",
    val durationMinutes: Int? = null,
    val tideStart: Double? = null,
    val tideEnd: Double? = null,
    val coefficient: String = "",
    val waveMin: Double? = null,
    val waveMax: Double? = null,
    val period: Double? = null,
    val swell: Direction? = null,
    val wind: Direction? = null,
    val windForce: String = "",
    val score: Int? = null,
    val waves: Int? = null,
) {
    /** Wave energy in kJ, computed from the maximum height and the period. */
    val energy: Int?
        get() = if (waveMax != null && period != null) floor(waveMax * waveMax * period * 21).toInt() else null
}

/** A picture or a video of a session. */
data class Media(
    val name: String,
    val uri: String,
    val video: Boolean,
    val lastModified: Long = 0,
)

/**
 * A surf session.
 *
 * @property index position (starting at 1) among the sessions of the same day.
 * @property count number of sessions that day.
 */
data class Session(
    val date: LocalDate,
    val index: Int,
    val count: Int,
    val stats: SessionStats?,
    val media: List<Media>,
    val thumbnail: Media?,
) {
    val id: String = "$date-$index"
}

data class MonthSessions(val month: YearMonth, val sessions: List<Session>)

data class YearSummary(val sessions: Int, val minutes: Int, val waves: Int)

data class YearSessions(val year: Int, val months: List<MonthSessions>, val summary: YearSummary)

/** All sessions, most recent first. */
class Library(val years: List<YearSessions>) {
    private val byId: Map<String, Session> =
        years.flatMap { year -> year.months.flatMap { it.sessions } }.associateBy { it.id }

    val isEmpty: Boolean get() = byId.isEmpty()

    fun session(id: String): Session? = byId[id]
}

private val HOURS_MINUTES = Regex("""^(\d+)\s*(?:[:hH]|hours?|heures?)\s*(\d{1,2})?\s*(?:m|mn|min)?$""")
private val MINUTES = Regex("""^(\d+)\s*(?:m|mn|min|minutes?|')$""")

/**
 * Understand a duration such as `1:30`, `1h30`, `2h`, `45min`, `1.5` (hours) or `90` (minutes).
 * A bare number is read as hours below 10 and as minutes otherwise.
 */
internal fun parseDurationMinutes(text: String): Int? {
    val value = text.trim().replace(',', '.')
    if (value.isEmpty()) return null
    HOURS_MINUTES.matchEntire(value)?.let { match ->
        val hours = match.groupValues[1].toInt()
        val minutes = match.groupValues[2].toIntOrNull() ?: 0
        return hours * 60 + minutes
    }
    MINUTES.matchEntire(value)?.let { return it.groupValues[1].toInt() }
    val number = value.toDoubleOrNull() ?: return null
    return if (number < 10) (number * 60).toInt() else number.toInt()
}
