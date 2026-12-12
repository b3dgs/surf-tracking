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
package com.b3dgs.surftracking.ui.edit

import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.saveable.Saver
import com.b3dgs.surftracking.data.Direction
import com.b3dgs.surftracking.data.SessionStats
import com.b3dgs.surftracking.data.parseDurationMinutes
import com.b3dgs.surftracking.ui.formatNumber

/** Values of a session the user can type. */
enum class SessionField {
    START, DURATION, SCORE, WAVES, WAVE_MIN, WAVE_MAX, PERIOD, SWELL, WIND, WIND_FORCE, TIDE_START, TIDE_END,
    COEFFICIENT
}

/**
 * What is typed for each value of a session. A value left as it was shown keeps exactly what the session held, so
 * that saving does not rewrite what the user did not touch.
 *
 * @param original the stats before any change, empty for a new session.
 * @param typed what was typed so far, when the form is restored.
 */
class SessionForm(private val original: SessionStats, typed: List<String>? = null) {
    private val initial: Map<SessionField, String> = SessionField.entries.associateWith(::shown)
    private val values = mutableStateMapOf<SessionField, String>().apply {
        SessionField.entries.forEachIndexed { index, field ->
            put(field, typed?.getOrNull(index) ?: initial.getValue(field))
        }
    }

    operator fun get(field: SessionField): String = values.getValue(field)

    operator fun set(field: SessionField, text: String) {
        values[field] = text
    }

    /** Whether anything differs from the original stats. */
    val changed: Boolean get() = SessionField.entries.any { !untouched(it) }

    /** Whether every value can be understood. */
    val valid: Boolean get() = SessionField.entries.all(::isValid)

    fun isValid(field: SessionField): Boolean {
        val text = this[field].trim()
        if (untouched(field) || text.isEmpty()) return true
        return when (field) {
            SessionField.SCORE, SessionField.WAVES, SessionField.COEFFICIENT ->
                text.toIntOrNull()?.let { it >= 0 } == true
            SessionField.WIND_FORCE -> text.toIntOrNull() in 0..MAX_BEAUFORT
            SessionField.WAVE_MIN, SessionField.WAVE_MAX, SessionField.PERIOD -> number(text)?.let { it >= 0 } == true
            SessionField.TIDE_START, SessionField.TIDE_END -> number(text) != null
            SessionField.START, SessionField.DURATION, SessionField.SWELL, SessionField.WIND -> true
        }
    }

    /** The stats as typed. Values that can not be understood are left out: check [valid] first. */
    fun toStats(): SessionStats {
        fun <T> value(field: SessionField, kept: T, typed: (String) -> T): T =
            if (untouched(field)) kept else typed(this[field].trim())

        val duration = value(SessionField.DURATION, original.duration) { it }
        return SessionStats(
            start = value(SessionField.START, original.start) { it },
            duration = duration,
            durationMinutes = parseDurationMinutes(duration),
            tideStart = value(SessionField.TIDE_START, original.tideStart, ::number),
            tideEnd = value(SessionField.TIDE_END, original.tideEnd, ::number),
            coefficient = value(SessionField.COEFFICIENT, original.coefficient) { it },
            waveMin = value(SessionField.WAVE_MIN, original.waveMin, ::number),
            waveMax = value(SessionField.WAVE_MAX, original.waveMax, ::number),
            period = value(SessionField.PERIOD, original.period, ::number),
            swell = value(SessionField.SWELL, original.swell, ::direction),
            wind = value(SessionField.WIND, original.wind, ::direction),
            windForce = value(SessionField.WIND_FORCE, original.windForce) { it },
            score = value(SessionField.SCORE, original.score, String::toIntOrNull),
            waves = value(SessionField.WAVES, original.waves, String::toIntOrNull),
        )
    }

    private fun untouched(field: SessionField) = this[field] == initial[field]

    private fun shown(field: SessionField): String = when (field) {
        SessionField.START -> original.start
        SessionField.DURATION -> original.duration
        SessionField.SCORE -> original.score?.toString()
        SessionField.WAVES -> original.waves?.toString()
        SessionField.WAVE_MIN -> original.waveMin?.let(::formatNumber)
        SessionField.WAVE_MAX -> original.waveMax?.let(::formatNumber)
        SessionField.PERIOD -> original.period?.let(::formatNumber)
        SessionField.SWELL -> original.swell?.name
        SessionField.WIND -> original.wind?.name
        SessionField.WIND_FORCE -> original.windForce
        SessionField.TIDE_START -> original.tideStart?.let(::formatNumber)
        SessionField.TIDE_END -> original.tideEnd?.let(::formatNumber)
        SessionField.COEFFICIENT -> original.coefficient
    }.orEmpty()

    private fun number(text: String): Double? = text.replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }

    private fun direction(name: String): Direction? = Direction.entries.firstOrNull { it.name == name }

    companion object {
        private const val MAX_BEAUFORT = 12

        /** Keeps what was typed when the screen is rebuilt. */
        fun saver(original: SessionStats): Saver<SessionForm, List<String>> = Saver(
            save = { form -> SessionField.entries.map { form[it] } },
            restore = { SessionForm(original, it) },
        )
    }
}
