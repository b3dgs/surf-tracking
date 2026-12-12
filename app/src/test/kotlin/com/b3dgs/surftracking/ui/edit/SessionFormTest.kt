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

import com.b3dgs.surftracking.data.Direction
import com.b3dgs.surftracking.data.SessionStats
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SessionFormTest {
    private val locale = Locale.getDefault()

    @Before
    fun french() = Locale.setDefault(Locale.FRANCE)

    @After
    fun restore() = Locale.setDefault(locale)

    @Test
    fun keepsWhatIsNotTouched() {
        val original = SessionStats(
            duration = "1h30",
            durationMinutes = 90,
            waveMin = 0.756,
            coefficient = "85",
            swell = Direction.NW,
        )
        val form = SessionForm(original)

        assertEquals("0,76", form[SessionField.WAVE_MIN])
        assertFalse(form.changed)
        assertEquals(original, form.toStats())
    }

    @Test
    fun readsWhatIsTyped() {
        val form = SessionForm(SessionStats(score = 2, wind = Direction.E))
        form[SessionField.START] = "10:30"
        form[SessionField.DURATION] = "1:45"
        form[SessionField.SCORE] = ""
        form[SessionField.WAVES] = " 12 "
        form[SessionField.WAVE_MAX] = "1,5"
        form[SessionField.TIDE_START] = "-0.2"
        form[SessionField.SWELL] = "SW"
        form[SessionField.WIND] = ""
        form[SessionField.WIND_FORCE] = "3"

        assertTrue(form.changed)
        assertTrue(form.valid)
        assertEquals(
            SessionStats(
                start = "10:30",
                duration = "1:45",
                durationMinutes = 105,
                waves = 12,
                waveMax = 1.5,
                tideStart = -0.2,
                swell = Direction.SW,
                windForce = "3",
            ),
            form.toStats(),
        )
    }

    @Test
    fun tellsWhatCanNotBeUnderstood() {
        val form = SessionForm(SessionStats(windForce = "fort"))
        assertTrue(form.valid)

        form[SessionField.WIND_FORCE] = "13"
        form[SessionField.WAVE_MIN] = "-1"
        form[SessionField.PERIOD] = "1.2.3"
        form[SessionField.SCORE] = "2.5"

        assertFalse(form.valid)
        assertEquals(
            listOf(SessionField.SCORE, SessionField.WAVE_MIN, SessionField.PERIOD, SessionField.WIND_FORCE),
            SessionField.entries.filterNot(form::isValid),
        )
    }

    @Test
    fun isRestoredWithWhatWasTyped() {
        val original = SessionStats(score = 2)
        val form = SessionForm(original)
        form[SessionField.SCORE] = "4"
        val restored = SessionForm(original, SessionField.entries.map { form[it] })

        assertTrue(restored.changed)
        assertEquals(4, restored.toStats().score)
    }
}
