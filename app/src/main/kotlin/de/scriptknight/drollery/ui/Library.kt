package de.scriptknight.drollery.ui

import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.text.style.LineBreak
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.background
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshContainer
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.remember
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import coil.request.ImageRequest
import coil.request.repeatCount
import coil.drawable.MovieDrawable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil.compose.AsyncImage
import de.scriptknight.drollery.R
import de.scriptknight.drollery.Style
import de.scriptknight.drollery.core.Drollery
import de.scriptknight.drollery.core.Item
import de.scriptknight.drollery.drollery
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val PAGE = 60

class Notice(val text: String, val undo: String? = null)

class LibraryModel : ViewModel() {
    var query by mutableStateOf("")
        private set
    var kind by mutableStateOf("")
        private set
    var items by mutableStateOf(listOf<Item>())
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<Throwable?>(null)
        private set
    private var complete = false
    private var job: Job? = null
    var api: Drollery? = null

    /** What the last action did, and the token that takes it back. Held here: the bar that started it may be gone. */
    var notice by mutableStateOf<Notice?>(null)

    /** The cards picked for one action on all of them (a long press starts it). */
    var selected by mutableStateOf(setOf<Int>())
        private set

    fun toggle(id: Int) { selected = if (id in selected) selected - id else selected + id }
    fun selectAll() { selected = items.map { it.id }.toSet() }
    fun clearSelection() { selected = emptySet() }

    fun search(text: String) {
        query = text
        reload(delayMillis = 300)               // not a request for every letter
    }

    fun filter(value: String) {
        kind = value
        reload()
    }

    fun reload(delayMillis: Long = 0) {
        job?.cancel()
        complete = false
        job = viewModelScope.launch { delay(delayMillis); load(0) }
    }

    fun more() {
        if (!loading && !complete && error == null) job = viewModelScope.launch { load(items.size) }
    }

    fun forget() {
        job?.cancel()
        items = emptyList(); query = ""; kind = ""; error = null; api = null; selected = emptySet(); notice = null
    }

    private suspend fun load(offset: Int) {
        val server = api ?: return
        loading = true
        error = null
        try {
            val page = withContext(Dispatchers.IO) { server.items(query, kind, offset, PAGE) }
            items = if (offset == 0) page else (items + page).distinctBy { it.id }
            complete = page.size < PAGE
        } catch (e: java.io.IOException) {
            error = e
        } finally {
            loading = false
        }
    }
}

private val KINDS = listOf(
    "" to R.string.all, "image" to R.string.images, "gif" to R.string.gifs, "video" to R.string.clips,
    "audio" to R.string.sounds, "album" to R.string.albums, "movie" to R.string.movies,
)

