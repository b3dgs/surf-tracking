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

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SnapshotCodecTest {
    private fun roundTrip(snapshot: LibrarySnapshot): LibrarySnapshot? {
        val bytes = ByteArrayOutputStream().also { SnapshotCodec.write(snapshot, it) }.toByteArray()
        return SnapshotCodec.read(ByteArrayInputStream(bytes))
    }

    @Test
    fun readsBackWhatWasWritten() {
        val snapshot = LibrarySnapshot(
            root = "content://tree/primary%3ASurf",
            xmlModified = 1234,
            xmlSessions = listOf(
                XmlSession(
                    2024, 7, 14,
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
                        wind = Direction.N,
                        windForce = "2",
                        score = 0,
                        waves = 12,
                    ),
                ),
                XmlSession(2023, 12, 31, SessionStats()),
            ),
            folders = mapOf(
                "2024-7-14" to DayFolder(
                    lastModified = 99,
                    media = listOf(
                        Media("été.jpg", "content://tree/document/2024%2F07%2F14%2F%C3%A9t%C3%A9.jpg", false, 5),
                        Media("clip.mp4", "content://tree/document/2024%2F07%2F14%2Fclip.mp4", true, 6),
                    ),
                    thumbnail = "clip.mp4",
                ),
                "2024-7-20#2" to DayFolder(7, listOf(Media("a.jpg", "file:///a.jpg", false)), null),
                "2024-7-21" to DayFolder(0, emptyList(), null),
            ),
        )

        assertEquals(snapshot, roundTrip(snapshot))
    }

    @Test
    fun readsBackNothing() {
        val snapshot = LibrarySnapshot(root = "root")

        assertEquals(snapshot, roundTrip(snapshot))
    }

    @Test
    fun refusesAnotherFormat() {
        assertNull(SnapshotCodec.read(ByteArrayInputStream(ByteArray(64))))
    }
}
