package com.music.bitchord.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.model.ROW_ART_PX
import com.music.bitchord.data.model.Song
import com.music.bitchord.ui.icons.BitChordIcons

/** The queue column's header control: opens the stop-after picker, and cancels a chosen track. */
@Composable
internal fun QueueStopAfterControl(
    queue: List<Song>,
    queueIndex: Int,
    stopAfterKey: String?,
    onOpen: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val target = DesktopStopAfter.target(queue, queueIndex, stopAfterKey)
    Row(
        modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier
                .weight(1f)
                .height(28.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(if (target != null) Color.White.copy(alpha = 0.10f) else Color.Transparent)
                .desktopHoverFill(corner = 14.dp)
                .clickable(onClick = onOpen)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Rounded.StopCircle,
                contentDescription = null,
                tint = if (target != null) DesktopAccent else DesktopSecondary,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = target?.let { "Stop after: ${it.title}" } ?: "Stop after…",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (target != null) FontWeight.SemiBold else FontWeight.Normal,
                color = if (target != null) Color.White else DesktopSecondary,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        if (target != null) {
            Spacer(Modifier.width(4.dp))
            DesktopToolbarButton(onClick = onClear, size = 28.dp) {
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = "Cancel stop after",
                    tint = DesktopSecondary,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}

/** Right-click menu for a row in the full player's queue: choose the track to stop after. */
@Composable
internal fun QueueTrackContextMenu(
    stopAfterSelected: Boolean,
    onStopAfter: () -> Unit,
    onCancelStopAfter: () -> Unit,
    onDismiss: () -> Unit,
) {
    DesktopMenuSurface(onDismiss = onDismiss) {
        DesktopMenuRow(
            icon = Icons.Rounded.StopCircle,
            label = "Stop after this track",
            selected = stopAfterSelected,
            onClick = {
                onStopAfter()
                onDismiss()
            },
        )
        if (stopAfterSelected) {
            DesktopMenuDivider()
            DesktopMenuRow(
                icon = Icons.Rounded.Close,
                label = "Cancel stop after",
                onClick = {
                    onCancelStopAfter()
                    onDismiss()
                },
            )
        }
    }
}

/** Picks the track after which playback stops, from the current row to the end of the queue. */
@Composable
internal fun DesktopQueueStopAfterDialog(
    queue: List<Song>,
    queueIndex: Int,
    selectedKey: String?,
    onSelect: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val selectedIndex = DesktopStopAfter.targetIndex(queue, queueIndex, selectedKey)
    DesktopDialogFrame(onDismiss = onDismiss) {
        DialogHeading("Stop after", "Playback stops when the chosen track finishes.")
        if (queue.isEmpty() || queueIndex !in queue.indices) {
            Text(
                "There are no tracks in the queue right now.",
                style = MaterialTheme.typography.bodySmall,
                color = DesktopSecondary,
                modifier = Modifier.padding(horizontal = 22.dp, vertical = 14.dp),
            )
        } else {
            if (selectedIndex != null) {
                StopAfterRow(
                    leading = {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    title = "Cancel stop after",
                    subtitle = "Keep playing past the chosen track",
                    selected = false,
                    onClick = { onSelect(null) },
                )
            }
            DesktopLazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
                contentPadding = PaddingValues(vertical = 4.dp),
            ) {
                items(queue.size - queueIndex) { offset ->
                    val index = queueIndex + offset
                    val song = queue[index]
                    val key = DesktopStopAfter.key(song)
                    StopAfterSongRow(
                        song = song,
                        current = index == queueIndex,
                        selected = index == selectedIndex,
                        onClick = { onSelect(key) },
                    )
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.End,
        ) {
            TextButton(onClick = onDismiss) { Text(DesktopStrings["close", "Close"], color = DesktopSecondary) }
        }
    }
}

@Composable
private fun StopAfterSongRow(
    song: Song,
    current: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val artist = song.artist.ifBlank { "Unknown artist" }
    val subtitle = when {
        current -> "Now playing"
        song.albumName.isNullOrBlank() -> artist
        else -> "$artist • ${song.albumName}"
    }
    StopAfterRow(
        leading = {
            DesktopArtwork(
                song.thumbnailUrl,
                Modifier.size(40.dp).clip(RoundedCornerShape(6.dp)),
                px = ROW_ART_PX,
            )
        },
        title = song.title,
        subtitle = subtitle,
        selected = selected,
        onClick = onClick,
    )
}

@Composable
private fun StopAfterRow(
    leading: @Composable () -> Unit,
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .background(if (selected) Color.White.copy(alpha = 0.08f) else Color.Transparent)
            .desktopHoverFill(corner = 0.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) { leading() }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                color = Color.White,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = DesktopSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (selected) {
            Spacer(Modifier.width(8.dp))
            Icon(
                BitChordIcons.Check,
                contentDescription = "Stop after this track",
                tint = DesktopAccent,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
