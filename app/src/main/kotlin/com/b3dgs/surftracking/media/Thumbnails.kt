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
package com.b3dgs.surftracking.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.MediaMetadataRetriever
import android.os.Build
import androidx.core.net.toUri
import androidx.exifinterface.media.ExifInterface
import coil3.ImageLoader
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.SourceFetchResult
import coil3.key.Keyer
import coil3.request.Options
import com.b3dgs.surftracking.data.Media
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlin.math.max
import kotlin.math.min
import okio.FileSystem
import okio.Path.Companion.toOkioPath

/**
 * Small preview of a picture or a video, to give as model to an image request.
 *
 * Previews are made once and kept on the device, as decoding the full size picture or grabbing a video frame is far
 * too slow to fill a grid.
 */
data class Thumbnail(val uri: String, val lastModified: Long, val video: Boolean) {
    constructor(media: Media) : this(media.uri, media.lastModified, media.video)

    val key: String get() = "$uri@$lastModified"
}

class ThumbnailKeyer : Keyer<Thumbnail> {
    override fun key(data: Thumbnail, options: Options): String = data.key
}

class ThumbnailFetcher(private val thumbnail: Thumbnail, private val store: ThumbnailStore) : Fetcher {
    override suspend fun fetch(): FetchResult = SourceFetchResult(
        source = ImageSource(store.get(thumbnail).toOkioPath(), FileSystem.SYSTEM),
        mimeType = "image/jpeg",
        dataSource = DataSource.DISK,
    )

    class Factory(private val store: ThumbnailStore) : Fetcher.Factory<Thumbnail> {
        override fun create(data: Thumbnail, options: Options, imageLoader: ImageLoader): Fetcher =
            ThumbnailFetcher(data, store)
    }
}

/** Creates the previews and keeps them in the cache folder of the application. */
class ThumbnailStore(context: Context) {
    private val context = context.applicationContext
    private val folder = File(this.context.cacheDir, "thumbnails")

    /** Get the preview file, creating it if needed. */
    @Throws(IOException::class)
    fun get(thumbnail: Thumbnail): File {
        val file = File(folder, hash(thumbnail.key) + ".jpg")
        if (file.length() > 0) return file

        val bitmap = (if (thumbnail.video) videoFrame(thumbnail.uri) else picture(thumbnail.uri))
            ?: throw IOException("No preview for ${thumbnail.uri}")
        folder.mkdirs()
        val temporary = File.createTempFile("thumbnail", null, folder)
        try {
            temporary.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, QUALITY, it) }
            if (!temporary.renameTo(file)) throw IOException("Unable to save preview")
        } finally {
            temporary.delete()
            bitmap.recycle()
        }
        return file
    }

    /** Forget the oldest previews when they take too much room, they are made again when needed. */
    fun trim() {
        val files = folder.listFiles()?.map { Triple(it, it.lastModified(), it.length()) } ?: return
        var size = files.sumOf { it.third }
        for ((file, _, length) in files.sortedBy { it.second }) {
            if (size <= MAX_SIZE) break
            if (file.delete()) size -= length
        }
    }

    private fun picture(uri: String): Bitmap? {
        val resolver = context.contentResolver
        val source = uri.toUri()
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(source)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        // Decode at the smallest power of two keeping the short side above the wanted size.
        val options = BitmapFactory.Options()
        options.inSampleSize = Integer.highestOneBit(max(1, min(bounds.outWidth, bounds.outHeight) / SIZE))
        val decoded = resolver.openInputStream(source)?.use { BitmapFactory.decodeStream(it, null, options) }
            ?: return null
        val orientation = runCatching {
            resolver.openInputStream(source)?.use { ExifInterface(it).rotationDegrees }
        }.getOrNull() ?: 0
        return resize(decoded, orientation)
    }

    private fun videoFrame(uri: String): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri.toUri())
            val frame = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(-1, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, SIZE * 2, SIZE * 2)
            } else {
                retriever.getFrameAtTime(-1, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            }
            frame?.let { resize(it, 0) }
        } catch (e: RuntimeException) {
            throw IOException(e)
        } finally {
            retriever.release()
        }
    }

    /** Scale down so that the short side fits the wanted size, applying the picture orientation. */
    private fun resize(bitmap: Bitmap, rotation: Int): Bitmap {
        val scale = min(1f, SIZE.toFloat() / min(bitmap.width, bitmap.height))
        if (scale == 1f && rotation == 0) return bitmap
        val matrix = Matrix().apply {
            postScale(scale, scale)
            postRotate(rotation.toFloat())
        }
        val resized = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (resized !== bitmap) bitmap.recycle()
        return resized
    }

    private fun hash(key: String): String =
        MessageDigest.getInstance("SHA-1").digest(key.toByteArray()).joinToString("") { "%02x".format(it) }

    private companion object {
        /** Short side of the previews, in pixels. */
        const val SIZE = 400
        const val QUALITY = 85

        /** Room the previews may take, in bytes: enough for about ten thousand of them. */
        const val MAX_SIZE = 300L * 1024 * 1024
    }
}
