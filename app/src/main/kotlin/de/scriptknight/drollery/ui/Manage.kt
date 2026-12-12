package de.scriptknight.drollery.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.clickable
import de.scriptknight.drollery.R
import de.scriptknight.drollery.core.Candidate
import de.scriptknight.drollery.core.Drollery
import de.scriptknight.drollery.core.Item
import de.scriptknight.drollery.core.Person
import de.scriptknight.drollery.core.parseTags
import de.scriptknight.drollery.explain
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Typing tags: each one becomes a label of its own when a space, comma or the keyboard's button ends it. Tags that are
 * already in use are offered while typing, and a label is removed with its cross.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun TagField(tags: List<String>, onChange: (List<String>) -> Unit, api: Drollery?, modifier: Modifier = Modifier, label: String = stringResource(R.string.add_tag)) {
    var text by remember { mutableStateOf("") }
    var ideas by remember { mutableStateOf(listOf<String>()) }
    fun commit(raw: String) {
        val more = parseTags(raw)
        if (more.isNotEmpty()) onChange((tags + more).distinct())
        text = ""
    }
    LaunchedEffect(text, api) {
        delay(200)
        ideas = if (api == null) emptyList() else runCatching { withContext(Dispatchers.IO) { api.tags(text.trim().trimStart('#'), 12) } }.getOrDefault(emptyList())
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (tags.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (tag in tags) InputChip(
                selected = true, onClick = { onChange(tags - tag) }, label = { Text("#$tag") },
                trailingIcon = { Icon(Icons.Filled.Close, stringResource(R.string.remove_tag, tag), Modifier.padding(0.dp)) },
            )
        }
        OutlinedTextField(
            text, { value -> if (value.any { it == ' ' || it == ',' || it == '\n' || it == ';' }) commit(value) else text = value },
            Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { commit(text) }),
        )
        val offered = ideas.filter { it !in tags }
        if (offered.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (tag in offered) SuggestionChip(onClick = { onChange((tags + tag).distinct()); text = "" }, label = { Text("#$tag") })
        }
    }
}

