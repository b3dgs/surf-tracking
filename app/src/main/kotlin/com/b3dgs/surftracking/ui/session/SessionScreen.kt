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
package com.b3dgs.surftracking.ui.session

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Height
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Surfing
import androidx.compose.material.icons.rounded.Timelapse
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Water
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.b3dgs.surftracking.R
import com.b3dgs.surftracking.data.Direction
import com.b3dgs.surftracking.data.Media
import com.b3dgs.surftracking.data.Session
import com.b3dgs.surftracking.data.SessionStats
import com.b3dgs.surftracking.media.Thumbnail
import com.b3dgs.surftracking.ui.formatFullDate
import com.b3dgs.surftracking.ui.formatNumber
import com.b3dgs.surftracking.ui.label

/** A session: its stats, then its pictures and videos, and a button to change its stats. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionScreen(
    session: Session,
    hasLocation: Boolean,
    onBack: () -> Unit,
    onShowMap: () -> Unit,
    onEdit: () -> Unit,
    onMediaClick: (Int) -> Unit,
) {
    Scaffold(
        floatingActionButton = {
            FloatingActionButton(onClick = onEdit) {
                Icon(Icons.Rounded.Edit, stringResource(R.string.edit_session))
            }
        },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            remember(session.id) { formatFullDate(session.date) },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleLarge,
                        )
                        if (session.count > 1) {
                            Text(
                                stringResource(R.string.session_of, session.index, session.count),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back))
                    }
                },
                actions = {
                    if (hasLocation) {
                        IconButton(onClick = onShowMap) {
                            Icon(Icons.Rounded.Place, stringResource(R.string.show_on_map))
                        }
                    }
                },
            )
        },
    ) { padding ->
        val direction = LocalLayoutDirection.current
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 104.dp),
            modifier = Modifier.fillMaxSize().padding(
                start = padding.calculateStartPadding(direction),
                top = padding.calculateTopPadding(),
                end = padding.calculateEndPadding(direction),
            ),
            contentPadding = PaddingValues(
                start = 12.dp,
                top = 4.dp,
                end = 12.dp,
                // Room to scroll the last pictures clear of the edit button.
                bottom = padding.calculateBottomPadding() + 88.dp,
            ),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            session.stats?.let { stats ->
                item(key = "stats", span = { GridItemSpan(maxLineSpan) }, contentType = "stats") {
                    Stats(stats, Modifier.padding(bottom = 8.dp))
                }
            }
            if (session.media.isEmpty()) {
                item(key = "empty", span = { GridItemSpan(maxLineSpan) }, contentType = "empty") {
                    Text(
                        stringResource(R.string.no_media),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            itemsIndexed(
                session.media,
                key = { _, media -> media.uri },
                contentType = { _, _ -> "media" },
            ) { index, media ->
                MediaTile(media, onClick = { onMediaClick(index) })
            }
        }
    }
}

@Composable
private fun MediaTile(media: Media, onClick: () -> Unit) {
    Box(
        Modifier
            .aspectRatio(1f)
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .clickable(onClick = onClick),
    ) {
        AsyncImage(
            model = Thumbnail(media),
            contentDescription = stringResource(if (media.video) R.string.video else R.string.picture),
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
        )
        if (media.video) {
            Icon(
                Icons.Rounded.PlayArrow,
                contentDescription = null,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(36.dp)
                    .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                    .padding(4.dp),
                tint = Color.White,
            )
        }
    }
}

private class Stat(val icon: ImageVector, val label: Int, val value: String, val direction: Direction? = null)

@Composable
private fun Stats(stats: SessionStats, modifier: Modifier = Modifier) {
    val values = statsOf(stats)
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val columns = (maxWidth / 112.dp).toInt().coerceIn(2, 6)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            values.chunked(columns).forEach { row ->
                Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { StatCard(it, Modifier.weight(1f).fillMaxHeight()) }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun StatCard(stat: Stat, modifier: Modifier = Modifier) {
    Surface(modifier, MaterialTheme.shapes.medium, MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), Arrangement.spacedBy(4.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(stat.icon, null, Modifier.size(16.dp), MaterialTheme.colorScheme.primary)
                Text(
                    stringResource(stat.label),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                if (stat.direction != null) {
                    // Directions tell where it comes from, the arrow shows where it goes.
                    Icon(Icons.Rounded.Navigation, null, Modifier.size(16.dp).rotate(stat.direction.degrees + 180f))
                }
                Text(stat.value, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
private fun statsOf(stats: SessionStats): List<Stat> = buildList {
    if (stats.start.isNotEmpty()) add(Stat(Icons.Rounded.Schedule, R.string.stat_start, stats.start))
    if (stats.duration.isNotEmpty()) add(Stat(Icons.Rounded.Timer, R.string.stat_duration, stats.duration))
    stats.score?.let { add(Stat(Icons.Rounded.Star, R.string.stat_score, it.toString())) }
    stats.waves?.let { add(Stat(Icons.Rounded.Surfing, R.string.stat_waves, it.toString())) }
    val waveMin = stats.waveMin
    val waveMax = stats.waveMax
    when {
        waveMin != null && waveMax != null && waveMin != waveMax -> add(
            Stat(
                Icons.Rounded.Height,
                R.string.stat_height,
                stringResource(R.string.value_meters_range, formatNumber(waveMin), formatNumber(waveMax)),
            ),
        )

        waveMin != null || waveMax != null -> add(
            Stat(
                Icons.Rounded.Height,
                R.string.stat_height,
                stringResource(R.string.value_meters, formatNumber((waveMax ?: waveMin)!!)),
            ),
        )
    }
    stats.period?.let {
        val seconds = stringResource(R.string.value_seconds, formatNumber(it))
        add(Stat(Icons.Rounded.Timelapse, R.string.stat_period, seconds))
    }
    stats.energy?.let { add(Stat(Icons.Rounded.Bolt, R.string.stat_energy, stringResource(R.string.value_energy, it))) }
    stats.swell?.let { add(Stat(Icons.Rounded.Waves, R.string.stat_swell, stringResource(it.label), it)) }
    val wind = stats.wind
    when {
        wind != null && stats.windForce.isNotEmpty() -> add(
            Stat(
                Icons.Rounded.Air,
                R.string.stat_wind,
                stringResource(R.string.value_wind, stringResource(wind.label), stats.windForce),
                wind,
            ),
        )

        wind != null -> add(Stat(Icons.Rounded.Air, R.string.stat_wind, stringResource(wind.label), wind))
        stats.windForce.isNotEmpty() -> add(
            Stat(Icons.Rounded.Air, R.string.stat_wind, stringResource(R.string.value_beaufort, stats.windForce)),
        )
    }
    val tideStart = stats.tideStart
    val tideEnd = stats.tideEnd
    if (tideStart != null && tideEnd != null) {
        add(
            Stat(
                Icons.Rounded.Water,
                R.string.stat_tide,
                stringResource(R.string.value_tide, formatNumber(tideStart), formatNumber(tideEnd)),
            ),
        )
    }
    if (stats.coefficient.isNotEmpty()) add(Stat(Icons.Rounded.Speed, R.string.stat_coefficient, stats.coefficient))
}
