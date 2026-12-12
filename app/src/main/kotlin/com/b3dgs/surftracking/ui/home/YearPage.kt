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
package com.b3dgs.surftracking.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.b3dgs.surftracking.R
import com.b3dgs.surftracking.data.MonthSessions
import com.b3dgs.surftracking.data.Session
import com.b3dgs.surftracking.data.YearSessions
import com.b3dgs.surftracking.data.YearSummary
import com.b3dgs.surftracking.media.Thumbnail
import com.b3dgs.surftracking.ui.formatFullDate
import com.b3dgs.surftracking.ui.formatHours
import com.b3dgs.surftracking.ui.formatMonth
import com.b3dgs.surftracking.ui.formatWeekday

/** Sessions of a year, month after month, most recent first. Only what is on screen gets built. */
@Composable
fun YearPage(year: YearSessions, bottomPadding: Dp, onSessionClick: (Session) -> Unit) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 76.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 12.dp, top = 8.dp, end = 12.dp, bottom = bottomPadding + 16.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        item(key = "summary", span = { GridItemSpan(maxLineSpan) }, contentType = "summary") {
            Summary(year.summary)
        }
        year.months.forEach { month ->
            item(key = month.month.toString(), span = { GridItemSpan(maxLineSpan) }, contentType = "month") {
                MonthHeader(month)
            }
            items(month.sessions, key = { it.id }, contentType = { "session" }) { session ->
                SessionTile(session, onClick = { onSessionClick(session) })
            }
        }
    }
}

@Composable
private fun Summary(summary: YearSummary) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(vertical = 14.dp)) {
            SummaryValue(summary.sessions.toString(), stringResource(R.string.summary_sessions))
            if (summary.minutes > 0) {
                SummaryValue(formatHours(summary.minutes), stringResource(R.string.summary_hours))
            }
            if (summary.waves > 0) {
                SummaryValue(summary.waves.toString(), stringResource(R.string.summary_waves))
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.SummaryValue(value: String, label: String) {
    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun MonthHeader(month: MonthSessions) {
    Row(
        Modifier.fillMaxWidth().padding(start = 4.dp, top = 14.dp, end = 4.dp, bottom = 2.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Text(
            formatMonth(month.month),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            pluralStringResource(R.plurals.sessions, month.sessions.size, month.sessions.size),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

/** A session in the calendar: its cover with the day, the score and the wave height. */
@Composable
fun SessionTile(session: Session, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val description = remember(session.id) { formatFullDate(session.date) }
    val weekday = remember(session.id) { formatWeekday(session.date) }
    val thumbnail = session.thumbnail
    val content = if (thumbnail != null) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        modifier
            .aspectRatio(1f)
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .clickable(onClick = onClick)
            .semantics { contentDescription = description },
    ) {
        if (thumbnail != null) {
            AsyncImage(
                model = Thumbnail(thumbnail),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
            Box(Modifier.fillMaxSize().background(Scrim))
        } else {
            Icon(Icons.Rounded.Waves, null, Modifier.align(Alignment.Center).size(24.dp), content.copy(alpha = 0.4f))
        }

        session.stats?.score?.takeIf { it > 0 }?.let { score ->
            Row(Modifier.align(Alignment.TopStart).padding(5.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Star, null, Modifier.size(13.dp), ScoreColor)
                Text(score.toString(), color = content, style = MaterialTheme.typography.labelSmall)
            }
        }
        session.stats?.waveMax?.let { height ->
            WaveLevel(waveLevel(height), content, Modifier.align(Alignment.TopEnd).padding(6.dp))
        }
        Row(
            Modifier.align(Alignment.BottomStart).padding(horizontal = 6.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                session.date.dayOfMonth.toString(),
                modifier = Modifier.alignByBaseline(),
                color = content,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                if (session.count > 1) "$weekday · ${session.index}" else weekday,
                modifier = Modifier.alignByBaseline(),
                color = content,
                maxLines = 1,
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

/** Wave height as a gauge, the higher the waves the more bars are lit. */
@Composable
private fun WaveLevel(level: Int, color: Color, modifier: Modifier = Modifier) {
    Row(modifier.height(12.dp), Arrangement.spacedBy(1.5.dp), Alignment.Bottom) {
        repeat(WAVE_LEVELS.size) { bar ->
            Box(
                Modifier
                    .width(2.5.dp)
                    .fillMaxHeight((bar + 2) / (WAVE_LEVELS.size + 1f))
                    .background(color.copy(alpha = if (bar < level) 1f else 0.35f), RoundedCornerShape(1.dp)),
            )
        }
    }
}

/** Wave heights, in meters, above which one more bar is lit. */
private val WAVE_LEVELS = doubleArrayOf(0.0, 0.5, 0.9, 1.1, 1.3)

internal fun waveLevel(height: Double): Int = WAVE_LEVELS.count { height > it }

private val ScoreColor = Color(0xFFFFC53D)

private val Scrim = Brush.verticalGradient(
    0f to Color.Black.copy(alpha = 0.45f),
    0.35f to Color.Transparent,
    0.55f to Color.Transparent,
    1f to Color.Black.copy(alpha = 0.7f),
)