/** What one item of a kind is called. */
fun kindName(kind: String): Int = when (kind) {
    "image" -> R.string.kind_image
    "gif" -> R.string.kind_gif
    "video" -> R.string.kind_video
    "audio" -> R.string.kind_audio
    "album" -> R.string.kind_album
    else -> R.string.kind_movie
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    model: LibraryModel,
    absolute: (String) -> String,
    explain: (Throwable) -> String,
    onOpen: (Item) -> Unit,
    onAdd: () -> Unit,
    onSettings: () -> Unit,
    onBoards: () -> Unit,
    onPeople: () -> Unit = {},
    onJobs: () -> Unit = {},
    grid: LazyGridState = rememberLazyGridState(),
) {
    val palette = LocalPalette.current
    val cards = LocalContext.current.drollery.looks.look.cards
    val player = rememberRemote()                       // sounds play right from their cards
    val now = watch(player)
    val progress = rememberProgress(player)
    val selecting = model.selected.isNotEmpty()
    val pull = rememberPullToRefreshState()
    var menu by remember { mutableStateOf(false) }
    BackHandler(enabled = selecting) { model.clearSelection() }
    val scope = rememberCoroutineScope()
    fun undo(token: String) {
        val server = model.api ?: return
        model.notice = null
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { server.undo(token) } }
                .onSuccess { model.reload() }
                .onFailure { model.notice = Notice(explain(it)) }
        }
    }
    if (pull.isRefreshing) LaunchedEffect(Unit) {            // pulled down at the top: load it all again
        model.reload()
        delay(300)
        while (model.loading) delay(100)
        pull.endRefresh()
    }
    Box(Modifier.fillMaxSize().wall()) {
        Column(Modifier.fillMaxSize()) {
            if (selecting) Header(
                stringResource(R.string.selected_count, model.selected.size),
                navigation = { IconButton(onClick = { model.clearSelection() }) { Icon(Icons.Filled.Close, stringResource(R.string.leave_selection)) } },
            ) { TextButton(onClick = { model.selectAll() }) { Text(stringResource(R.string.select_all)) } }
            else Header("Drollery") {
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, stringResource(R.string.more)) }
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem({ Text(stringResource(R.string.soundboards)) }, onClick = { menu = false; onBoards() })
                        DropdownMenuItem({ Text(stringResource(R.string.people)) }, onClick = { menu = false; onPeople() })
                        DropdownMenuItem({ Text(stringResource(R.string.jobs)) }, onClick = { menu = false; onJobs() })
                    }
                }
                IconButton(onClick = { model.reload() }) { Icon(Icons.Filled.Refresh, stringResource(R.string.refresh)) }
                IconButton(onClick = onSettings) { Icon(Icons.Filled.Settings, stringResource(R.string.settings)) }
            }
            Box(Modifier.fillMaxSize().nestedScroll(pull.nestedScrollConnection)) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(cards.width.dp), state = grid, modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                // search and filters scroll away with the cards, so they leave the screen to the library
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextField(
                            model.query, model::search, Modifier.fillMaxWidth().sticker(depth = 3.dp),
                            placeholder = { Text(stringResource(R.string.search)) }, leadingIcon = { Icon(Icons.Filled.Search, null) }, singleLine = true,
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = palette.panel, unfocusedContainerColor = palette.panel,
                                focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                            ),
                        )
                        // every filter in sight: they wrap onto a second line instead of hiding off the side
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            for ((value, label) in KINDS) {
                                FilterChip(
                                    selected = model.kind == value, onClick = { model.filter(value) }, label = { Text(stringResource(label)) },
                                    shape = stickerShape(),
                                    colors = FilterChipDefaults.filterChipColors(containerColor = palette.panel),
                                )
                            }
                        }
                    }
                }
                val failure = model.error
                if (failure != null) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Panel {
                            Text(explain(failure), color = MaterialTheme.colorScheme.error)
                            SecondaryButton(onClick = { model.reload() }) { Text(stringResource(R.string.retry)) }
                        }
                    }
                } else if (model.items.isEmpty()) {
                    if (model.loading) items(6) { Placeholder(Modifier.aspectRatio(0.8f)) }
                    else item(span = { GridItemSpan(maxLineSpan) }) { Panel { Text(stringResource(R.string.empty)) } }
                }
                itemsIndexed(model.items, key = { _, item -> item.id }) { index, item ->
                    if (index >= model.items.size - 12) LaunchedEffect(model.items.size) { model.more() }
                    val sound = item.url?.takeIf { item.kind == "audio" }?.let(absolute)
                    Tile(
                        item, index, absolute,
                        playing = sound != null && now.current == sound && now.playing,
                        loaded = sound != null && now.current == sound, progress = progress,
                        onPlay = if (selecting) null else sound?.let { url -> { player?.playOrPause(url, item.title, (item.cardUrl ?: item.thumbUrl)?.let(absolute)); Unit } },
                        selecting = selecting, selected = item.id in model.selected,
                        onLongClick = { model.toggle(item.id) },
                    ) { if (selecting) model.toggle(item.id) else onOpen(item) }
                }
            }
            // the indicator rests as a small dot at the top when nothing is pulled: only draw it while pulling or loading
            if (pull.progress > 0f || pull.isRefreshing) PullToRefreshContainer(
                pull, Modifier.align(Alignment.TopCenter), containerColor = palette.panel, contentColor = palette.accent,
            )
            }
        }
        if (!selecting) FloatingActionButton(
            onClick = onAdd, containerColor = palette.accent, contentColor = palette.onAccent,
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
        ) { Icon(Icons.Filled.Add, stringResource(R.string.add)) }
        Column(Modifier.align(Alignment.BottomCenter)) {
            model.notice?.let { notice ->
                UndoBar(
                    notice.text,
                    onUndo = notice.undo?.let { token -> { undo(token) } },
                    onGone = { model.notice = null },
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = if (selecting) 0.dp else 92.dp),
                )
            }
            if (selecting) SelectionBar(model, explain)
        }
    }
}

