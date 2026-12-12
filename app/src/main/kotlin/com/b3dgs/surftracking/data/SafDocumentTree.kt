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

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import androidx.core.net.toUri
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream

/** Folder picked by the user with the system folder picker. */
class SafDocumentTree(context: Context, private val treeUri: Uri) : DocumentTree {
    private val resolver = context.contentResolver

    override val id: String = treeUri.toString()

    override fun root(): DocNode {
        val documentId = DocumentsContract.getTreeDocumentId(treeUri)
        return DocNode(documentId, "", true, 0, DocumentsContract.buildDocumentUriUsingTree(treeUri, documentId).toString())
    }

    override fun list(directory: DocNode): List<DocNode> = guarded {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, directory.id)
        val cursor = resolver.query(children, PROJECTION, null, null, null)
            ?: throw FileNotFoundException("Unable to list ${directory.uri}")
        cursor.use {
            val nodes = ArrayList<DocNode>(it.count)
            while (it.moveToNext()) {
                val documentId = it.getString(0)
                nodes += DocNode(
                    id = documentId,
                    name = it.getString(1).orEmpty(),
                    directory = it.getString(2) == Document.MIME_TYPE_DIR,
                    lastModified = if (it.isNull(3)) 0 else it.getLong(3),
                    uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, documentId).toString(),
                )
            }
            nodes
        }
    }

    override fun open(node: DocNode): InputStream = guarded {
        resolver.openInputStream(node.uri.toUri()) ?: throw FileNotFoundException("Unable to open ${node.uri}")
    }

    /** Providers report a lost permission or a removed storage with runtime exceptions. */
    private inline fun <T> guarded(block: () -> T): T = try {
        block()
    } catch (e: IOException) {
        throw e
    } catch (e: RuntimeException) {
        throw IOException(e)
    }

    private companion object {
        val PROJECTION = arrayOf(
            Document.COLUMN_DOCUMENT_ID,
            Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_MIME_TYPE,
            Document.COLUMN_LAST_MODIFIED,
        )
    }
}
