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

import java.io.File
import java.io.InputStream
import java.util.concurrent.ConcurrentLinkedQueue

/** Plain folder as a tree, remembering which folders were listed. */
class FileDocumentTree(private val folder: File) : DocumentTree {
    val listed = ConcurrentLinkedQueue<String>()

    override val id: String = folder.path

    override fun root(): DocNode = node(folder)

    override fun list(directory: DocNode): List<DocNode> {
        val file = File(directory.id)
        listed += file.relativeTo(folder).invariantSeparatorsPath
        return file.listFiles().orEmpty().map(::node)
    }

    override fun open(node: DocNode): InputStream = File(node.id).inputStream()

    override fun create(directory: DocNode, name: String, mimeType: String): DocNode =
        node(File(directory.id, name).apply { createNewFile() })

    override fun write(node: DocNode, content: ByteArray) = File(node.id).writeBytes(content)

    private fun node(file: File) =
        DocNode(file.path, file.name, file.isDirectory, file.lastModified(), file.toURI().toString())
}
