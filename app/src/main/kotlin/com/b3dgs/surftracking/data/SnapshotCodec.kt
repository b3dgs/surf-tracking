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

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/**
 * Stores a [LibrarySnapshot] in a compact binary form.
 *
 * Reading it back is what stands between starting the application and seeing the sessions, so it has to be quick
 * even with thousands of pictures: plain fields in a fixed order, and the part shared by the addresses of the
 * pictures of a folder written only once.
 */
object SnapshotCodec {
    private const val MAGIC = 0x53524601 // "SRF" + format version

    @Throws(IOException::class)
    fun write(snapshot: LibrarySnapshot, output: OutputStream) {
        val data = DataOutputStream(output)
        data.writeInt(MAGIC)
        data.writeUTF(snapshot.root)
        data.writeLong(snapshot.xmlModified)

        data.writeInt(snapshot.xmlSessions.size)
        for (session in snapshot.xmlSessions) {
            data.writeInt(session.year)
            data.writeByte(session.month)
            data.writeByte(session.day)
            with(session.stats) {
                data.writeUTF(start)
                data.writeUTF(duration)
                data.writeInt(durationMinutes ?: NO_INT)
                data.writeDouble(tideStart ?: Double.NaN)
                data.writeDouble(tideEnd ?: Double.NaN)
                data.writeUTF(coefficient)
                data.writeDouble(waveMin ?: Double.NaN)
                data.writeDouble(waveMax ?: Double.NaN)
                data.writeDouble(period ?: Double.NaN)
                data.writeByte(swell?.ordinal ?: NO_DIRECTION)
                data.writeByte(wind?.ordinal ?: NO_DIRECTION)
                data.writeUTF(windForce)
                data.writeInt(score ?: NO_INT)
                data.writeInt(waves ?: NO_INT)
            }
        }

        data.writeInt(snapshot.folders.size)
        for ((key, folder) in snapshot.folders) {
            val prefix = folder.media.map { it.uri }
                .reduceOrNull { common, uri -> common.commonPrefixWith(uri) }.orEmpty()
            data.writeUTF(key)
            data.writeLong(folder.lastModified)
            data.writeUTF(folder.thumbnail.orEmpty())
            data.writeUTF(prefix)
            data.writeInt(folder.media.size)
            for (media in folder.media) {
                data.writeUTF(media.name)
                data.writeUTF(media.uri.substring(prefix.length))
                data.writeBoolean(media.video)
                data.writeLong(media.lastModified)
            }
        }
        data.flush()
    }

    /** @return the snapshot, or `null` if it was written in another format. */
    @Throws(IOException::class)
    fun read(input: InputStream): LibrarySnapshot? {
        val data = DataInputStream(input)
        if (data.readInt() != MAGIC) return null
        val root = data.readUTF()
        val xmlModified = data.readLong()

        val directions = Direction.entries
        val sessions = List(data.readInt()) {
            XmlSession(
                year = data.readInt(),
                month = data.readByte().toInt(),
                day = data.readByte().toInt(),
                stats = SessionStats(
                    start = data.readUTF(),
                    duration = data.readUTF(),
                    durationMinutes = data.readInt().takeIf { it != NO_INT },
                    tideStart = data.readDouble().takeIf { !it.isNaN() },
                    tideEnd = data.readDouble().takeIf { !it.isNaN() },
                    coefficient = data.readUTF(),
                    waveMin = data.readDouble().takeIf { !it.isNaN() },
                    waveMax = data.readDouble().takeIf { !it.isNaN() },
                    period = data.readDouble().takeIf { !it.isNaN() },
                    swell = directions.getOrNull(data.readByte().toInt()),
                    wind = directions.getOrNull(data.readByte().toInt()),
                    windForce = data.readUTF(),
                    score = data.readInt().takeIf { it != NO_INT },
                    waves = data.readInt().takeIf { it != NO_INT },
                ),
            )
        }

        val count = data.readInt()
        val folders = HashMap<String, DayFolder>(count * 2)
        repeat(count) {
            val key = data.readUTF()
            val lastModified = data.readLong()
            val thumbnail = data.readUTF().takeIf(String::isNotEmpty)
            val prefix = data.readUTF()
            val media = List(data.readInt()) {
                Media(
                    name = data.readUTF(),
                    uri = prefix + data.readUTF(),
                    video = data.readBoolean(),
                    lastModified = data.readLong(),
                )
            }
            folders[key] = DayFolder(lastModified, media, thumbnail)
        }
        return LibrarySnapshot(root, xmlModified, sessions, folders)
    }

    private const val NO_INT = Int.MIN_VALUE
    private const val NO_DIRECTION = -1
}
