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

import java.io.IOException
import java.io.InputStream
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

/** A session as declared in the sessions file. */
data class XmlSession(val year: Int, val month: Int, val day: Int, val stats: SessionStats)

/**
 * Reads the sessions file:
 * ```
 * <sessions>
 *   <_2024>
 *     <session date="07-14" start="10:30" time="1:30" Md="1.2" Mf="2.4" coef="85"
 *              Hm="0.8" HM="1.2" P="11" Hdir="NO" Vdir="_E" Bft="2" S="3" Vp="12"/>
 *   </_2024>
 * </sessions>
 * ```
 * Sessions are returned in file order. Entries that cannot be dated are skipped, missing values are tolerated.
 */
object SessionsXmlParser {
    const val FILE_NAME = "sessions.xml"

    @Throws(IOException::class)
    fun parse(input: InputStream): List<XmlSession> {
        val root = try {
            val factory = DocumentBuilderFactory.newInstance()
            runCatching { factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { factory.isExpandEntityReferences = false }
            factory.newDocumentBuilder().parse(input).documentElement
        } catch (e: Exception) {
            throw InvalidSessionsFileException(e)
        }
        val sessions = ArrayList<XmlSession>()
        for (yearElement in root.elements()) {
            val year = yearElement.tagName.filter { it.isDigit() }.toIntOrNull() ?: continue
            for (element in yearElement.elements()) {
                val date = element.getAttribute("date").split('-')
                val month = date.getOrNull(0)?.trim()?.toIntOrNull() ?: continue
                val day = date.getOrNull(1)?.trim()?.toIntOrNull() ?: continue
                sessions += XmlSession(year, month, day, readStats(element))
            }
        }
        return sessions
    }

    private fun readStats(element: Element) = SessionStats(
        start = element.text("start"),
        duration = element.text("time"),
        durationMinutes = parseDurationMinutes(element.text("time")),
        tideStart = element.number("Md"),
        tideEnd = element.number("Mf"),
        coefficient = element.text("coef"),
        waveMin = element.number("Hm"),
        waveMax = element.number("HM"),
        period = element.number("P"),
        swell = Direction.fromCode(element.text("Hdir")),
        wind = Direction.fromCode(element.text("Vdir")),
        windForce = element.text("Bft"),
        score = element.number("S")?.toInt(),
        waves = element.number("Vp")?.toInt(),
    )

    private fun Element.elements(): List<Element> {
        val nodes = childNodes
        return (0 until nodes.length).mapNotNull { nodes.item(it) as? Element }
    }

    private fun Element.text(attribute: String): String = getAttribute(attribute).trim()

    private fun Element.number(attribute: String): Double? = text(attribute).replace(',', '.').toDoubleOrNull()
}