/**
 * Choose people: search by name, tap to choose or drop, and make a new one from what was typed. [chosen] holds the ids;
 * [known] are people to show even when the search would not list them.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PeopleChooser(api: Drollery, chosen: List<Int>, known: List<Person>, onChange: (List<Int>) -> Unit, explain: (Throwable) -> String) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var found by remember { mutableStateOf(listOf<Person>()) }
    var made by remember { mutableStateOf(listOf<Person>()) }
    var problem by remember { mutableStateOf("") }
    LaunchedEffect(query) {
        delay(200)
        runCatching { withContext(Dispatchers.IO) { api.people(query.trim(), 50) } }.onSuccess { found = it }.onFailure { problem = explain(it) }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.search_people)) }, singleLine = true)
        val shown = (known + made + found).distinctBy { it.id }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (person in shown) FilterChip(
                selected = person.id in chosen, onClick = { onChange(if (person.id in chosen) chosen - person.id else chosen + person.id) },
                label = { Text(person.name) },
            )
        }
        val typed = query.trim()
        if (typed.isNotEmpty() && shown.none { it.name.equals(typed, ignoreCase = true) }) {
            TextButton(onClick = {
                scope.launch {
                    runCatching { withContext(Dispatchers.IO) { api.createPerson(typed) } }
                        .onSuccess { made = made + it; onChange(chosen + it.id); query = "" }
                        .onFailure { problem = explain(it) }
                }
            }) { Text(stringResource(R.string.create_person, typed)) }
        }
        if (problem.isNotEmpty()) Text(problem, color = MaterialTheme.colorScheme.error)
    }
}

/** The people of the server, and a place to make a new one. */
@Composable
fun PeopleScreen(api: Drollery, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var alias by remember { mutableStateOf("") }
    var first by remember { mutableStateOf("") }
    var last by remember { mutableStateOf("") }
    var all by remember { mutableStateOf(listOf<Person>()) }
    var query by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(query) {
        delay(200)
        runCatching { withContext(Dispatchers.IO) { api.people(query.trim(), 50) } }.onSuccess { all = it }.onFailure { message = context.explain(it); failed = true }
    }
    Column(Modifier.fillMaxSize().wall()) {
        Header(stringResource(R.string.people), navigation = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Panel(heading = stringResource(R.string.new_person)) {
                OutlinedTextField(alias, { alias = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.alias)) }, singleLine = true)
                OutlinedTextField(first, { first = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.first_name)) }, singleLine = true)
                OutlinedTextField(last, { last = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.surname)) }, singleLine = true)
                PrimaryButton(enabled = alias.isNotBlank() || first.isNotBlank() || last.isNotBlank(), onClick = {
                    scope.launch {
                        runCatching { withContext(Dispatchers.IO) { api.createPerson(alias, first, last) } }
                            .onSuccess { message = context.getString(R.string.person_added, it.name); failed = false; alias = ""; first = ""; last = ""; all = listOf(it) + all }
                            .onFailure { message = context.explain(it); failed = true }
                    }
                }) { Text(stringResource(R.string.create)) }
                if (message.isNotEmpty()) Text(message, color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
            }
            Panel(heading = stringResource(R.string.people)) {
                OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.search_people)) }, singleLine = true)
                if (all.isEmpty()) Text(stringResource(R.string.no_people))
                for (person in all) Text(person.name, Modifier.fillMaxWidth().padding(vertical = 6.dp), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

/** Ask the server to run an AI step on one item. */
@Composable
fun TaskButtons(api: Drollery, item: Item, onMessage: (String) -> Unit, onFailure: (Throwable) -> Unit, onLookup: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    fun start(step: String) = scope.launch {
        runCatching { withContext(Dispatchers.IO) { api.process(item.id, step) } }
            .onSuccess { onMessage(context.getString(if (it.isEmpty()) R.string.nothing_queued else R.string.queued)) }
            .onFailure(onFailure)
    }
    Panel(heading = stringResource(R.string.tasks)) {
        FlowRowButtons {
            if (item.kind != "album" && item.kind != "movie") SecondaryButton(onClick = { start("describe") }) { Text(stringResource(R.string.task_describe)) }
            if (item.kind in listOf("audio", "video", "album")) SecondaryButton(onClick = { start("transcribe") }) { Text(stringResource(R.string.task_transcribe)) }
            if (item.kind == "album" || item.kind == "movie") SecondaryButton(onClick = onLookup) { Text(stringResource(R.string.task_lookup)) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlowRowButtons(content: @Composable () -> Unit) =
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { content() }

/** The online search for an album or movie: pick a match, then what to take over from it. */
@Composable
fun LookupDialog(api: Drollery, item: Item, onClose: (changed: Boolean) -> Unit, explain: (Throwable) -> String) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var found by remember { mutableStateOf<List<Candidate>?>(null) }
    var chosen by remember { mutableStateOf<Candidate?>(null) }
    var problem by remember { mutableStateOf("") }
    var working by remember { mutableStateOf(false) }
    val album = item.kind == "album"
    val take = remember { mutableStateListOf("details", if (album) "cover" else "poster") }
    fun search() = scope.launch {
        working = true; problem = ""
        runCatching { withContext(Dispatchers.IO) { api.candidates(item.id, query.trim()) } }.onSuccess { found = it }.onFailure { problem = explain(it) }
        working = false
    }
    LaunchedEffect(Unit) { search() }
    AlertDialog(
        onDismissRequest = { onClose(false) },
        title = { Text(stringResource(R.string.task_lookup)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val pick = chosen
                if (pick == null) {
                    OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.search)) }, singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { search() }))
                    if (working) Text(stringResource(R.string.searching))
                    if (problem.isNotEmpty()) Text(problem, color = MaterialTheme.colorScheme.error)
                    if (found?.isEmpty() == true && !working && problem.isEmpty()) Text(stringResource(R.string.no_matches))
                    for (c in found.orEmpty()) Column(Modifier.fillMaxWidth().clickable { chosen = c }.padding(vertical = 6.dp)) {
                        Text(listOf(c.title, c.year).filter { it.isNotBlank() }.joinToString(" · "), style = MaterialTheme.typography.titleMedium)
                        Text(listOf(c.by, c.note).filter { it.isNotBlank() }.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    Text(pick.title, style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.take_over))
                    val options = if (album) listOf("title" to R.string.take_title, "artist" to R.string.take_artist, "details" to R.string.take_details, "cover" to R.string.take_cover, "tracks" to R.string.take_tracks)
                    else listOf("title" to R.string.take_title, "plot" to R.string.take_plot, "details" to R.string.take_details, "poster" to R.string.take_poster)
                    for ((key, label) in options) Row(Modifier.fillMaxWidth().clickable { if (key in take) take.remove(key) else take.add(key) }, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Checkbox(key in take, { if (it) take.add(key) else take.remove(key) })
                        Text(stringResource(label))
                    }
                    if (problem.isNotEmpty()) Text(problem, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            val pick = chosen
            if (pick != null) TextButton(enabled = take.isNotEmpty() && !working, onClick = {
                scope.launch {
                    working = true; problem = ""
                    runCatching { withContext(Dispatchers.IO) { api.takeOver(item.id, pick.ref, take.toList()) } }
                        .onSuccess { onClose(true) }.onFailure { problem = explain(it) }
                    working = false
                }
            }) { Text(stringResource(R.string.take_over_button)) }
            else TextButton(onClick = { search() }) { Text(stringResource(R.string.search)) }
        },
        dismissButton = { TextButton(onClick = { if (chosen != null) chosen = null else onClose(false) }) { Text(stringResource(if (chosen != null) R.string.back else R.string.cancel)) } },
    )
}

private enum class Pick { NONE, TAGS, PEOPLE, TASKS, DELETE }

/** What can be done with the cards picked in the library: tag them, add people, start AI steps, delete. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SelectionBar(model: LibraryModel, explain: (Throwable) -> String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pick by remember { mutableStateOf(Pick.NONE) }
    var tags by remember { mutableStateOf(listOf<String>()) }
    var people by remember { mutableStateOf(listOf<Int>()) }
    var notice by remember { mutableStateOf("") }
    var undo by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val api = model.api
    val n = model.selected.size

    fun run(action: String, step: String = "", then: () -> Unit = {}) {
        val server = api ?: return
        val ids = model.selected.toList()
        busy = true
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { server.bulk(ids, action, tags, people, step) } }
                .onSuccess {
                    notice = context.getString(when (action) {
                        "delete" -> R.string.bulk_deleted
                        "ai" -> R.string.bulk_queued
                        else -> R.string.bulk_done
                    }, it.done)
                    if (it.done == 0) notice = context.getString(R.string.bulk_none)
                    undo = it.undo
                    pick = Pick.NONE; tags = emptyList(); people = emptyList()
                    model.clearSelection(); model.reload(); then()
                }
                .onFailure { notice = explain(it); undo = null; pick = Pick.NONE }
            busy = false
        }
    }

    Column(modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (notice.isNotEmpty()) Panel {
            Text(notice)
            undo?.let { token ->
                TextButton(onClick = {
                    scope.launch {
                        runCatching { withContext(Dispatchers.IO) { api?.undo(token) } }.onSuccess { notice = ""; model.reload() }.onFailure { notice = explain(it) }
                        undo = null
                    }
                }) { Text(stringResource(R.string.undo)) }
            }
        }
        if (n > 0) Panel {
            FlowRowButtons {
                SecondaryButton(onClick = { pick = Pick.TAGS }) { Text(stringResource(R.string.bulk_tags)) }
                SecondaryButton(onClick = { pick = Pick.PEOPLE }) { Text(stringResource(R.string.bulk_people)) }
                SecondaryButton(onClick = { pick = Pick.TASKS }) { Text(stringResource(R.string.bulk_tasks)) }
                SecondaryButton(onClick = { pick = Pick.DELETE }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
            }
        }
    }
    LaunchedEffect(notice, undo) { if (notice.isNotEmpty()) { delay(12_000); notice = ""; undo = null } }

    val close = { pick = Pick.NONE; tags = emptyList(); people = emptyList() }
    when (pick) {
        Pick.NONE -> {}
        Pick.TAGS -> AlertDialog(
            onDismissRequest = close, title = { Text(stringResource(R.string.bulk_tags)) },
            text = { Column(Modifier.verticalScroll(rememberScrollState())) { TagField(tags, { tags = it }, api) } },
            confirmButton = { TextButton(enabled = tags.isNotEmpty() && !busy, onClick = { run("tag_add") }) { Text(stringResource(R.string.add_to_selected, n)) } },
            dismissButton = {
                Row {
                    TextButton(enabled = tags.isNotEmpty() && !busy, onClick = { run("tag_remove") }) { Text(stringResource(R.string.remove_from_selected, n)) }
                    TextButton(onClick = close) { Text(stringResource(R.string.cancel)) }
                }
            },
        )
        Pick.PEOPLE -> AlertDialog(
            onDismissRequest = close, title = { Text(stringResource(R.string.bulk_people)) },
            text = { Column(Modifier.verticalScroll(rememberScrollState())) { if (api != null) PeopleChooser(api, people, emptyList(), { people = it }, explain) } },
            confirmButton = { TextButton(enabled = people.isNotEmpty() && !busy, onClick = { run("person_add") }) { Text(stringResource(R.string.add_to_selected, n)) } },
            dismissButton = {
                Row {
                    TextButton(enabled = people.isNotEmpty() && !busy, onClick = { run("person_remove") }) { Text(stringResource(R.string.remove_from_selected, n)) }
                    TextButton(onClick = close) { Text(stringResource(R.string.cancel)) }
                }
            },
        )
        Pick.TASKS -> AlertDialog(
            onDismissRequest = close, title = { Text(stringResource(R.string.bulk_tasks)) },
            text = {
                Column {
                    TextButton(onClick = { run("ai", "describe") }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.task_describe)) }
                    TextButton(onClick = { run("ai", "transcribe") }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.task_transcribe)) }
                    TextButton(onClick = { run("ai") }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.describe_both)) }
                }
            },
            confirmButton = { TextButton(onClick = close) { Text(stringResource(R.string.cancel)) } },
        )
        Pick.DELETE -> AlertDialog(
            onDismissRequest = close, text = { Text(stringResource(R.string.delete_selected_ask, n)) },
            confirmButton = { TextButton(enabled = !busy, onClick = { run("delete") }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = close) { Text(stringResource(R.string.cancel)) } },
        )
    }
}
