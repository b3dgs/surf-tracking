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

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/** How the stats of a session are written as attributes in the sessions file. */
internal object SessionAttributes {
    const val DATE = "date"

    /** Attributes holding the stats, in the order they are written. */
    val STATS = listOf("start", "time", "Md", "Mf", "coef", "Hm", "HM", "P", "Hdir", "Vdir", "Bft", "S", "Vp")

    /** Stats from the attributes of a session, missing or odd values being tolerated. */
    fun read(attribute: (String) -> String): SessionStats {
        fun text(name: String) = attribute(name).trim()
        fun number(name: String) = text(name).replace(',', '.').toDoubleOrNull()
        return SessionStats(
            start = text("start"),
            duration = text("time"),
            durationMinutes = parseDurationMinutes(text("time")),
            tideStart = number("Md"),
            tideEnd = number("Mf"),
            coefficient = text("coef"),
            waveMin = number("Hm"),
            waveMax = number("HM"),
            period = number("P"),
            swell = Direction.fromCode(text("Hdir")),
            wind = Direction.fromCode(text("Vdir")),
            windForce = text("Bft"),
            score = number("S")?.toInt(),
            waves = number("Vp")?.toInt(),
        )
    }

    /** Attributes of the stats that hold a value, in the order of [STATS]. */
    fun write(stats: SessionStats): Map<String, String> {
        val numbers = DecimalFormat("0.##", DecimalFormatSymbols(Locale.ROOT))
        val values = listOf(
            stats.start.trim(),
            stats.duration.trim(),
            stats.tideStart?.let(numbers::format),
            stats.tideEnd?.let(numbers::format),
            stats.coefficient.trim(),
            stats.waveMin?.let(numbers::format),
            stats.waveMax?.let(numbers::format),
            stats.period?.let(numbers::format),
            stats.swell?.code,
            stats.wind?.code,
            stats.windForce.trim(),
            stats.score?.toString(),
            stats.waves?.toString(),
        )
        val attributes = LinkedHashMap<String, String>()
        STATS.forEachIndexed { index, name -> values[index]?.takeIf(String::isNotEmpty)?.let { attributes[name] = it } }
        return attributes
    }
}
