package de.scriptknight.drollery.ui

import de.scriptknight.drollery.core.DrolleryException
import androidx.compose.material3.LinearProgressIndicator
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import de.scriptknight.drollery.R
import de.scriptknight.drollery.core.Board
import de.scriptknight.drollery.core.Drollery
import de.scriptknight.drollery.core.Item
import de.scriptknight.drollery.explain
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** All soundboards, and making a new one. */
@Composable
fun BoardsScreen(api: Drollery, onBack: () -> Unit, onOpen: (Int) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var boards by remember { mutableStateOf<List<Board>?>(null) }
    var problem by remember { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    var attempt by remember { mutableStateOf(0) }
    var creating by remember { mutableStateOf(false) }

    LaunchedEffect(attempt) {
        problem = ""
        runCatching { withContext(Dispatchers.IO) { api.boards() } }
            .onSuccess { if (it == null) problem = context.getString(R.string.boards_old_server) else boards = it }
            .onFailure { problem = context.explain(it) }
    }

    Column(Modifier.fillMaxSize().wall()) {
        Header(
            stringResource(R.string.soundboards),
            navigation = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
        )
        Column(Modifier.verticalScroll(rememberScrollState()).imePadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (problem.isNotEmpty()) {
                Panel {
                    Text(problem)
                    SecondaryButton(onClick = { attempt++ }) { Text(stringResource(R.string.retry)) }
                }
            }
            val found = boards
            if (found == null) {
                if (problem.isEmpty()) repeat(3) { Placeholder(Modifier.height(72.dp)) }
                return@Column
            }
            if (found.isEmpty()) Empty(stringResource(R.string.boards_none_title), stringResource(R.string.boards_none), WIZARD)
            for (board in found) {
                Row(
                    Modifier.fillMaxWidth().sticker().clickable { onOpen(board.id) }.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Icon(painterResource(R.drawable.ic_boards), null, tint = MaterialTheme.colorScheme.primary)
                    Column {
                        Text(board.name, style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.sounds_n, board.count), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Panel(heading = stringResource(R.string.new_board)) {
                OutlinedTextField(name, { name = it.take(60) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.board_name)) }, singleLine = true)
                PrimaryButton(enabled = name.isNotBlank() && !creating, modifier = Modifier.fillMaxWidth(), onClick = {
                    if (creating) return@PrimaryButton
                    creating = true
                    scope.launch {
                        runCatching { withContext(Dispatchers.IO) { api.createBoard(name.trim()) } }
                            .onSuccess { name = ""; onOpen(it.id) }
                            .onFailure { problem = context.explain(it) }
                        creating = false
                    }
                }) { Text(stringResource(R.string.create)) }
                if (creating) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        }
    }
}

/** A sound's colour, the same one the web app gives it. */
private fun hue(id: Int): Color = Color.hsl(soundHue(id), 0.75f, 0.52f)

/** One soundboard: big buttons to play, and a mode to arrange them. */
@Composable
fun BoardScreen(api: Drollery, id: Int, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val player = rememberRemote()
    val now = watch(player)
    val progress = rememberProgress(player)
    var name by remember(id) { mutableStateOf("") }
    var sounds by remember(id) { mutableStateOf<List<Item>?>(null) }
    var editing by rememberSaveable(id) { mutableStateOf(false) }
    var problem by remember(id) { mutableStateOf("") }
    var removed by remember(id) { mutableStateOf<Pair<Item, Int>?>(null) }      // the sound just taken off, and where it was
    val saving = remember(id) { Mutex() }            // one change at a time reaches the server, in the order they were made
    var confirmed by remember(id) { mutableStateOf(emptyList<Int>()) }        // what the server held when it last said
    var failures by remember(id) { mutableStateOf(0) }                        // changes built on a failed one are dropped

    suspend fun load() {
        runCatching { withContext(Dispatchers.IO) { api.board(id) } }
            .onSuccess { name = it.name; sounds = it.sounds; confirmed = it.sounds.map { s -> s.id } }
            .onFailure { problem = context.explain(it) }
    }
    LaunchedEffect(id) { load() }

    /** Show the new order at once, then tell the server; if that fails, show what the server really holds. */
    fun keep(wanted: List<Item>) {
        sounds = wanted
        problem = ""
        val since = failures
        scope.launch {
            saving.withLock {
                if (since != failures) return@withLock
                val expected = confirmed
                runCatching { withContext(Dispatchers.IO) { api.changeBoard(id, sounds = wanted.map { it.id }, expected = expected) } }
                    .onSuccess { confirmed = it.sounds.map { s -> s.id } }
                    .onFailure {
                        val elsewhere = (it as? DrolleryException)?.status == 409
                        problem = if (elsewhere) context.getString(R.string.err_board_changed) else context.explain(it)
                        removed = null
                        load()                  // before the next change gets its turn
                        failures++              // and what was changed meanwhile was built on the old list
                    }
            }
        }
    }

    Column(Modifier.fillMaxSize().wall()) {
        Header(
            name,
            navigation = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
            actions = {
                IconButton(onClick = { editing = !editing }) {
                    Icon(if (editing) Icons.Filled.Check else Icons.Filled.Edit, stringResource(if (editing) R.string.done_editing else R.string.edit))
                }
            },
        )
        if (problem.isNotEmpty()) Box(Modifier.padding(16.dp)) { Panel { Text(problem, color = MaterialTheme.colorScheme.error) } }
        removed?.let { (sound, at) ->
            UndoBar(
                stringResource(R.string.removed, sound.title),
                onUndo = {
                    removed = null
                    val now = sounds.orEmpty()
                    if (now.none { it.id == sound.id }) keep(now.toMutableList().apply { add(at.coerceIn(0, size), sound) })
                },
                onGone = { removed = null },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
        val found = sounds
        when {
            found == null -> if (problem.isEmpty()) Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                repeat(3) { Placeholder(Modifier.height(96.dp)) }
            }
            editing -> EditBoard(api, id, name, found, ::keep, onRemoved = { sound -> removed = sound to found.indexOf(sound) }, onRenamed = { name = it }, onDeleted = onBack, onProblem = { problem = it })
            found.isEmpty() -> Box(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
                Empty(stringResource(R.string.board_empty_title), doodle = WIZARD) {
                    PrimaryButton(onClick = { editing = true }) { Text(stringResource(R.string.add_sounds)) }
                }
            }
            else -> LazyVerticalGrid(
                columns = GridCells.Adaptive(108.dp), modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(found, key = { it.id }) { item ->
                    val url = item.url?.let(api::absolute)
                    Pad(item, playing = url != null && now.current == url && now.playing, loaded = url != null && now.current == url, progress = progress) {
                        if (url != null) player?.hit(item.id, url, item.title, (item.cardUrl ?: item.thumbUrl)?.let(api::absolute))
                    }
                }
            }
        }
    }
}

/** A soundboard button: a press plays the sound from its start, a press while it sounds stops it. */
private fun Player.hit(item: Int, url: String, title: String, cover: String?) {
    if (currentMediaItem?.mediaId == url && playWhenReady && playbackState != Player.STATE_ENDED) {
        pause()
        seekTo(0)
    } else {
        if (currentMediaItem?.mediaId == url) seekTo(0)
        playOrPause(item, url, title, cover)
    }
}

@Composable
private fun Pad(item: Item, playing: Boolean, loaded: Boolean, progress: Float, onHit: () -> Unit) {
    val palette = LocalPalette.current
    val label = stringResource(if (playing) R.string.stop_named else R.string.play_named, item.title)
    Column(
        Modifier.fillMaxWidth().sticker(fill = soundTint(item.id, palette.panel, 0.18f)).padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SoundButton(item.id, playing, loaded, progress, palette.accent, label, Modifier.fillMaxWidth(), onClick = onHit)
        Text(item.title, Modifier.clickable(onClick = onHit), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge, minLines = 2, maxLines = 3, overflow = TextOverflow.Ellipsis)
    }
}

private val ROW = 64.dp

@Composable
private fun EditBoard(
    api: Drollery,
    id: Int,
    name: String,
    sounds: List<Item>,
    keep: (List<Item>) -> Unit,
    onRemoved: (Item) -> Unit,
    onRenamed: (String) -> Unit,
    onDeleted: () -> Unit,
    onProblem: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var newName by remember(name) { mutableStateOf(name) }
    var query by rememberSaveable { mutableStateOf("") }
    var all by remember { mutableStateOf(listOf<Item>()) }
    var asking by remember { mutableStateOf(false) }

    LaunchedEffect(query) {
        kotlinx.coroutines.delay(300)
        runCatching { withContext(Dispatchers.IO) { api.items(query, "audio", limit = 60) } }.onSuccess { all = it }.onFailure { onProblem(context.explain(it)) }
    }

    Column(Modifier.verticalScroll(rememberScrollState()).imePadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (sounds.isNotEmpty()) {
            Panel {
                Text(stringResource(R.string.arrange_hint), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Arrange(sounds, keep, onRemoved)
            }
        }
        Panel(heading = stringResource(R.string.add_sounds)) {
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.search)) }, singleLine = true)
            val on = sounds.map { it.id }.toSet()
            val others = all.filter { it.id !in on }
            if (others.isEmpty()) Text(stringResource(R.string.no_other_sounds), color = MaterialTheme.colorScheme.onSurfaceVariant)
            for (item in others.take(30)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.size(20.dp).clip(CircleShape).background(hue(item.id)))
                    Text(item.title, Modifier.weight(1f))
                    val label = stringResource(R.string.add_named, item.title)
                    SecondaryButton(onClick = { keep(sounds + item) }, modifier = Modifier.semantics { contentDescription = label }) { Text("+") }
                }
            }
        }
        Panel {
            OutlinedTextField(newName, { newName = it.take(60) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.board_name)) }, singleLine = true)
            SecondaryButton(enabled = newName.isNotBlank() && newName != name, onClick = {
                scope.launch {
                    runCatching { withContext(Dispatchers.IO) { api.changeBoard(id, name = newName.trim()) } }
                        .onSuccess { onRenamed(it.name) }.onFailure { onProblem(context.explain(it)) }
                }
            }) { Text(stringResource(R.string.rename)) }
            SecondaryButton(onClick = { asking = true }) { Text(stringResource(R.string.delete_board), color = MaterialTheme.colorScheme.error) }
        }
    }
    if (asking) {
        StickerDialog(
            onDismissRequest = { asking = false },
            text = { Text(stringResource(R.string.delete_board_ask, name)) },
            confirmButton = {
                SecondaryButton(onClick = {
                    asking = false
                    scope.launch {
                        runCatching { withContext(Dispatchers.IO) { api.deleteBoard(id) } }.onSuccess { onDeleted() }.onFailure { onProblem(context.explain(it)) }
                    }
                }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { SecondaryButton(onClick = { asking = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** The sounds as a list to put in order: drag one by its handle, or step it up and down. */
@Composable
private fun Arrange(sounds: List<Item>, keep: (List<Item>) -> Unit, onRemoved: (Item) -> Unit) {
    val rowPixels = with(LocalDensity.current) { ROW.toPx() }
    // what is on screen while a finger drags; the server hears about it when the finger lifts
    var order by remember(sounds) { mutableStateOf(sounds) }
    var dragged by remember(sounds) { mutableStateOf<Int?>(null) }

    fun moved(list: List<Item>, from: Int, to: Int) = list.toMutableList().apply { add(to, removeAt(from)) }

    Column {
        order.forEachIndexed { index, item ->
            key(item.id) {
                Row(
                    Modifier.fillMaxWidth().height(ROW)
                        .background(if (dragged == item.id) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val handle = stringResource(R.string.drag_named, item.title)
                    Box(
                        Modifier.size(48.dp).semantics { contentDescription = handle }.pointerInput(item.id, sounds) {
                            var travelled = 0f
                            detectDragGestures(
                                onDragStart = { dragged = item.id; travelled = 0f },
                                onDrag = { change, amount ->
                                    change.consume()
                                    travelled += amount.y
                                    // `order` is read here, not what was last drawn: a fast finger moves several rows between two frames
                                    while (travelled > rowPixels * 0.6f || travelled < -rowPixels * 0.6f) {
                                        val step = if (travelled > 0) 1 else -1
                                        val at = order.indexOfFirst { it.id == item.id }
                                        if (at + step !in order.indices) break
                                        order = moved(order, at, at + step)
                                        travelled -= step * rowPixels
                                    }
                                },
                                onDragEnd = { dragged = null; if (order != sounds) keep(order) },
                                onDragCancel = { dragged = null; order = sounds },
                            )
                        },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Filled.Menu, null) }
                    Box(Modifier.padding(end = 10.dp).size(16.dp).clip(CircleShape).background(hue(item.id)))
                    Text(item.title, Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    IconButton(enabled = index > 0, onClick = { keep(moved(order, index, index - 1)) }) {
                        Icon(Icons.Filled.KeyboardArrowUp, stringResource(R.string.up_named, item.title))
                    }
                    IconButton(enabled = index < order.lastIndex, onClick = { keep(moved(order, index, index + 1)) }) {
                        Icon(Icons.Filled.KeyboardArrowDown, stringResource(R.string.down_named, item.title))
                    }
                    IconButton(onClick = { onRemoved(item); keep(order - item) }) { Icon(Icons.Filled.Close, stringResource(R.string.remove_named, item.title)) }
                }
            }
        }
    }
}

/** From a sound's own page: choose a soundboard (or name a new one) to put it on. */
@Composable
fun AddToBoard(api: Drollery, item: Item, onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var boards by remember { mutableStateOf<List<Board>?>(null) }
    var name by remember { mutableStateOf("") }
    var problem by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        runCatching { withContext(Dispatchers.IO) { api.boards() } }
            .onSuccess { if (it == null) problem = context.getString(R.string.boards_old_server) else boards = it }
            .onFailure { problem = context.explain(it) }
    }

    fun put(boardId: Int?) {
        if (busy) return
        busy = true
        problem = ""
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    api.addToBoard(boardId ?: api.createBoard(name.trim()).id, item.id)
                }
            }.onSuccess {
                Toast.makeText(context, context.getString(R.string.added_to, it.name), Toast.LENGTH_SHORT).show()
                onDone()
            }.onFailure { problem = context.explain(it) }
            busy = false
        }
    }

    StickerDialog(
        onDismissRequest = onDone,
        title = { Text(stringResource(R.string.add_to_board)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (problem.isNotEmpty()) Text(problem, color = MaterialTheme.colorScheme.error)
                val found = boards ?: return@Column
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                for (board in found) SecondaryButton(onClick = { put(board.id) }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text(board.name) }
                OutlinedTextField(name, { name = it.take(60) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.new_board)) }, singleLine = true)
                PrimaryButton(onClick = { put(null) }, enabled = name.isNotBlank() && !busy, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.create)) }
            }
        },
        confirmButton = { SecondaryButton(onClick = onDone) { Text(stringResource(R.string.cancel)) } },
    )
}
