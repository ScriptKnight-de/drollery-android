package de.scriptknight.drollery.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil.compose.AsyncImage
import de.scriptknight.drollery.R
import de.scriptknight.drollery.core.Drollery
import de.scriptknight.drollery.core.Item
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    model: LibraryModel,
    absolute: (String) -> String,
    explain: (Throwable) -> String,
    onOpen: (Item) -> Unit,
    onAdd: () -> Unit,
    onSettings: () -> Unit,
    grid: LazyGridState = rememberLazyGridState(),
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Drollery") },
                actions = {
                    IconButton(onClick = { model.reload() }) { Icon(Icons.Filled.Refresh, stringResource(R.string.refresh)) }
                    IconButton(onClick = onSettings) { Icon(Icons.Filled.Settings, stringResource(R.string.settings)) }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onAdd, containerColor = MaterialTheme.colorScheme.primaryContainer) { Icon(Icons.Filled.Add, stringResource(R.string.add)) }
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            OutlinedTextField(
                model.query, model::search, Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                placeholder = { Text(stringResource(R.string.search)) }, leadingIcon = { Icon(Icons.Filled.Search, null) }, singleLine = true,
            )
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((value, label) in KINDS) {
                    FilterChip(selected = model.kind == value, onClick = { model.filter(value) }, label = { Text(stringResource(label)) })
                }
            }
            val failure = model.error
            if (failure != null) {
                Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(explain(failure), color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
                    TextButton(onClick = { model.reload() }) { Text(stringResource(R.string.retry)) }
                }
            } else if (model.items.isEmpty() && !model.loading) {
                Text(stringResource(R.string.empty), Modifier.fillMaxWidth().padding(40.dp), textAlign = TextAlign.Center)
            }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(112.dp), state = grid, modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 88.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(model.items, key = { _, item -> item.id }) { index, item ->
                    if (index >= model.items.size - 12) LaunchedEffect(model.items.size) { model.more() }
                    Tile(item, absolute) { onOpen(item) }
                }
            }
            if (model.loading && model.items.isEmpty()) CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
        }
    }
}

@Composable
private fun Tile(item: Item, absolute: (String) -> String, onClick: () -> Unit) {
    Card(Modifier.clickable(onClick = onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
            val picture = item.cardUrl ?: item.thumbUrl
            if (picture != null) AsyncImage(absolute(picture), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            if (item.isPlayable) Icon(Icons.Filled.PlayArrow, null, Modifier.size(40.dp).background(Color(0x99000000), CircleShape).padding(6.dp), tint = Color.White)
        }
        Text(item.title, Modifier.padding(8.dp), style = MaterialTheme.typography.labelMedium, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
