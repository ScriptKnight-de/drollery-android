package de.scriptknight.drollery.ui

import android.view.LayoutInflater
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import de.scriptknight.drollery.R
import de.scriptknight.drollery.core.Drollery
import kotlinx.coroutines.delay

/**
 * The player of one video or film, streamed from the server with the key. It belongs to the screen, not to the picture,
 * so going to fullscreen and back carries on where it was. Unlike sound (see Audio.kt) it stops when the app is left, and
 * it takes the audio focus, so whatever plays in the background pauses for it.
 */
@OptIn(UnstableApi::class)                       // the HTTP data source is still marked unstable
@Composable
fun rememberVideoPlayer(api: Drollery, url: String): ExoPlayer {
    val context = LocalContext.current
    val player = remember(url) {
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(OkHttpDataSource.Factory(api.http)))
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true)
            .setHandleAudioBecomingNoisy(true)
            .build().apply {
                setMediaItem(MediaItem.fromUri(url))
                prepare()
            }
    }
    DisposableEffect(player) { onDispose { player.release() } }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { player.pause() }
    return player
}

private fun Player.toggle() {
    if (isPlaying) {
        pause()
    } else {
        if (playbackState == Player.STATE_ENDED) seekTo(0)
        play()
    }
}

/** The picture alone: nothing is ever drawn over it. A tap starts and stops it. */
@Composable
fun VideoPicture(player: ExoPlayer, modifier: Modifier) {
    val label = stringResource(R.string.video)
    Box(modifier) {
        AndroidView(
            // a layout, because only there can the player view be told to have no controls of its own and to stay clippable
            factory = { LayoutInflater.from(it).inflate(R.layout.video, null) as PlayerView },
            update = { it.player = player },
            onRelease = { it.player = null },
            modifier = Modifier.matchParentSize(),
        )
        Box(
            Modifier.matchParentSize()
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { player.toggle() }
                .semantics { contentDescription = label },
        )
    }
}

/** Play, a bar to jump around in, the time, and fullscreen: a strip of its own under the picture. */
@Composable
fun VideoControls(player: Player, fullscreen: Boolean, onFullscreen: (() -> Unit)?, modifier: Modifier = Modifier) {
    var playing by remember(player) { mutableStateOf(player.isPlaying) }
    var position by remember(player) { mutableStateOf(player.currentPosition) }
    var length by remember(player) { mutableStateOf(player.duration.coerceAtLeast(0)) }
    var dragging by remember(player) { mutableStateOf<Float?>(null) }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onEvents(source: Player, events: Player.Events) {
                playing = source.isPlaying
                position = source.currentPosition
                length = source.duration.coerceAtLeast(0)
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
    LaunchedEffect(player, playing) {
        while (playing) {
            position = player.currentPosition
            delay(200)
        }
    }

    val tint = if (fullscreen) Color.White else MaterialTheme.colorScheme.onSurface
    Row(modifier.fillMaxWidth().background(if (fullscreen) Color.Black else Color.Transparent).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { player.toggle() }) {
            if (playing) Icon(painterResource(R.drawable.ic_pause), stringResource(R.string.pause), tint = tint)
            else Icon(Icons.Filled.PlayArrow, stringResource(R.string.play), tint = tint)
        }
        val label = stringResource(R.string.position)
        Slider(
            value = dragging ?: if (length > 0) (position.toFloat() / length).coerceIn(0f, 1f) else 0f,
            onValueChange = { dragging = it },
            onValueChangeFinished = {
                dragging?.let { player.seekTo((it * length).toLong()) }
                position = player.currentPosition
                dragging = null
            },
            enabled = length > 0,
            modifier = Modifier.weight(1f).semantics { contentDescription = label },
        )
        Text("${clock(position / 1000.0)} / ${clock(length / 1000.0)}", Modifier.padding(start = 8.dp), color = tint, style = MaterialTheme.typography.labelMedium.tabular())
        if (onFullscreen != null) {
            IconButton(onClick = onFullscreen) {
                Icon(
                    painterResource(if (fullscreen) R.drawable.ic_fullscreen_exit else R.drawable.ic_fullscreen),
                    stringResource(if (fullscreen) R.string.exit_fullscreen else R.string.fullscreen), tint = tint,
                )
            }
        }
    }
}
