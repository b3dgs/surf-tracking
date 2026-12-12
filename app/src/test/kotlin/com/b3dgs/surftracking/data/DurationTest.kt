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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DurationTest {
    @Test
    fun understandsUsualNotations() {
        assertEquals(90, parseDurationMinutes("1:30"))
        assertEquals(90, parseDurationMinutes("1h30"))
        assertEquals(90, parseDurationMinutes(" 1 h 30 min "))
        assertEquals(120, parseDurationMinutes("2h"))
        assertEquals(45, parseDurationMinutes("0:45"))
        assertEquals(45, parseDurationMinutes("45min"))
        assertEquals(45, parseDurationMinutes("45'"))
    }

    @Test
    fun readsBareNumberAsHoursWhenSmallAndMinutesOtherwise() {
        assertEquals(120, parseDurationMinutes("2"))
        assertEquals(90, parseDurationMinutes("1.5"))
        assertEquals(90, parseDurationMinutes("1,5"))
        assertEquals(75, parseDurationMinutes("75"))
    }

    @Test
    fun givesUpOnAnythingElse() {
        assertNull(parseDurationMinutes(""))
        assertNull(parseDurationMinutes("long"))
    }
}
