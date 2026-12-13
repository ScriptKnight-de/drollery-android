package de.scriptknight.drollery.ui

import de.scriptknight.drollery.core.DetailsNotSaved
import de.scriptknight.drollery.core.DrolleryException
import de.scriptknight.drollery.core.Stop
import de.scriptknight.drollery.core.Uploaded
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import de.scriptknight.drollery.describeFile
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil.compose.AsyncImage
import coil.request.ImageRequest
import de.scriptknight.drollery.DrolleryApp
import de.scriptknight.drollery.PickedFile
import de.scriptknight.drollery.R
import de.scriptknight.drollery.body
import de.scriptknight.drollery.core.Asset
import de.scriptknight.drollery.core.Details
import de.scriptknight.drollery.core.Drollery
import de.scriptknight.drollery.core.Page
import de.scriptknight.drollery.core.Person
import de.scriptknight.drollery.core.Unfit
import de.scriptknight.drollery.core.lookAt
import de.scriptknight.drollery.core.parseTags
import de.scriptknight.drollery.core.unfit
import de.scriptknight.drollery.core.serverFindsMedia
import de.scriptknight.drollery.core.youtubeVideo
import de.scriptknight.drollery.drollery
import de.scriptknight.drollery.explain
import de.scriptknight.drollery.textCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody

/** Something on its way into the library. */
sealed interface Draft {
    data class Link(val url: String, val title: String) : Draft
    data class Text(val text: String) : Draft
    data class Files(val files: List<PickedFile>) : Draft {
        /** Those Drollery can take, and those it cannot with the reason. */
        val fitting get() = files.filter { unfit(it.name, it.size) == null }
        val unfitting get() = files.mapNotNull { file -> unfit(file.name, file.size)?.let { file to it } }
    }
}

private val ALBUMS = setOf("album", "audiobook")
private val MOVIES = setOf("movie", "parody", "synchro")

/** Holds what was typed and picked, and keeps sending when the screen is turned. */
class ClipModel : ViewModel() {
    var title by mutableStateOf("")
    var description by mutableStateOf("")
    var tags by mutableStateOf("")
    var people by mutableStateOf(listOf<Person>())
    /** What several audio files or one video are saved as: "" (each on its own), album, audiobook, movie, parody or synchro. */
    var saveAs by mutableStateOf("")
    var artist by mutableStateOf("")
    var originalTitle by mutableStateOf("")
    var cover by mutableStateOf<android.net.Uri?>(null)
    var lookupAfter by mutableStateOf(true)
    /** The album or movie that was made, so its details can be looked up right away. */
    var madeId by mutableStateOf<Int?>(null)
        private set
    var tagIdeas by mutableStateOf(listOf<String>())
        private set
    var knownPeople by mutableStateOf(listOf<Person>())
        private set
    /** What is on the shared page; null while looking, and for links that are not looked into. */
    var page by mutableStateOf<Page?>(null)
        private set
    var looking by mutableStateOf(false)
        private set
    var picked by mutableStateOf(setOf<String>())
        private set
    var progress by mutableStateOf("")
        private set
    var done by mutableStateOf("")
        private set
    var error by mutableStateOf("")
        private set
    private var asked = false
    private val sent = mutableSetOf<String>()        // what arrived, so "Save" again after a failure sends only the rest
    private val owed = mutableMapOf<String, Int>()   // made by this screen, but the details did not arrive: the item's id
    private var stop = Stop()

    /** Call off what is being sent; what has arrived stays. Turning the phone does not come here. */
    fun cancel() = stop.stop()

    /** Some of several arrived; the message says how many and why the rest did not. */
    private class Partly(message: String) : Exception(message)

