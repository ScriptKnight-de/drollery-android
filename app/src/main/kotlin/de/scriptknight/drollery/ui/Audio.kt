package de.scriptknight.drollery.ui

import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.LocalTextStyle
import de.scriptknight.drollery.fetchTrackForSharing
import de.scriptknight.drollery.core.Track
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.rememberCoroutineScope
import android.content.Intent
import android.content.ComponentName
import android.net.Uri
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.ui.res.painterResource
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.media3.ui.PlayerView
import de.scriptknight.drollery.PlaybackService
import de.scriptknight.drollery.R
import de.scriptknight.drollery.core.Album
import de.scriptknight.drollery.core.Drollery
import de.scriptknight.drollery.core.Item
import de.scriptknight.drollery.explain
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The remote control of the playback service, or null until it has answered. Leaving the screen does not stop the sound. */
@Composable
internal fun rememberRemote(): Player? {
    val context = LocalContext.current
    var remote by remember { mutableStateOf<Player?>(null) }
    DisposableEffect(Unit) {
        val connecting = MediaController.Builder(context, SessionToken(context, ComponentName(context, PlaybackService::class.java))).buildAsync()
        connecting.addListener({ if (!connecting.isCancelled) remote = runCatching { connecting.get() }.getOrNull() }, ContextCompat.getMainExecutor(context))
        onDispose {
            remote = null
            MediaController.releaseFuture(connecting)
        }
    }
    return remote
}

/** What the service is playing right now. [playing] is true from the tap on, also while the sound is still loading. */
internal data class Now(
    val queue: List<String>, val index: Int, val playing: Boolean,
    val title: String = "", val item: Int = 0, val loaded: Boolean = false,          // loaded: there is something to carry on with
) {
    val current get() = queue.getOrNull(index)
}

private fun Player.now() = Now(
    (0 until mediaItemCount).map { getMediaItemAt(it).mediaId }, currentMediaItemIndex,
    playWhenReady && playbackState != Player.STATE_ENDED,
    currentMediaItem?.mediaMetadata?.title?.toString().orEmpty(), currentMediaItem?.mediaMetadata?.extras?.getInt(ITEM) ?: 0,
    mediaItemCount > 0 && playbackState != Player.STATE_ENDED && playbackState != Player.STATE_IDLE,
)

/** Under this name the id of the item travels with what is played. */
private const val ITEM = "item"

@Composable
internal fun watch(player: Player?): Now {
    var now by remember(player) { mutableStateOf(player?.now() ?: Now(emptyList(), 0, false)) }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onEvents(source: Player, events: Player.Events) {
                now = source.now()
            }
        }
        player?.addListener(listener)
        onDispose { player?.removeListener(listener) }
    }
    return now
}

private fun mediaItem(item: Int, url: String, title: String, artist: String, album: String, cover: String?) = MediaItem.Builder()
    .setMediaId(url)
    .setUri(url)
    .setMediaMetadata(
        MediaMetadata.Builder().setTitle(title).setArtist(artist.ifEmpty { null }).setAlbumTitle(album.ifEmpty { null })
            .setArtworkUri(cover?.let { Uri.parse(it) }).setExtras(Bundle().apply { putInt(ITEM, item) }).build(),
    )
    .build()

private fun Player.start(items: List<MediaItem>, index: Int) {
    setMediaItems(items, index, 0)
    prepare()
    play()
}

/** The controls when the service is playing this, else a button that makes it. Opening a screen interrupts nothing. */
@Composable
private fun NowControls(player: Player?, mine: Boolean, onPlay: () -> Unit) {
    if (player != null && mine) {
        // our own bar, not the video view: that one is a black box where a picture would be
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { player.seekToPreviousMediaItem() }) { Icon(painterResource(R.drawable.ic_previous), stringResource(R.string.previous_track)) }
            Box(Modifier.weight(1f)) { VideoControls(player, fullscreen = false, onFullscreen = null) }
            IconButton(onClick = { player.seekToNextMediaItem() }) { Icon(painterResource(R.drawable.ic_next), stringResource(R.string.next_track)) }
        }
    } else {
        PrimaryButton(onClick = onPlay, enabled = player != null, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.PlayArrow, null)
            Text(stringResource(R.string.play))
        }
    }
}

/** The play button of a sound's card in the library: starts it, pauses it, or carries on with it. */
internal fun Player.playOrPause(item: Int, url: String, title: String, cover: String?) {
    if (currentMediaItem?.mediaId != url) {
        start(listOf(mediaItem(item, url, title, "", "", cover)), 0)
    } else if (playWhenReady && playbackState != Player.STATE_ENDED) {
        pause()
    } else {
        if (playbackState == Player.STATE_ENDED) seekTo(0)
        play()
    }
}

