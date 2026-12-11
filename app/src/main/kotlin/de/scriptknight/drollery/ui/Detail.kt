package de.scriptknight.drollery.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import de.scriptknight.drollery.R
import de.scriptknight.drollery.core.Drollery
import de.scriptknight.drollery.core.Item
import de.scriptknight.drollery.core.parseTags
import de.scriptknight.drollery.explain
import de.scriptknight.drollery.fetchForSharing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class Ask { NONE, LINK, EDIT, DELETE }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DetailScreen(id: Int, api: Drollery, onBack: () -> Unit, onChanged: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var item by remember(id) { mutableStateOf<Item?>(null) }
    var error by remember(id) { mutableStateOf("") }
    var busy by remember(id) { mutableStateOf("") }
    var ask by remember(id) { mutableStateOf(Ask.NONE) }

    /** Run something that talks to the server, saying what is going on and what went wrong. */
    fun <T> work(message: String, block: () -> T, then: (T) -> Unit) {
        busy = message
        error = ""
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { block() } }
                .onSuccess(then)
                .onFailure { error = context.explain(it) }
            busy = ""
        }
    }

    LaunchedEffect(id) { work(" ", { api.item(id) }) { item = it } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(item?.title.orEmpty(), maxLines = 1) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState())) {
            if (busy.isNotEmpty()) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (error.isNotEmpty()) Text(error, Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error)
            val it = item ?: return@Column

            val shape = if (it.width != null && it.height != null && it.height!! > 0) (it.width!!.toFloat() / it.height!!).coerceIn(0.6f, 2.4f) else 1.6f
            when {
                it.isPicture && it.url != null -> AsyncImage(api.absolute(it.url!!), it.title, Modifier.fillMaxWidth().aspectRatio(shape), contentScale = ContentScale.Fit)
                it.kind == "audio" -> Sound(api, it)
                it.isPlayable && it.url != null -> Video(api, api.absolute(it.url!!), Modifier.fillMaxWidth().aspectRatio(shape))
                // an album's cover stays small, so the player and the tracks are on the first screen
                it.cardUrl != null -> AsyncImage(api.absolute(it.cardUrl!!), it.title, Modifier.fillMaxWidth().then(if (it.kind == "album") Modifier.height(200.dp) else Modifier.aspectRatio(1f)), contentScale = ContentScale.Fit)
            }
            if (it.kind == "album") AlbumTracks(api, it)

            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (busy.isNotBlank()) Text(busy)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (it.url != null) {
                        Button(enabled = busy.isEmpty(), onClick = {
                            work(context.getString(R.string.preparing), { context.fetchForSharing(api, it) }) { send ->
                                context.startActivity(Intent.createChooser(send, null))
                            }
                        }) { Text(stringResource(R.string.send_file)) }
                    }
                    Button(enabled = busy.isEmpty(), onClick = { ask = Ask.LINK }) { Text(stringResource(R.string.share_link)) }
                    OutlinedButton(onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(api.itemPage(it.id)))) }) { Text(stringResource(R.string.open_browser)) }
                    OutlinedButton(onClick = { ask = Ask.EDIT }) { Text(stringResource(R.string.edit)) }
                    TextButton(onClick = { ask = Ask.DELETE }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
                }
                Text(it.title, style = MaterialTheme.typography.titleLarge)
                if (it.description.isNotBlank()) Text(it.description)
                if (it.tags.isNotEmpty()) Text(it.tags.joinToString(" ") { tag -> "#$tag" })
                if (it.aiTags.isNotEmpty()) Section(stringResource(R.string.ai_tags), it.aiTags.joinToString(" ") { tag -> "#$tag" })
                if (it.transcript.isNotBlank()) Section(stringResource(R.string.transcript), it.transcript)
                if (it.sourceUrl.isNotBlank()) Section(stringResource(R.string.source), it.sourceUrl)
            }
        }
    }

    val current = item ?: return
    when (ask) {
        Ask.NONE -> {}
        Ask.LINK -> AlertDialog(
            onDismissRequest = { ask = Ask.NONE },
            title = { Text(stringResource(R.string.link_for)) },
            text = {
                Column {
                    for ((label, seconds) in listOf(R.string.one_hour to 3600, R.string.one_day to 86400, R.string.seven_days to 7 * 86400, R.string.forever to null)) {
                        TextButton(onClick = {
                            ask = Ask.NONE
                            work(" ", { api.share(current.id, seconds) }) { url ->
                                context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, url), null))
                            }
                        }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(label)) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { ask = Ask.NONE }) { Text(stringResource(R.string.cancel)) } },
        )
        Ask.EDIT -> {
            var title by remember { mutableStateOf(current.title) }
            var description by remember { mutableStateOf(current.description) }
            var tags by remember { mutableStateOf(current.tags.joinToString(" ")) }
            AlertDialog(
                onDismissRequest = { ask = Ask.NONE },
                title = { Text(stringResource(R.string.edit)) },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(title, { title = it }, label = { Text(stringResource(R.string.title)) })
                        OutlinedTextField(description, { description = it }, label = { Text(stringResource(R.string.description)) })
                        OutlinedTextField(tags, { tags = it }, label = { Text(stringResource(R.string.tags)) })
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        ask = Ask.NONE
                        work(" ", { api.update(current.id, title = title.trim(), description = description.trim(), tags = parseTags(tags)) }) { item = it; onChanged() }
                    }) { Text(stringResource(R.string.save)) }
                },
                dismissButton = { TextButton(onClick = { ask = Ask.NONE }) { Text(stringResource(R.string.cancel)) } },
            )
        }
        Ask.DELETE -> AlertDialog(
            onDismissRequest = { ask = Ask.NONE },
            text = { Text(stringResource(R.string.delete_ask, current.title)) },
            confirmButton = {
                TextButton(onClick = { ask = Ask.NONE; work(" ", { api.delete(current.id) }) { onChanged(); onBack() } }) {
                    Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { ask = Ask.NONE }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun Section(heading: String, text: String) {
    Column {
        Text(heading, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text)
    }
}

/**
 * A video or film, streamed from the server with the key. Unlike sound (see Audio.kt) it stops when the app is left, and
 * it takes the audio focus, so whatever plays in the background pauses for it.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)      // the HTTP data source is still marked unstable
@Composable
private fun Video(api: Drollery, url: String, modifier: Modifier) {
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
    AndroidView(
        factory = { PlayerView(it).apply { controllerShowTimeoutMs = 0; controllerHideOnTouch = false } },
        update = { it.player = player },
        modifier = modifier,
    )
}