    /** The most used tags and people, to tap instead of type. Not having them is no reason to bother anyone. */
    fun loadIdeas(api: Drollery) {
        if (asked) return
        asked = true
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { api.tags() } }.onSuccess { tagIdeas = it }
            runCatching { withContext(Dispatchers.IO) { api.people() } }.onSuccess { knownPeople = it }
        }
    }

    /** Like the browser extension: see what is on the page. A YouTube video is only itself, so there is nothing to pick. */
    fun lookInto(draft: Draft) {
        if (draft !is Draft.Link || looking || page != null || serverFindsMedia(draft.url)) return
        looking = true
        viewModelScope.launch {
            page = withContext(Dispatchers.IO) { lookAt(draft.url) }
            looking = false
        }
    }

    fun addTag(tag: String) {
        tags = parseTags("$tags $tag").joinToString(" ")
    }

    fun toggle(person: Person) {
        people = if (person in people) people - person else people + person
    }

    fun pick(url: String) {
        picked = if (url in picked) picked - url else picked + url
    }

    fun pickAll(assets: List<Asset>) {
        picked = picked + assets.map { it.url }
    }

    fun clearPicks() {
        picked = emptySet()
    }

    /** [context] is the application: it outlives the screen, as the upload does when the phone is turned. */
    fun save(context: DrolleryApp, draft: Draft) {
        if (progress.isNotEmpty()) return
        stop = Stop()
        val stopping = stop
        val api = context.api?.stoppable(stopping) ?: return
        error = ""
        progress = context.getString(R.string.saving)
        val details = Details(title.trim(), description.trim(), parseTags(tags), people.map { it.id })
        val chosen = page?.assets.orEmpty().filter { it.url in picked }
        viewModelScope.launch {
            try {
                done = withContext(Dispatchers.IO) {
                    when (draft) {
                        is Draft.Link -> if (chosen.isEmpty()) {
                            api.addLink(draft.url, details)
                            context.getString(R.string.done_queued)
                        } else {
                            sendEach(context, stopping, chosen.map { it.url }, R.string.done_queued_some) { url ->
                                api.addLink(url, if (chosen.size == 1) details else details.copy(title = ""), foundOn = draft.url)
                            }
                            if (chosen.size == 1) context.getString(R.string.done_queued) else context.getString(R.string.done_queued_many, chosen.size)
                        }
                        is Draft.Text -> {
                            val card = textCard(draft.text).toRequestBody("image/png".toMediaType())
                            val filled = details.copy(
                                title = details.title.ifEmpty { draft.text.replace(Regex("\\s+"), " ").take(80) },
                                description = details.description.ifEmpty { draft.text.take(2000) },
                            )
                            said(context, once(api, "text", filled) { api.upload("text-clip.png", card, filled) }.created)
                        }
                        is Draft.Files -> {
                            val files = draft.fitting
                            if (saveAs in ALBUMS && files.isNotEmpty()) {
                                progress = context.getString(R.string.saving)
                                val made = once(api, saveAs, details) {
                                    api.createAlbum(
                                        files.map { it.name to context.body(it) },
                                        cover?.let { uri -> context.describeFile(uri).let { f -> f.name to context.body(f) } },
                                        details.title, artist, saveAs, details.description, details.tags, details.people,
                                    ).also { withPeople(api, it, details) }
                                }
                                if (lookupAfter && made.created) madeId = made.id
                                said(context, made.created)
                            } else if (saveAs in MOVIES && files.size == 1) {
                                val made = once(api, saveAs, details) {
                                    api.createMovie(files[0].name, context.body(files[0]), details.title, originalTitle, saveAs, details.description, details.tags, details.people)
                                        .also { withPeople(api, it, details) }
                                }
                                if (lookupAfter && made.created) madeId = made.id
                                said(context, made.created)
                            } else if (files.size == 1) {
                                said(context, once(api, files[0].uri.toString(), details) { api.upload(files[0].name, context.body(files[0]), details) }.created)
                            } else {
                                val byAddress = files.associateBy { it.uri.toString() }
                                sendEach(context, stopping, byAddress.keys.toList(), R.string.done_some) { key ->
                                    val file = byAddress.getValue(key)
                                    val each = details.copy(title = "")                                       // one title cannot fit them all
                                    once(api, key, each) { api.upload(file.name, context.body(file), each) }
                                }
                            }
                        }
                    }
                }
            } catch (e: Partly) {
                error = e.message.orEmpty()
            } catch (e: Exception) {
                if (!stopping.stopped) error = why(context, e)
            } finally {
                progress = ""
            }
        }
    }

    private fun why(context: Context, e: Exception) =
        if (e is DetailsNotSaved) context.getString(R.string.err_details, context.explain(e)) else context.explain(e)

    /**
     * Make something once. If it was made but its details did not arrive, saving again sends only the details: the server
     * would take a second upload for a file it already has, and keep its old title.
     */
    private fun once(api: Drollery, key: String, details: Details, make: () -> Uploaded): Uploaded {
        owed[key]?.let { id ->
            api.describe(id, details)
            owed.remove(key)
            return Uploaded(id, true)
        }
        return try {
            make()
        } catch (e: DetailsNotSaved) {
            owed[key] = e.id
            throw e
        }
    }

    /** A server that did not take the people with the album or movie gets them afterwards. */
    private fun withPeople(api: Drollery, made: Uploaded, details: Details) {
        if (details.people.isEmpty() || !made.created || made.described) return
        try {
            api.update(made.id, people = details.people)
        } catch (e: DrolleryException) {
            throw DetailsNotSaved(made.id, e)
        }
    }

    private fun said(context: Context, created: Boolean) = context.getString(if (created) R.string.done_saved else R.string.done_duplicate)

    /** Send several one after the other. One that fails does not stop the rest; [partly] says how many made it. */
    private fun sendEach(context: Context, stopping: Stop, keys: List<String>, partly: Int, send: (String) -> Unit): String {
        var failure: Exception? = null
        keys.forEachIndexed { n, key ->
            if (key !in sent && !stopping.stopped) {
                progress = context.getString(R.string.saving_n, n + 1, keys.size)
                try {
                    send(key)
                    sent += key
                } catch (e: Exception) {
                    failure = e
                }
            }
        }
        val arrived = keys.count { it in sent }
        failure?.let {
            if (arrived == 0) throw it
            throw Partly(context.getString(partly, arrived, keys.size) + ". " + why(context, it))
        }
        return context.getString(R.string.done_saved)
    }
}

