package de.scriptknight.drollery.ui

import de.scriptknight.drollery.core.canUndoDelete
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import de.scriptknight.drollery.core.webPage
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
import android.widget.Toast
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.res.painterResource
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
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

private enum class Ask { NONE, LINK, EDIT, DELETE, BOARD, PEOPLE, LOOKUP, CARD, CUT }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DetailScreen(
    id: Int, api: Drollery, onBack: () -> Unit, onChanged: () -> Unit,
    known: Item? = null, onDeleted: (title: String, undo: String?) -> Unit = { _, _ -> }, onFullscreen: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // what the library already knows shows at once; actions wait for the whole item, which alone lists the people
    var item by remember(id) { mutableStateOf(known) }
    var whole by remember(id) { mutableStateOf(false) }
    var undoable by remember(id) { mutableStateOf(false) }        // until the server says so, deleting counts as for good
    var removedTag by remember(id) { mutableStateOf<String?>(null) }
    var menu by remember(id) { mutableStateOf(false) }
    val saving = remember(id) { Mutex() }                        // tag changes reach the server in the order they were made
    var error by remember(id) { mutableStateOf("") }
    var busy by remember(id) { mutableStateOf("") }
    var ask by remember(id) { mutableStateOf(Ask.NONE) }
    var fullscreen by rememberSaveable(id) { mutableStateOf(false) }
    var sharesChanged by remember(id) { mutableStateOf(0) }       // counts the links made here, so the list of open links reloads
    val scroll = rememberScrollState()                    // kept here, so leaving fullscreen is back at the same place
    DisposableEffect(fullscreen) { onFullscreen(fullscreen); onDispose { onFullscreen(false) } }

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

    LaunchedEffect(id) { work(" ", { api.item(id) }) { item = it; whole = true } }
    LaunchedEffect(id) {
        undoable = runCatching { withContext(Dispatchers.IO) { canUndoDelete(api.me().version) } }.getOrDefault(false)
    }

    /** Show the new tags at once, then tell the server; if that fails, show what the server really holds. */
    fun retag(tags: List<String>) {
        item = item?.copy(tags = tags) ?: return
        error = ""
        scope.launch {
            saving.withLock {
                runCatching { withContext(Dispatchers.IO) { api.update(id, tags = tags) } }
                    .onSuccess { if (item?.tags == tags) item = it; onChanged() }
                    .onFailure { e ->
                        error = context.explain(e)
                        runCatching { withContext(Dispatchers.IO) { api.item(id) } }.onSuccess { item = it }
                    }
            }
        }
    }

    val video = item?.takeIf { it.kind == "video" || it.kind == "movie" }?.url?.let { rememberVideoPlayer(api, api.absolute(it)) }

    if (fullscreen) {
        val shown = item
        if (shown != null && video != null) {
            Fullscreen(landscape = (shown.width ?: 0) > (shown.height ?: 0), onExit = { fullscreen = false }) {
                Column(Modifier.fillMaxSize()) {
                    VideoPicture(video, Modifier.weight(1f).fillMaxWidth())
                    VideoControls(video, fullscreen = true, onFullscreen = { fullscreen = false })
                }
            }
            return
        }
        val picture = shown?.let { if (it.isPicture) it.url else it.cardUrl }
        if (picture != null) {
            FullscreenPicture(api.absolute(picture), shown.title) { fullscreen = false }
            return
        }
    }

    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().wall()) {
        // the header names the kind only: the title is below, where there is room for all of it
        Header(
            item?.let { stringResource(kindName(it.kind)) }.orEmpty(),
            navigation = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
        )
        if (busy.isNotEmpty()) LinearProgressIndicator(Modifier.fillMaxWidth())
        Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(16.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            if (error.isNotEmpty()) Panel { Text(error, color = MaterialTheme.colorScheme.error) }
            val it = item ?: return@Column

            val shape = if (it.width != null && it.height != null && it.height!! > 0) (it.width!!.toFloat() / it.height!!).coerceIn(0.6f, 2.4f) else 1.6f
            when {
                it.isPicture && it.url != null -> Picture(api.absolute(it.url!!), it.title, Modifier.fillMaxWidth().aspectRatio(shape)) { fullscreen = true }
                video != null -> Column(Modifier.fillMaxWidth().sticker()) {
                    VideoPicture(video, Modifier.fillMaxWidth().aspectRatio(shape).background(Color.Black))
                    VideoControls(video, fullscreen = false, onFullscreen = { fullscreen = true })
                }
                // an album's cover stays small, so the player and the tracks are on the first screen
                it.cardUrl != null -> Picture(api.absolute(it.cardUrl!!), it.title, Modifier.fillMaxWidth().height(200.dp)) { fullscreen = true }
            }
            if (it.kind == "audio") Panel { Sound(api, it) }

            Panel {
                Text(it.title, style = MaterialTheme.typography.headlineSmall)
                if (it.description.isNotBlank()) Text(it.description, style = MaterialTheme.typography.bodyLarge)
            }
            if (it.kind == "album") Panel { AlbumTracks(api, it, onShared = { sharesChanged++ }) }

            if (busy.isNotBlank()) Panel { Text(busy) }
            if (!whole) return@Column
            // sharing is what is done most; the rest waits in the menu
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (it.url != null) {
                    PrimaryButton(enabled = busy.isEmpty(), onClick = {
                        work(context.getString(R.string.preparing), { context.fetchForSharing(api, it) }) { send ->
                            context.startActivity(Intent.createChooser(send, null))
                        }
                    }) { Text(stringResource(R.string.send_file)) }
                    SecondaryButton(enabled = busy.isEmpty(), onClick = { ask = Ask.LINK }) { Text(stringResource(R.string.share_link)) }
                } else {
                    PrimaryButton(enabled = busy.isEmpty(), onClick = { ask = Ask.LINK }) { Text(stringResource(R.string.share_link)) }
                }
                SecondaryButton(onClick = { menu = true }) { Text(stringResource(R.string.more)) }
                if (menu) StickerDialog(
                    onDismissRequest = { menu = false },
                    title = { Text(stringResource(R.string.more)) },
                    text = {
                        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            @Composable
                            fun entry(label: Int, color: Color = Color.Unspecified, enabled: Boolean = true, run: () -> Unit) =
                                SecondaryButton(onClick = { menu = false; run() }, modifier = Modifier.fillMaxWidth(), enabled = enabled) { Text(stringResource(label), color = color) }
                            entry(R.string.edit) { ask = Ask.EDIT }
                            if (it.kind == "audio") entry(R.string.add_to_board) { ask = Ask.BOARD }
                            if (it.kind == "video" || it.kind == "audio") entry(R.string.cut) { ask = Ask.CUT }
                            if (it.kind != "audio") entry(R.string.card_image) { ask = Ask.CARD }
                            entry(R.string.open_browser) { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(api.itemPage(it.id)))) }
                            entry(R.string.delete, MaterialTheme.colorScheme.error, enabled = busy.isEmpty()) { ask = Ask.DELETE }
                        }
                    },
                    confirmButton = { SecondaryButton(onClick = { menu = false }) { Text(stringResource(R.string.cancel)) } },
                )
            }

            Panel {
                // tap a tag of yours to take it off; tap one of the AI's to keep it as your own
                Tags(stringResource(R.string.your_tags), it.tags, mine = true) { tag -> removedTag = tag; retag(it.tags - tag) }
                if (it.aiTags.isNotEmpty()) Tags(stringResource(R.string.ai_tags), it.aiTags.filter { t -> t !in it.tags }, mine = false) { tag ->
                    retag((it.tags + tag).distinct())
                }
                var adding by remember(it.id) { mutableStateOf(false) }
                if (adding) {
                    var more by remember { mutableStateOf(listOf<String>()) }
                    TagField(more, { more = it }, api)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PrimaryButton(enabled = more.isNotEmpty(), onClick = { adding = false; retag((it.tags + more).distinct()) }) { Text(stringResource(R.string.save)) }
                        SecondaryButton(onClick = { adding = false }) { Text(stringResource(R.string.cancel)) }
                    }
                } else SecondaryButton(onClick = { adding = true }) { Text(stringResource(R.string.add_tag)) }
            }
            Panel(heading = stringResource(R.string.people)) {
                if (it.people.isNotEmpty()) PeopleRow(it.people, api)
                SecondaryButton(onClick = { ask = Ask.PEOPLE }) { Text(stringResource(R.string.edit_people)) }
            }
            TaskButtons(api, it, onMessage = { m -> Toast.makeText(context, m, Toast.LENGTH_LONG).show() }, onFailure = { e -> error = context.explain(e) }, onLookup = { ask = Ask.LOOKUP })
            SharedLinks(api, it.id, sharesChanged) { e -> context.explain(e) }
            Facts(it)
            if (it.transcript.isNotBlank()) Transcript(it.transcript)
        }
    }
    removedTag?.let { tag ->
        UndoBar(
            stringResource(R.string.removed, "#$tag"),
            onUndo = { removedTag = null; item?.let { retag((it.tags + tag).distinct()) } },
            onGone = { removedTag = null },
            modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp),
        )
    }
    }

    val current = item ?: return
    when (ask) {
        Ask.NONE -> {}
        Ask.BOARD -> AddToBoard(api, current) { ask = Ask.NONE }
        Ask.CUT -> TrimEditor(api, current, onClose = { queued ->
            ask = Ask.NONE
            if (queued) Toast.makeText(context, R.string.cut_queued, Toast.LENGTH_LONG).show()
            if (queued) onChanged()
        }, explain = { context.explain(it) })
        Ask.CARD -> CardEditor(api, current, onClose = { changed ->
            ask = Ask.NONE
            if (changed) work(" ", { api.item(current.id) }) { item = it; onChanged() }
        }, explain = { context.explain(it) })
        Ask.LOOKUP -> LookupDialog(api, current, onClose = { changed ->
            ask = Ask.NONE
            if (changed) work(" ", { api.item(current.id) }) { item = it; onChanged(); Toast.makeText(context, R.string.details_taken, Toast.LENGTH_SHORT).show() }
        }, explain = { context.explain(it) })
        Ask.PEOPLE -> {
            var chosen by remember { mutableStateOf(current.people.map { p -> p.id }) }
            StickerDialog(
                onDismissRequest = { ask = Ask.NONE },
                title = { Text(stringResource(R.string.edit_people)) },
                text = { Column(Modifier.verticalScroll(rememberScrollState())) { PeopleChooser(api, chosen, current.people, { chosen = it }, { context.explain(it) }) } },
                confirmButton = {
                    SecondaryButton(onClick = { ask = Ask.NONE; work(" ", { api.update(current.id, people = chosen) }) { item = it; onChanged() } }) { Text(stringResource(R.string.save)) }
                },
                dismissButton = { SecondaryButton(onClick = { ask = Ask.NONE }) { Text(stringResource(R.string.cancel)) } },
            )
        }
        Ask.LINK -> StickerDialog(
            onDismissRequest = { ask = Ask.NONE },
            title = { Text(stringResource(R.string.link_for)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((label, seconds) in listOf(R.string.one_hour to 3600, R.string.one_day to 86400, R.string.seven_days to 7 * 86400, R.string.forever to null)) {
                        SecondaryButton(onClick = {
                            ask = Ask.NONE
                            work(" ", { api.share(current.id, seconds) }) { url ->
                                sharesChanged++
                                context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, url), null))
                            }
                        }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(label)) }
                    }
                }
            },
            confirmButton = { SecondaryButton(onClick = { ask = Ask.NONE }) { Text(stringResource(R.string.cancel)) } },
        )
        Ask.EDIT -> {
            var title by remember { mutableStateOf(current.title) }
            var description by remember { mutableStateOf(current.description) }
            var tags by remember { mutableStateOf(current.tags) }
            StickerDialog(
                onDismissRequest = { ask = Ask.NONE },
                title = { Text(stringResource(R.string.edit)) },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(title, { title = it }, label = { Text(stringResource(R.string.title)) })
                        OutlinedTextField(description, { description = it }, label = { Text(stringResource(R.string.description)) })
                        TagField(tags, { tags = it }, api)
                    }
                },
                confirmButton = {
                    SecondaryButton(onClick = {
                        ask = Ask.NONE
                        work(" ", { api.update(current.id, title = title.trim(), description = description.trim(), tags = tags) }) { item = it; onChanged() }
                    }) { Text(stringResource(R.string.save)) }
                },
                dismissButton = { SecondaryButton(onClick = { ask = Ask.NONE }) { Text(stringResource(R.string.cancel)) } },
            )
        }
        Ask.DELETE -> StickerDialog(
            onDismissRequest = { ask = Ask.NONE },
            text = { Text(stringResource(if (undoable) R.string.delete_ask else R.string.delete_ask_final, current.title)) },
            confirmButton = {
                SecondaryButton(onClick = { ask = Ask.NONE; work(" ", { api.deleteUndoably(current.id) }) { undo -> onDeleted(current.title, undo); onChanged(); onBack() } }) {
                    Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { SecondaryButton(onClick = { ask = Ask.NONE }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** Tags as separate labels. Your own are filled with the highlight colour, the AI's only outlined. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Tags(heading: String, tags: List<String>, mine: Boolean, onTap: (String) -> Unit) {
    val palette = LocalPalette.current
    Text(heading, style = MaterialTheme.typography.titleMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (tag in tags) Box(Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp).clickable { onTap(tag) }, contentAlignment = Alignment.Center) {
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
            val page = webPage(item.sourceUrl)                  // only http and https are opened; anything else is just text
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text(stringResource(R.string.source), color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (page == null) Text(item.sourceUrl)
            else Text(
                item.sourceUrl, Modifier.clickable { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(page))) } },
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

/** A picture in its frame; a tap, or the button under it, shows it on the whole screen. */
@Composable
private fun Picture(url: String, description: String, modifier: Modifier, onFullscreen: () -> Unit) {
    Column(Modifier.fillMaxWidth().sticker()) {
        AsyncImage(url, description, modifier.clickable(onClick = onFullscreen), contentScale = ContentScale.Fit)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            IconButton(onClick = onFullscreen) { Icon(painterResource(R.drawable.ic_fullscreen), stringResource(R.string.fullscreen)) }
        }
    }
}
