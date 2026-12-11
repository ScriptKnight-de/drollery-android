package de.scriptknight.drollery.ui

import androidx.compose.foundation.background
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
        items = emptyList(); query = ""; kind = ""; error = null; api = null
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LibraryScreen(
    model: LibraryModel,
    absolute: (String) -> String,
    explain: (Throwable) -> String,
    onOpen: (Item) -> Unit,
    onAdd: () -> Unit,
    onSettings: () -> Unit,
    onBoards: () -> Unit,
    grid: LazyGridState = rememberLazyGridState(),
) {
    val palette = LocalPalette.current
    val cards = LocalContext.current.drollery.looks.look.cards
    val player = rememberRemote()                       // sounds play right from their cards
    val now = watch(player)
    Box(Modifier.fillMaxSize().wall()) {
        Column(Modifier.fillMaxSize()) {
            Header("Drollery") {
                IconButton(onClick = onBoards) { Icon(painterResource(R.drawable.ic_boards), stringResource(R.string.soundboards)) }
                IconButton(onClick = { model.reload() }) { Icon(Icons.Filled.Refresh, stringResource(R.string.refresh)) }
                IconButton(onClick = onSettings) { Icon(Icons.Filled.Settings, stringResource(R.string.settings)) }
            }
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
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        if (model.loading) Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                        else Panel { Text(stringResource(R.string.empty)) }
                    }
                }
                itemsIndexed(model.items, key = { _, item -> item.id }) { index, item ->
                    if (index >= model.items.size - 12) LaunchedEffect(model.items.size) { model.more() }
                    val sound = item.url?.takeIf { item.kind == "audio" }?.let(absolute)
                    Tile(
                        item, index, absolute,
                        playing = sound != null && now.current == sound && now.playing,
                        onPlay = sound?.let { url -> { player?.playOrPause(url, item.title, (item.cardUrl ?: item.thumbUrl)?.let(absolute)); Unit } },
                    ) { onOpen(item) }
                }
            }
        }
        FloatingActionButton(
            onClick = onAdd, containerColor = palette.accent, contentColor = palette.onAccent,
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
        ) { Icon(Icons.Filled.Add, stringResource(R.string.add)) }
    }
}

private const val MOVING_GIF_BYTES = 15L * 1024 * 1024

/** One card: the picture, what kind of thing it is, and its whole title. */
@Composable
private fun Tile(item: Item, index: Int, absolute: (String) -> String, playing: Boolean, onPlay: (() -> Unit)?, onClick: () -> Unit) {
    val palette = LocalPalette.current
    val playful = palette.style == Style.PLAYFUL
    // taped to the wall a little crooked, each its own way
    val tilt = if (playful) listOf(-1.4f, 1.1f, -0.5f, 1.6f, -1f)[index % 5] else 0f
    Box(Modifier.rotate(tilt)) {
        Column(Modifier.padding(top = if (playful) 6.dp else 0.dp).fillMaxWidth().sticker().clickable(onClick = onClick)) {
            Box(Modifier.fillMaxWidth().aspectRatio(1f).background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
                val picture = item.cardUrl ?: item.thumbUrl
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
                    val label = stringResource(if (playing) R.string.pause_named else R.string.play_named, item.title)
                    Box(
                        Modifier.size(60.dp).clip(CircleShape).background(if (playing) palette.accent else Color(0xB3000000))
                            .clickable(onClick = onPlay).semantics { contentDescription = label },
                        contentAlignment = Alignment.Center,
                    ) {
                        val tint = if (playing) palette.onAccent else Color.White
                        if (playing) Icon(painterResource(R.drawable.ic_pause), null, Modifier.size(34.dp), tint = tint)
                        else Icon(Icons.Filled.PlayArrow, null, Modifier.size(38.dp), tint = tint)
                    }
                } else if (item.isPlayable) {
                    Icon(Icons.Filled.PlayArrow, null, Modifier.size(40.dp).background(Color(0x99000000), CircleShape).padding(6.dp), tint = Color.White)
                }
            }
            Box(Modifier.fillMaxWidth().height(2.dp).background(palette.ink))
            Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(kindName(item.kind)), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = kindColor(item.kind, palette.dark))
                Text(item.title, style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (playful) Tape(item.id, Modifier.align(Alignment.TopCenter).width(48.dp).rotate(-5f))
    }
}