@Composable
fun ClipScreen(draft: Draft, model: ClipModel, onClose: () -> Unit) {
    val app = LocalContext.current.drollery
    val nothingFits = draft is Draft.Files && draft.fitting.isEmpty()
    Column(Modifier.fillMaxSize().wall().imePadding()) {
        Header(stringResource(R.string.save_to))
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (model.done.isNotEmpty()) {
                Panel {
                    Text(model.done, style = MaterialTheme.typography.titleMedium)
                    model.madeId?.let { made -> LookupAfter(app.api, made) }
                    PrimaryButton(onClick = onClose, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.close)) }
                }
                return@Column
            }
            Preview(draft)
            if (draft is Draft.Link) OnThisPage(draft, model)
            if (!nothingFits) DetailsForm(draft, model)
        }
        if (model.done.isNotEmpty()) return@Column
        // always in reach, however long the page above is
        Column(Modifier.fillMaxWidth().background(headerColor(LocalPalette.current)).padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (model.error.isNotEmpty()) Text(model.error, color = MaterialTheme.colorScheme.error)
            if (model.progress.isNotEmpty()) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(model.progress)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SecondaryButton(onClick = { model.cancel(); onClose() }) { Text(stringResource(R.string.cancel)) }
                PrimaryButton(onClick = { model.save(app, draft) }, enabled = model.progress.isEmpty() && !nothingFits, modifier = Modifier.weight(1f)) {
                    Text(
                        when {
                            draft !is Draft.Link -> stringResource(R.string.save_to)
                            model.picked.isEmpty() -> stringResource(R.string.save_link)
                            else -> stringResource(R.string.save_selected, model.picked.size)
                        },
                    )
                }
            }
        }
    }
}

/** After an album or movie was made: the button for the online search of its details. */
@Composable
private fun LookupAfter(api: Drollery?, id: Int) {
    val context = LocalContext.current
    var item by remember(id) { mutableStateOf<de.scriptknight.drollery.core.Item?>(null) }
    var open by remember(id) { mutableStateOf(false) }
    var done by remember(id) { mutableStateOf(false) }
    LaunchedEffect(id) { if (api != null) item = runCatching { withContext(Dispatchers.IO) { api.item(id) } }.getOrNull() }
    val found = item
    if (api != null && found != null && !done) SecondaryButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.task_lookup)) }
    if (open && api != null && found != null) LookupDialog(api, found, onClose = { open = false; if (it) done = true }, explain = { context.explain(it) })
}

