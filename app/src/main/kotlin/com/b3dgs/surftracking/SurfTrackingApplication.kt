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
package com.b3dgs.surftracking

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.request.crossfade
import com.b3dgs.surftracking.media.ThumbnailFetcher
import com.b3dgs.surftracking.media.ThumbnailKeyer
import com.b3dgs.surftracking.media.ThumbnailStore
import kotlin.concurrent.thread

class SurfTrackingApplication : Application(), SingletonImageLoader.Factory {
    private val thumbnails by lazy { ThumbnailStore(this) }

    override fun onCreate() {
        super.onCreate()
        thread(name = "thumbnails", isDaemon = true, priority = Thread.MIN_PRIORITY) { thumbnails.trim() }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader = ImageLoader.Builder(context)
        .components {
            add(ThumbnailKeyer())
            add(ThumbnailFetcher.Factory(thumbnails))
        }
        .crossfade(true)
        .build()
}
