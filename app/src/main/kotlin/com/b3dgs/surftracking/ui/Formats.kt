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

import android.text.format.DateFormat
import androidx.annotation.StringRes
import com.b3dgs.surftracking.R
import com.b3dgs.surftracking.data.Direction
import java.text.DecimalFormat
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** Number without useless decimals, such as `1`, `1.5` or `0.85`. */
fun formatNumber(value: Double): String = DecimalFormat("0.##").format(value)

/** Date in full, such as `Sunday, July 14, 2024`, following the habits of the locale. */
fun formatFullDate(date: LocalDate, locale: Locale = Locale.getDefault()): String =
    DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "EEEEdMMMMyyyy"), locale)
        .format(date)
        .capitalized(locale)

/** Short day of week, such as `Sun`. */
fun formatWeekday(date: LocalDate, locale: Locale = Locale.getDefault()): String =
    date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale).trimEnd('.').capitalized(locale)

/** Month name, such as `July`. */
fun formatMonth(month: YearMonth, locale: Locale = Locale.getDefault()): String =
    month.month.getDisplayName(TextStyle.FULL_STANDALONE, locale).capitalized(locale)

/** Hours spent, such as `12.5`, from minutes. */
fun formatHours(minutes: Int): String = DecimalFormat("0.#").format(minutes / 60.0)

@get:StringRes
val Direction.label: Int
    get() = when (this) {
        Direction.N -> R.string.direction_n
        Direction.NE -> R.string.direction_ne
        Direction.E -> R.string.direction_e
        Direction.SE -> R.string.direction_se
        Direction.S -> R.string.direction_s
        Direction.SW -> R.string.direction_sw
        Direction.W -> R.string.direction_w
        Direction.NW -> R.string.direction_nw
    }

private fun String.capitalized(locale: Locale): String =
    replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