@Composable
private fun Preview(draft: Draft) {
    when (draft) {
        is Draft.Link -> Panel {
            Text(stringResource(R.string.kind_link), style = MaterialTheme.typography.labelLarge)
            if (draft.title.isNotEmpty()) Text(draft.title, style = MaterialTheme.typography.titleMedium)
            Text(draft.url, maxLines = 3, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (serverFindsMedia(draft.url)) Text(stringResource(R.string.server_downloads), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        is Draft.Text -> Panel {
            Text(stringResource(R.string.kind_text), style = MaterialTheme.typography.labelLarge)
            Text(draft.text, maxLines = 8, overflow = TextOverflow.Ellipsis)
        }
        is Draft.Files -> {
            val fitting = draft.fitting
            if (fitting.isNotEmpty()) {
                Panel {
                    val first = fitting.first()
                    if (first.mime.startsWith("image/")) AsyncImage(first.uri, null, Modifier.fillMaxWidth().height(180.dp), contentScale = ContentScale.Fit)
                    if (fitting.size > 1) Text(stringResource(R.string.files_n, fitting.size), style = MaterialTheme.typography.labelLarge)
                    for (file in fitting.take(6)) Text(file.name)
                    if (fitting.size > 6) Text("…")
                }
            }
            // said before anything is sent, not after a long upload
            val bad = draft.unfitting
            if (bad.isNotEmpty()) {
                Panel {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Filled.Warning, null, tint = MaterialTheme.colorScheme.error)
                        Text(stringResource(if (fitting.isEmpty()) R.string.unfit_all else R.string.unfit_some), style = MaterialTheme.typography.titleMedium)
                    }
                    for ((file, why) in bad.take(8)) {
                        Text("${file.name}: " + stringResource(if (why == Unfit.EMPTY) R.string.unfit_empty else R.string.unfit_type))
                    }
                    Text(stringResource(R.string.unfit_hint), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** Several sounds can be one album or audiobook, a single video a movie, parody or synchro, each with its online search. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SaveAs(draft: Draft.Files, model: ClipModel) {
    val files = draft.fitting
    val sounds = files.isNotEmpty() && files.all { it.mime.startsWith("audio/") }
    val film = files.size == 1 && files[0].mime.startsWith("video/")
    if (!sounds && !film) return
    val ways = if (sounds) listOf("" to R.string.save_as_each, "album" to R.string.kind_album, "audiobook" to R.string.kind_audiobook)
    else listOf("" to R.string.save_as_clip, "movie" to R.string.kind_movie, "parody" to R.string.kind_parody, "synchro" to R.string.kind_synchro)
    val pickCover = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { if (it != null) model.cover = it }
    Text(stringResource(R.string.save_as), style = MaterialTheme.typography.labelLarge)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((value, label) in ways) FilterChip(selected = model.saveAs == value, onClick = { model.saveAs = value }, label = { Text(stringResource(label)) })
    }
    if (model.saveAs in setOf("album", "audiobook")) {
        OutlinedTextField(model.artist, { model.artist = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.artist)) }, singleLine = true)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            model.cover?.let { AsyncImage(it, null, Modifier.size(48.dp), contentScale = ContentScale.Crop) }
            SecondaryButton(onClick = { pickCover.launch("image/*") }) { Text(stringResource(if (model.cover == null) R.string.choose_cover else R.string.change_picture)) }
        }
    }
    if (model.saveAs in setOf("movie", "parody", "synchro")) {
        OutlinedTextField(model.originalTitle, { model.originalTitle = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.original_title)) }, singleLine = true)
    }
    if (model.saveAs.isNotEmpty()) Row(Modifier.fillMaxWidth().toggleable(model.lookupAfter, onValueChange = { model.lookupAfter = it }), verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.material3.Checkbox(model.lookupAfter, null)
        Text(stringResource(R.string.look_up_after))
    }
}

private val KIND_FILTERS = listOf("" to R.string.all, "image" to R.string.images, "video" to R.string.clips, "audio" to R.string.sounds)

/** The pictures, videos and sounds found on a shared page, to pick one or several. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OnThisPage(draft: Draft.Link, model: ClipModel) {
    val page = model.page
    if (!model.looking && page == null) return                                          // a YouTube video: the link is the thing
    var filter by rememberSaveable { mutableStateOf("") }
    Panel(heading = stringResource(R.string.on_this_page)) {
        if (page == null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CircularProgressIndicator(Modifier.size(24.dp))
                Text(stringResource(R.string.looking))
            }
            return@Panel
        }
        if (page.assets.isEmpty()) {
            Text(stringResource(if (page.problem) R.string.page_unreadable else R.string.page_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@Panel
        }
        Text(stringResource(R.string.pick_hint), color = MaterialTheme.colorScheme.onSurfaceVariant)
        val kinds = page.assets.map { it.kind }.toSet()
        if (kinds.size > 1) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((value, label) in KIND_FILTERS.filter { it.first.isEmpty() || it.first in kinds }) {
                    FilterChip(selected = filter == value, onClick = { filter = value }, label = { Text(stringResource(label)) })
                }
            }
        }
        val shown = page.assets.filter { filter.isEmpty() || it.kind == filter }
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { model.pickAll(shown) }) { Text(stringResource(R.string.select_all)) }
            if (model.picked.isNotEmpty()) TextButton(onClick = model::clearPicks) { Text(stringResource(R.string.select_none)) }
        }
        shown.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (asset in row) AssetTile(asset, asset.url in model.picked, draft.url, Modifier.weight(1f)) { model.pick(asset.url) }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun AssetTile(asset: Asset, picked: Boolean, foundOn: String, modifier: Modifier, onToggle: () -> Unit) {
    val palette = LocalPalette.current
    val shape = RoundedCornerShape(10.dp)
    val kind = stringResource(kindName(asset.kind))
    val name = asset.label.ifEmpty { asset.url.substringBefore('?').substringAfterLast('/') }
    Box(
        modifier.aspectRatio(1f).clip(shape).background(MaterialTheme.colorScheme.surfaceVariant)
            .border(if (picked) 4.dp else 1.dp, if (picked) palette.accent else MaterialTheme.colorScheme.outlineVariant, shape)
            .toggleable(value = picked, onValueChange = { onToggle() })
            .semantics { contentDescription = "$kind: $name" },
        contentAlignment = Alignment.Center,
    ) {
        if (asset.preview != null) {
            AsyncImage(
                ImageRequest.Builder(LocalContext.current).data(asset.preview).addHeader("Referer", foundOn).build(),
                null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
            )
        } else {
            Text(name, Modifier.align(Alignment.TopCenter).padding(6.dp), maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall)
        }
        if (asset.kind != "image") Icon(Icons.Filled.PlayArrow, null, Modifier.size(32.dp).background(Color(0x99000000), CircleShape).padding(4.dp), tint = Color.White)
        Text(
            kind, Modifier.align(Alignment.BottomStart).background(Color(0xB3000000)).padding(horizontal = 6.dp, vertical = 2.dp),
            color = Color.White, style = MaterialTheme.typography.labelSmall,
        )
        if (picked) {
            Icon(Icons.Filled.Check, null, Modifier.align(Alignment.TopEnd).padding(6.dp).size(26.dp).background(palette.accent, CircleShape).padding(3.dp), tint = palette.onAccent)
        }
    }
}

/** Title and tags are in sight; the rest waits until asked for, so the screen stays short. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailsForm(draft: Draft, model: ClipModel) {
    var more by rememberSaveable { mutableStateOf(false) }
    val many = (draft is Draft.Files && draft.fitting.size > 1) || model.picked.size > 1
    Panel {
        if (draft is Draft.Files) SaveAs(draft, model)
        if (!many || model.saveAs.isNotEmpty()) OutlinedTextField(model.title, { model.title = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.title)) }, singleLine = true)
        OutlinedTextField(model.tags, { model.tags = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.tags)) })
        val chosen = parseTags(model.tags)
        val ideas = model.tagIdeas.filter { it !in chosen }.take(8)
        if (ideas.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (tag in ideas) SuggestionChip(onClick = { model.addTag(tag) }, label = { Text("#$tag") })
            }
        }
        TextButton(onClick = { more = !more }) { Text(stringResource(if (more) R.string.fewer_details else R.string.more_details)) }
        if (more) {
            OutlinedTextField(model.description, { model.description = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.description)) })
            if (model.knownPeople.isNotEmpty()) {
                Text(stringResource(R.string.people), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (person in model.knownPeople) FilterChip(selected = person in model.people, onClick = { model.toggle(person) }, label = { Text(person.name) },
                        leadingIcon = LocalContext.current.drollery.api?.let { server -> { Avatar(person, server, 22.dp) } })
                }
            }
        }
    }
}
