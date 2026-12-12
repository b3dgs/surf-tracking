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

/** A file or a folder inside a [DocumentTree]. */
data class DocNode(
    val id: String,
    val name: String,
    val directory: Boolean,
    val lastModified: Long,
    val uri: String,
)

/** Minimal access to a folder hierarchy, so that reading and changing sessions do not depend on where files live. */
interface DocumentTree {
    /** Identifies the tree, to know which tree a cached snapshot belongs to. */
    val id: String

    fun root(): DocNode

    @Throws(IOException::class)
    fun list(directory: DocNode): List<DocNode>

    @Throws(IOException::class)
    fun open(node: DocNode): InputStream

    /** Create an empty file in a folder. */
    @Throws(IOException::class)
    fun create(directory: DocNode, name: String, mimeType: String): DocNode

    /** Replace the content of a file. */
    @Throws(IOException::class)
    fun write(node: DocNode, content: ByteArray)
}
