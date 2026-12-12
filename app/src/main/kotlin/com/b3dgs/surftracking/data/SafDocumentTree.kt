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
        val uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, documentId)
        return DocNode(documentId, "", true, 0, uri.toString())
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

    override fun create(directory: DocNode, name: String, mimeType: String): DocNode = guarded {
        var uri = DocumentsContract.createDocument(resolver, directory.uri.toUri(), mimeType, name)
            ?: throw IOException("Unable to create $name")
        // Some providers adjust the name to the type they were given.
        if (nameOf(uri) != name) {
            uri = runCatching { DocumentsContract.renameDocument(resolver, uri, name) }.getOrNull() ?: uri
        }
        DocNode(DocumentsContract.getDocumentId(uri), nameOf(uri).orEmpty(), false, 0, uri.toString())
    }

    override fun write(node: DocNode, content: ByteArray) = guarded {
        // "wt": the previous content has to go, which "w" alone does not ensure.
        val output = resolver.openOutputStream(node.uri.toUri(), "wt")
            ?: throw FileNotFoundException("Unable to write ${node.uri}")
        output.use { it.write(content) }
    }

    private fun nameOf(uri: Uri): String? =
        resolver.query(uri, arrayOf(Document.COLUMN_DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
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
