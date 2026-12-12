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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class SessionsXmlEditorTest {
    private val july14 = LocalDate.of(2024, 7, 14)

    private fun stats(text: String, date: LocalDate, slot: Int): SessionStats = SessionsXmlParser.parse(text)
        .filter { it.year == date.year && it.month == date.monthValue && it.day == date.dayOfMonth }[slot - 1].stats

    @Test
    fun changesOnlyTheValuesThatDiffer() {
        val text = """
            <?xml version="1.0" encoding="UTF-8"?>
            <!-- My sessions -->
            <sessions>
              <_2024>
                <session date="07-13" time="2h" S="1"/>
                <session date="07-14" start="10:30" time="1h30" spot='Hossegor'
                         Hm="0,80" HM="1.20" P="11" S="3"/> <!-- best one -->
              </_2024>
            </sessions>
        """.trimIndent()
        val changed = SessionsXmlEditor.save(text, july14, 1, stats(text, july14, 1).copy(waveMax = 1.5, score = 4))

        assertEquals(text.replace("HM=\"1.20\"", "HM=\"1.5\"").replace("S=\"3\"", "S=\"4\""), changed)
    }

    @Test
    fun leavesTheFileUntouchedWhenNothingChanges() {
        val text = "<s><_2024><session time=\"1h30\" Hm=\"0,80\" date=\"7-14\" Hdir=\"nw\"></session></_2024></s>"

        assertEquals(text, SessionsXmlEditor.save(text, july14, 1, stats(text, july14, 1)))
    }

    @Test
    fun addsAndRemovesValuesWhereTheyBelong() {
        val text = "<s><_2024><session date=\"07-14\" time=\"1:30\" P=\"11\" Vp=\"12\" note=\"x\"/></_2024></s>"
        val wanted = stats(text, july14, 1).copy(start = "10:30", period = null, swell = Direction.NW, windForce = "2")

        assertEquals(
            "<s><_2024><session date=\"07-14\" start=\"10:30\" time=\"1:30\" Hdir=\"NO\" Bft=\"2\" Vp=\"12\" " +
                "note=\"x\"/></_2024></s>",
            SessionsXmlEditor.save(text, july14, 1, wanted),
        )
    }

    @Test
    fun changesTheRightSessionOfTheDay() {
        val text = """
            <sessions>
              <_2024>
                <session date="07-14" S="1"/>
                <session date="07-15" S="5"/>
                <session date="07-14" S="2"/>
              </_2024>
            </sessions>
        """.trimIndent()

        assertEquals(
            text.replace("S=\"2\"", "S=\"3\" Vp=\"8\""),
            SessionsXmlEditor.save(text, july14, 2, SessionStats(score = 3, waves = 8)),
        )
    }

    @Test
    fun addsSessionAfterTheLastOneUpToItsDay() {
        val text = "<sessions>\r\n\t<_2024>\r\n\t\t<session date=\"07-10\"/>\r\n" +
            "\t\t<session date=\"07-20\"/>\r\n\t</_2024>\r\n</sessions>\r\n"
        val stats = SessionStats(start = "10:30", duration = "1:30", waveMax = 1.25)
        val changed = SessionsXmlEditor.save(text, july14, 1, stats)

        assertEquals(
            text.replace(
                "<session date=\"07-10\"/>\r\n",
                "<session date=\"07-10\"/>\r\n" +
                    "\t\t<session date=\"07-14\" start=\"10:30\" time=\"1:30\" HM=\"1.25\"/>\r\n",
            ),
            changed,
        )
    }

    @Test
    fun addsSessionBeforeTheFirstOneWhenItIsEarlier() {
        val text = "<sessions>\n  <_2024>\n    <session date=\"08-01\"/>\n  </_2024>\n</sessions>\n"

        assertEquals(
            "<sessions>\n  <_2024>\n    <session date=\"07-14\" S=\"2\"/>\n    <session date=\"08-01\"/>\n" +
                "  </_2024>\n</sessions>\n",
            SessionsXmlEditor.save(text, july14, 1, SessionStats(score = 2)),
        )
    }

    @Test
    fun addsSessionsWithoutStatsUpToTheWantedPosition() {
        val text = "<sessions>\n  <_2024>\n    <session date=\"07-14\" S=\"1\"/>\n  </_2024>\n</sessions>\n"

        assertEquals(
            "<sessions>\n  <_2024>\n    <session date=\"07-14\" S=\"1\"/>\n    <session date=\"07-14\"/>\n" +
                "    <session date=\"07-14\" S=\"3\"/>\n  </_2024>\n</sessions>\n",
            SessionsXmlEditor.save(text, july14, 3, SessionStats(score = 3)),
        )
    }

    @Test
    fun addsMissingYearInTheOrderOfTheFile() {
        val ascending =
            "<sessions>\n  <_2023>\n    <s date=\"01-02\"/>\n  </_2023>\n  <_2025>\n  </_2025>\n</sessions>\n"
        val descending =
            "<sessions>\n  <_2025>\n  </_2025>\n  <_2023>\n    <s date=\"01-02\"/>\n  </_2023>\n</sessions>\n"
        val year = "  <_2024>\n    <s date=\"07-14\" S=\"2\"/>\n  </_2024>\n"

        assertEquals(
            ascending.replace("  <_2025>", "$year  <_2025>"),
            SessionsXmlEditor.save(ascending, july14, 1, SessionStats(score = 2)),
        )
        assertEquals(
            descending.replace("  <_2023>", "$year  <_2023>"),
            SessionsXmlEditor.save(descending, july14, 1, SessionStats(score = 2)),
        )
    }

    @Test
    fun createsTheFileWhenThereIsNone() {
        val expected = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<sessions>\n  <_2024>\n" +
            "    <session date=\"07-14\" start=\"10:30\" Hdir=\"_O\" Vdir=\"SE\"/>\n  </_2024>\n</sessions>\n"
        val wanted = SessionStats(start = "10:30", swell = Direction.W, wind = Direction.SE)

        assertEquals(expected, SessionsXmlEditor.save(null, july14, 1, wanted))
        assertEquals(expected, SessionsXmlEditor.save(" \n", july14, 1, wanted))
    }

    @Test
    fun fillsEmptyElements() {
        assertEquals(
            "<sessions>\n  <_2024>\n    <session date=\"07-14\"/>\n  </_2024>\n</sessions>",
            SessionsXmlEditor.save("<sessions/>", july14, 1, SessionStats()),
        )
        assertEquals(
            "<sessions>\n  <_2024>\n    <session date=\"07-14\"/>\n  </_2024>\n</sessions>",
            SessionsXmlEditor.save("<sessions>\n  <_2024 />\n</sessions>", july14, 1, SessionStats()),
        )
        assertEquals(
            "<sessions><_2024>\n  <session date=\"07-14\"/>\n</_2024></sessions>",
            SessionsXmlEditor.save("<sessions><_2024></_2024></sessions>", july14, 1, SessionStats()),
        )
    }

    @Test
    fun escapesValues() {
        val changed = SessionsXmlEditor.save("<s><_2024/></s>", july14, 1, SessionStats(start = "<\"10&30'>"))

        assertEquals("<\"10&30'>", stats(changed, july14, 1).start)
    }

    @Test
    fun removesSessionWithItsLine() {
        val text = "<sessions>\n  <_2024>\n    <session date=\"07-13\"/>\n    <session date=\"07-14\" S=\"1\">\n" +
            "    </session>  \n    <session date=\"07-15\"/>\n  </_2024>\n</sessions>\n"

        assertEquals(
            "<sessions>\n  <_2024>\n    <session date=\"07-13\"/>\n    <session date=\"07-15\"/>\n" +
                "  </_2024>\n</sessions>\n",
            SessionsXmlEditor.delete(text, july14, 1, keepSlot = false),
        )
        assertEquals(
            "<s><_2024><session date=\"07-15\"/></_2024></s>",
            SessionsXmlEditor.delete(
                "<s><_2024><session date=\"07-14\"/><session date=\"07-15\"/></_2024></s>",
                july14,
                1,
                false,
            ),
        )
    }

    @Test
    fun keepsThePlaceOfRemovedSessionWhenAsked() {
        val text =
            "<s><_2024>\n<session S=\"1\" date='7-14' Vp=\"3\"/>\n<session date=\"07-14\" S=\"2\"/>\n</_2024></s>"

        assertEquals(
            "<s><_2024>\n<session date='7-14'/>\n<session date=\"07-14\" S=\"2\"/>\n</_2024></s>",
            SessionsXmlEditor.delete(text, july14, 1, keepSlot = true),
        )
    }

    @Test
    fun rejectsWhatCanNotBeChanged() {
        assertThrows(InvalidSessionsFileException::class.java) {
            SessionsXmlEditor.save("<sessions><_2024>", july14, 1, SessionStats())
        }
        assertThrows(java.io.IOException::class.java) {
            SessionsXmlEditor.delete("<s><_2024><session date=\"07-14\"/></_2024></s>", july14, 2, false)
        }
    }
}
