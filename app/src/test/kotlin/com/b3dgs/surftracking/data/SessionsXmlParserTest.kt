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
import org.junit.Assert.assertThrows
import org.junit.Test

class SessionsXmlParserTest {
    private fun parse(xml: String) = SessionsXmlParser.parse(xml.byteInputStream())

    @Test
    fun readsSessionsOfEachYearInFileOrder() {
        val sessions = parse(
            """
            <?xml version="1.0" encoding="UTF-8"?>
            <sessions>
              <_2023>
                <session date="12-31" start="09:00" time="1:00" Md="1.0" Mf="2.0" coef="70" Hm="0.5" HM="0.8" P="9"
                         Hdir="_O" Vdir="SE" Bft="1" S="1" Vp="4"/>
              </_2023>
              <_2024>
                <session date="07-14" start="10:30" time="1:30" Md="1.2" Mf="2.4" coef="85" Hm="0.8" HM="1.2" P="11"
                         Hdir="NO" Vdir="_E" Bft="2" S="3" Vp="12"/>
                <session date="07-14" start="18:00" time="0:45" Md="3.1" Mf="2.2" coef="85" Hm="1" HM="1.5" P="12"
                         Hdir="_N" Vdir="SO" Bft="3" S="2" Vp="6"/>
              </_2024>
            </sessions>
            """.trimIndent(),
        )

        assertEquals(
            listOf(2023 to "12-31", 2024 to "7-14", 2024 to "7-14"),
            sessions.map { it.year to "${it.month}-${it.day}" },
        )
        assertEquals(
            SessionStats(
                start = "10:30",
                duration = "1:30",
                durationMinutes = 90,
                tideStart = 1.2,
                tideEnd = 2.4,
                coefficient = "85",
                waveMin = 0.8,
                waveMax = 1.2,
                period = 11.0,
                swell = Direction.NW,
                wind = Direction.E,
                windForce = "2",
                score = 3,
                waves = 12,
            ),
            sessions[1].stats,
        )
        assertEquals(Direction.W, sessions[0].stats.swell)
        assertEquals(Direction.SW, sessions[2].stats.wind)
    }

    @Test
    fun computesWaveEnergyFromHeightAndPeriod() {
        val stats = parse("""<s><_2024><session date="07-14" HM="1.2" P="11"/></_2024></s>""").single().stats

        assertEquals(332, stats.energy)
    }

    @Test
    fun toleratesMissingAndOddValues() {
        val stats = parse("""<s><_2024><session date="7-4" HM="1,5" P="" Hdir="??" S="x"/></_2024></s>""")
            .single().stats

        assertEquals(1.5, stats.waveMax!!, 0.0)
        assertNull(stats.period)
        assertNull(stats.energy)
        assertNull(stats.swell)
        assertNull(stats.score)
        assertEquals("", stats.start)
    }

    @Test
    fun skipsWhatCanNotBeDated() {
        val sessions = parse(
            """<s><notes><session date="01-02"/></notes><_2024><session/><session date="July"/>""" +
                """<session date="01-02"/></_2024></s>""",
        )

        assertEquals(listOf(XmlSession(2024, 1, 2, SessionStats())), sessions)
    }

    @Test
    fun rejectsBrokenFile() {
        assertThrows(InvalidSessionsFileException::class.java) { parse("<sessions><_2024>") }
    }
}