/** A single sound: the big button on a stage of its own colour, as on the web page, and the player's bar under it once it runs. */
@Composable
fun Sound(api: Drollery, item: Item) {
    val url = api.absolute(item.url ?: return)
    val player = rememberRemote()
    val now = watch(player)
    val progress = rememberProgress(player)
    val palette = LocalPalette.current
    val entry = remember(item) { mediaItem(item.id, url, item.title, "", "", item.cardUrl?.let(api::absolute)) }
    val mine = now.queue == listOf(url)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(soundTint(item.id, MaterialTheme.colorScheme.surfaceVariant)).padding(vertical = 28.dp),
            contentAlignment = Alignment.Center,
        ) {
            SoundButton(
                item.id, playing = mine && now.playing, loaded = mine, progress = progress, accent = palette.accent,
                label = stringResource(if (mine && now.playing) R.string.pause_named else R.string.play_named, item.title),
                modifier = Modifier.fillMaxWidth(0.62f).widthIn(max = 240.dp),
            ) { player?.playOrPause(item.id, url, item.title, item.cardUrl?.let(api::absolute)) }
        }
        if (player != null && mine) VideoControls(player, fullscreen = false, onFullscreen = null)      // jump around in it; the ring shows how far it is
    }
}

/** The player and track list of an album or audiobook. Tracks play one after the other; a tap jumps to one. */
@Composable
fun AlbumTracks(api: Drollery, item: Item, onShared: () -> Unit = {}) {
    val context = LocalContext.current
    var album by remember(item.id) { mutableStateOf<Album?>(null) }
    var problem by remember(item.id) { mutableStateOf("") }
    var attempt by remember(item.id) { mutableStateOf(0) }
    var sharing by remember(item.id) { mutableStateOf<Track?>(null) }     // the song whose sharing options are open
    var working by remember(item.id) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(item.id, attempt) {
        problem = ""
        runCatching { withContext(Dispatchers.IO) { api.album(item.id) } }
            .onSuccess { if (it == null) problem = context.getString(R.string.album_old_server) else album = it }
            .onFailure { problem = context.explain(it) }
    }

    if (problem.isNotEmpty()) {
        Column {
            Text(problem, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = { attempt++ }) { Text(stringResource(R.string.retry)) }
        }
    }
    val found = album ?: return
    if (found.tracks.isEmpty()) return

    val queue = remember(found) {
        found.tracks.map { mediaItem(item.id, api.absolute(it.url), it.title, found.artist, item.title, item.cardUrl?.let(api::absolute)) }
    }
    val player = rememberRemote()
    val now = watch(player)
    val mine = now.queue == queue.map { it.mediaId }

    NowControls(player, mine) { player?.start(queue, 0) }
    Column {
        Text(
            stringResource(if (found.audiobook) R.string.chapters else R.string.tracks) + if (found.artist.isNotEmpty()) " · ${found.artist}" else "",
            Modifier.padding(horizontal = 8.dp, vertical = 4.dp), style = MaterialTheme.typography.titleMedium,
        )
        found.tracks.forEachIndexed { index, track ->
            val active = mine && index == now.index
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                    .background(if (active) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                    .selectable(selected = active, enabled = player != null) {
                        val remote = player ?: return@selectable
                        if (mine) {
                            remote.seekTo(index, 0)
                            remote.play()
                        } else {
                            remote.start(queue, index)
                        }
                    }
                    .heightIn(min = 56.dp).padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("${track.position}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(track.title, Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                track.duration?.let { Text(clock(it), color = MaterialTheme.colorScheme.onSurfaceVariant, style = LocalTextStyle.current.tabular()) }
                IconButton(onClick = { sharing = track }) { Icon(painterResource(R.drawable.ic_share), stringResource(R.string.share_song, track.title)) }
            }
        }
    }

    sharing?.let { track ->
        StickerDialog(
            onDismissRequest = { if (!working) sharing = null },
            title = { Text(track.title) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton(enabled = !working, modifier = Modifier.fillMaxWidth(), onClick = {
                        working = true
                        scope.launch {
                            runCatching { withContext(Dispatchers.IO) { context.fetchTrackForSharing(api, track) } }
                                .onSuccess { sharing = null; context.startActivity(Intent.createChooser(it, null)) }
                                .onFailure { sharing = null; problem = context.explain(it) }
                            working = false
                        }
                    }) { Text(stringResource(if (working) R.string.preparing else R.string.send_file)) }
                    Text(stringResource(R.string.link_for), Modifier.padding(start = 12.dp, top = 8.dp), style = MaterialTheme.typography.labelLarge)
                    for ((label, seconds) in listOf(R.string.one_hour to 3600, R.string.one_day to 86400, R.string.seven_days to 7 * 86400, R.string.forever to null)) {
                        SecondaryButton(enabled = !working, modifier = Modifier.fillMaxWidth(), onClick = {
                            working = true
                            scope.launch {
                                runCatching { withContext(Dispatchers.IO) { api.share(item.id, seconds, track.id) } }
                                    .onSuccess { url ->
                                        sharing = null
                                        onShared()
                                        context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, url), null))
                                    }
                                    .onFailure { sharing = null; problem = context.explain(it) }
                                working = false
                            }
                        }) { Text(stringResource(label)) }
                    }
                }
            },
            confirmButton = { SecondaryButton(enabled = !working, onClick = { sharing = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** 72 -> "1:12", 3725 -> "1:02:05". */
internal fun clock(seconds: Double): String {
    val total = seconds.toInt()
    val h = total / 3600
    val rest = "%02d".format(total % 60)
    return if (h > 0) "$h:%02d:$rest".format(total % 3600 / 60) else "${total / 60}:$rest"
}
