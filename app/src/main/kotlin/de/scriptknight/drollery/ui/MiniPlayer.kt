package de.scriptknight.drollery.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.scriptknight.drollery.R

/**
 * What the playback service is playing, with its controls, so an album can be run from any screen. A tap on the title
 * opens the item it comes from; on that item's own screen ([hidden]) the bar is not shown.
 */
@Composable
fun MiniPlayer(hidden: Int, queuesOnly: Boolean, onOpen: (Int) -> Unit) {
    val player = rememberRemote() ?: return
    val now = watch(player)
    if (!now.loaded || (now.item != 0 && now.item == hidden) || (queuesOnly && now.queue.size < 2)) return
    val open = stringResource(R.string.open_playing, now.title)
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 10.dp)
            .sticker().padding(start = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            now.title,
            Modifier.weight(1f).clickable(enabled = now.item != 0, onClickLabel = open) { onOpen(now.item) }.heightIn(min = 48.dp).padding(vertical = 12.dp),
            maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface,
        )
        val several = now.queue.size > 1
        if (several) IconButton(onClick = { player.seekToPreviousMediaItem() }) { Icon(painterResource(R.drawable.ic_previous), stringResource(R.string.previous_track)) }
        IconButton(onClick = { if (now.playing) player.pause() else player.play() }) {
            if (now.playing) Icon(painterResource(R.drawable.ic_pause), stringResource(R.string.pause))
            else Icon(Icons.Filled.PlayArrow, stringResource(R.string.play))
        }
        if (several) IconButton(onClick = { player.seekToNextMediaItem() }) { Icon(painterResource(R.drawable.ic_next), stringResource(R.string.next_track)) }
        IconButton(onClick = { player.stop(); player.clearMediaItems() }) { Icon(Icons.Filled.Close, stringResource(R.string.stop_playback)) }
    }
}