private const val MOVING_GIF_BYTES = 15L * 1024 * 1024

/** One card: the picture, what kind of thing it is, and its whole title. */
@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun Tile(
    item: Item, index: Int, absolute: (String) -> String, playing: Boolean, loaded: Boolean, progress: Float, onPlay: (() -> Unit)?,
    selecting: Boolean, selected: Boolean, onLongClick: () -> Unit, onClick: () -> Unit,
) {
    val palette = LocalPalette.current
    val playful = palette.style == Style.PLAYFUL
    // taped to the wall a little crooked, each its own way
    val tilt = if (playful) listOf(-1.4f, 1.1f, -0.5f, 1.6f, -1f)[index % 5] else 0f
    Box(Modifier.rotate(tilt)) {
        Column(Modifier.padding(top = if (playful) 6.dp else 0.dp).fillMaxWidth().sticker().combinedClickable(onLongClick = onLongClick, onClick = onClick)) {
            val picture = item.cardUrl ?: item.thumbUrl
            // a sound sits on a wash of its own colour; with a picture of its own the button is a small one over it
            val backdrop = if (onPlay != null) soundTint(item.id, MaterialTheme.colorScheme.surfaceVariant) else MaterialTheme.colorScheme.surfaceVariant
            Box(Modifier.fillMaxWidth().aspectRatio(1f).background(backdrop), contentAlignment = Alignment.Center) {
                if (picture != null) AsyncImage(absolute(picture), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                // a GIF moves right here, over its still picture while it loads; very big ones stay still
                if (item.kind == "gif" && item.url != null && item.size <= MOVING_GIF_BYTES) {
                    AsyncImage(
                        ImageRequest.Builder(LocalContext.current).data(absolute(item.url!!)).repeatCount(MovieDrawable.REPEAT_INFINITE).build(),
                        null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
                    )
                }
                if (onPlay != null) {
                    // its own button: a tap here plays, a tap anywhere else on the card opens it
                    SoundButton(
                        item.id, playing, loaded, progress, palette.accent,
                        stringResource(if (playing) R.string.pause_named else R.string.play_named, item.title),
                        Modifier.fillMaxWidth(if (picture != null) 0.4f else 0.8f),
                        onClick = onPlay,
                    )
                } else if (item.isPlayable) {
                    Icon(Icons.Filled.PlayArrow, null, Modifier.size(40.dp).background(Color(0x99000000), CircleShape).padding(6.dp), tint = Color.White)
                }
            }
            Box(Modifier.fillMaxWidth().height(2.dp).background(palette.ink))
            Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(kindName(item.kind)), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = kindColor(item.kind, palette.dark))
                Text(item.title, style = MaterialTheme.typography.bodyMedium.copy(lineBreak = LineBreak.Heading))
            }
        }
        if (playful) Tape(item.id, Modifier.align(Alignment.TopCenter).width(48.dp).rotate(-5f))
        if (selecting) Box(
            Modifier.align(Alignment.TopEnd).padding(8.dp).size(28.dp).clip(CircleShape)
                .background(if (selected) palette.accent else Color(0x99000000)).semantics { contentDescription = if (selected) "selected" else "not selected" },
            contentAlignment = Alignment.Center,
        ) { if (selected) Icon(Icons.Filled.Check, null, Modifier.size(18.dp), tint = palette.onAccent) }
    }
}
