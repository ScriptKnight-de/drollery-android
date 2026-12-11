package de.scriptknight.drollery.ui

import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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

@OptIn(ExperimentalLayoutApi::class)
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

    Column(Modifier.fillMaxSize().wall()) {
        // the header names the kind only: the title is below, where there is room for all of it
        Header(
            item?.let { stringResource(kindName(it.kind)) }.orEmpty(),
            navigation = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
        )
        if (busy.isNotEmpty()) LinearProgressIndicator(Modifier.fillMaxWidth())
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            if (error.isNotEmpty()) Panel { Text(error, color = MaterialTheme.colorScheme.error) }
            val it = item ?: return@Column

            val shape = if (it.width != null && it.height != null && it.height!! > 0) (it.width!!.toFloat() / it.height!!).coerceIn(0.6f, 2.4f) else 1.6f
            when {
                it.isPicture && it.url != null -> Box(Modifier.fillMaxWidth().sticker()) {
                    AsyncImage(api.absolute(it.url!!), it.title, Modifier.fillMaxWidth().aspectRatio(shape), contentScale = ContentScale.Fit)
                }
                (it.kind == "video" || it.kind == "movie") && it.url != null -> Box(Modifier.fillMaxWidth().sticker(fill = Color.Black)) {
                    Video(api, api.absolute(it.url!!), Modifier.fillMaxWidth().aspectRatio(shape))
                }
                it.cardUrl != null -> Box(Modifier.fillMaxWidth().sticker()) {
                    // an album's cover stays small, so the player and the tracks are on the first screen
                    AsyncImage(api.absolute(it.cardUrl!!), it.title, Modifier.fillMaxWidth().height(200.dp), contentScale = ContentScale.Fit)
                }
            }
            if (it.kind == "audio") Panel { Sound(api, it) }

            Panel {
                Text(it.title, style = MaterialTheme.typography.headlineSmall)
                if (it.description.isNotBlank()) Text(it.description, style = MaterialTheme.typography.bodyLarge)
            }
            if (it.kind == "album") Panel { AlbumTracks(api, it) }

            if (busy.isNotBlank()) Panel { Text(busy) }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (it.url != null) {
                    PrimaryButton(enabled = busy.isEmpty(), onClick = {
                        work(context.getString(R.string.preparing), { context.fetchForSharing(api, it) }) { send ->
                            context.startActivity(Intent.createChooser(send, null))
                        }
                    }) { Text(stringResource(R.string.send_file)) }
                }
                PrimaryButton(enabled = busy.isEmpty(), onClick = { ask = Ask.LINK }) { Text(stringResource(R.string.share_link)) }
                SecondaryButton(onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(api.itemPage(it.id)))) }) { Text(stringResource(R.string.open_browser)) }
                SecondaryButton(onClick = { ask = Ask.EDIT }) { Text(stringResource(R.string.edit)) }
                SecondaryButton(onClick = { ask = Ask.DELETE }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
            }

            if (it.tags.isNotEmpty() || it.aiTags.isNotEmpty()) {
                Panel {
                    if (it.tags.isNotEmpty()) Tags(stringResource(R.string.your_tags), it.tags, mine = true)
                    if (it.aiTags.isNotEmpty()) Tags(stringResource(R.string.ai_tags), it.aiTags, mine = false)
                }
            }
            Facts(it)
            if (it.transcript.isNotBlank()) Transcript(it.transcript)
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

/** Tags as separate labels. Your own are filled with the highlight colour, the AI's only outlined. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Tags(heading: String, tags: List<String>, mine: Boolean) {
    val palette = LocalPalette.current
    Text(heading, style = MaterialTheme.typography.titleMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (tag in tags) {
            Text(
                "#$tag",
                Modifier.clip(stickerShape())
                    .background(if (mine) palette.accent else Color.Transparent)
                    .border(1.5.dp, if (mine) palette.ink else MaterialTheme.colorScheme.outline, stickerShape())
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                color = if (mine) palette.onAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

/** The facts as a table: one per line, name on the left, value on the right. */
@Composable
private fun Facts(item: Item) {
    val context = LocalContext.current
    val facts = buildList {
        add(R.string.fact_type to context.getString(kindName(item.kind)))
        item.duration?.takeIf { item.kind != "image" && it > 0 }?.let { add(R.string.fact_length to clock(it)) }
        if (item.width != null && item.height != null) add(R.string.fact_dimensions to "${item.width} × ${item.height}")
        add(R.string.fact_size to Formatter.formatShortFileSize(context, item.size))
        if (item.originalName.isNotBlank()) add(R.string.fact_file to item.originalName)
    }
    Panel(heading = stringResource(R.string.details)) {
        for ((index, fact) in facts.withIndex()) {
            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(fact.first), Modifier.width(110.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(fact.second, Modifier.weight(1f))
            }
        }
        if (item.sourceUrl.isNotBlank()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text(stringResource(R.string.source), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                item.sourceUrl, Modifier.clickable { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.sourceUrl))) } },
                color = MaterialTheme.colorScheme.primary, textDecoration = TextDecoration.Underline,
            )
        }
    }
}

/** A transcript can be very long: it shows its beginning until asked for the rest. */
@Composable
private fun Transcript(text: String) {
    var open by remember(text) { mutableStateOf(false) }
    Panel(heading = stringResource(R.string.transcript)) {
        Text(text, maxLines = if (open) Int.MAX_VALUE else 5, overflow = TextOverflow.Ellipsis)
        if (text.length > 220) TextButton(onClick = { open = !open }) { Text(stringResource(if (open) R.string.show_less else R.string.show_all)) }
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
        factory = { videoView(it) },
        update = { it.player = player },
        onRelease = { it.player = null },
        modifier = modifier,
    )
}

/** How long the controls of a video stay before they get out of the way. */
internal const val CONTROLS_MILLIS = 2500

/**
 * The picture belongs to the film: the controls show for a moment, go away by themselves, and come and go with a tap.
 * They do not come back on their own while it is paused.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal fun videoView(context: android.content.Context) = PlayerView(context).apply {
    controllerShowTimeoutMs = CONTROLS_MILLIS
    controllerHideOnTouch = true
    controllerAutoShow = false
    setShowPreviousButton(false)             // one film: there is nothing before or after it
    setShowNextButton(false)
    post { showController() }                 // once, so it is clear that there are controls
}
