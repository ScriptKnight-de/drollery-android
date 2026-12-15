package de.scriptknight.drollery.ui

import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.foundation.background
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
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import de.scriptknight.drollery.body
import de.scriptknight.drollery.describeFile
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
import de.scriptknight.drollery.core.Queued
import de.scriptknight.drollery.core.Person
import de.scriptknight.drollery.core.ShareLink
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
    var creating by remember { mutableStateOf(false) }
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
                label = { Text(person.name) }, leadingIcon = { Avatar(person, api, 22.dp) },
            )
        }
        val typed = query.trim()
        if (typed.isNotEmpty() && shown.none { it.name.equals(typed, ignoreCase = true) }) {
            TextButton(enabled = !creating, onClick = {
                if (creating) return@TextButton
                creating = true
                scope.launch {
                    runCatching { withContext(Dispatchers.IO) { api.createPerson(typed) } }
                        .onSuccess { made = made + it; onChange(chosen + it.id); query = "" }
                        .onFailure { problem = explain(it) }
                    creating = false
                }
            }) { Text(stringResource(R.string.create_person, typed)) }
            if (creating) LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        if (problem.isNotEmpty()) Text(problem, color = MaterialTheme.colorScheme.error)
    }
}

private val GENDERS = listOf("female" to R.string.gender_female, "male" to R.string.gender_male, "nonbinary" to R.string.gender_nonbinary, "other" to R.string.gender_other)

/** The people of the server, and the form for a new one with every field the web app has, picture included. */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun PeopleScreen(api: Drollery, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var alias by remember { mutableStateOf("") }
    var first by remember { mutableStateOf("") }
    var last by remember { mutableStateOf("") }
    var birthday by remember { mutableStateOf("") }
    var gender by remember { mutableStateOf("") }
    var link by remember { mutableStateOf("") }
    var pictureUrl by remember { mutableStateOf("") }
    var picture by remember { mutableStateOf<android.net.Uri?>(null) }
    var picking by remember { mutableStateOf(false) }
    var all by remember { mutableStateOf(listOf<Person>()) }
    var query by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var failed by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Int?>(null) }          // the person being changed; null = a new one
    var current by remember { mutableStateOf<String?>(null) }       // the picture they have now
    var removePicture by remember { mutableStateOf(false) }
    val choose = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.GetContent()) { if (it != null) picture = it }
    LaunchedEffect(query, message) {
        delay(200)
        runCatching { withContext(Dispatchers.IO) { api.people(query.trim(), 50) } }.onSuccess { all = it }
    }
    fun clear() {
        alias = ""; first = ""; last = ""; birthday = ""; gender = ""; link = ""; pictureUrl = ""; picture = null
        editing = null; current = null; removePicture = false
    }
    fun edit(person: Person) {
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { api.person(person.id) } }.onSuccess {
                clear()
                editing = it.id; alias = it.name; first = it.firstName; last = it.surname; birthday = it.birthday; gender = it.gender; link = it.link; current = it.picture
                message = ""
            }.onFailure { message = context.explain(it); failed = true }
        }
    }
    fun save() {
        busy = true
        val id = editing
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val person = if (id == null) api.createPerson(alias, first, last, birthday, gender, link, if (picture == null) pictureUrl else "")
                    else api.editPerson(id, alias, first, last, birthday, gender, link, if (picture == null) pictureUrl else "", removePicture && picture == null).let { Person(it.id, it.name) }
                    picture?.let { uri -> context.describeFile(uri).let { f -> api.setPersonPicture(person.id, f.name, context.body(f)) } }
                    person
                }
            }.onSuccess {
                message = context.getString(if (id == null) R.string.person_added else R.string.person_saved, it.name); failed = false
                clear()
            }.onFailure { message = context.explain(it); failed = true }
            busy = false
        }
    }
    Column(Modifier.fillMaxSize().wall()) {
        Header(stringResource(R.string.people), navigation = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Panel(heading = stringResource(if (editing == null) R.string.new_person else R.string.edit_person)) {
                Group(R.string.name_group)
                OutlinedTextField(alias, { alias = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.alias)) }, singleLine = true)
                OutlinedTextField(first, { first = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.first_name)) }, singleLine = true)
                OutlinedTextField(last, { last = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.surname)) }, singleLine = true)
                Group(R.string.details)
                Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(birthday, { birthday = it }, Modifier.weight(1f), label = { Text(stringResource(R.string.birthday)) }, placeholder = { Text("YYYY-MM-DD") }, singleLine = true)
                    SecondaryButton(onClick = { picking = true }) { Text(stringResource(R.string.pick_date)) }
                }
                Text(stringResource(R.string.gender), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((value, label) in GENDERS) FilterChip(selected = gender == value, onClick = { gender = if (gender == value) "" else value }, label = { Text(stringResource(label)) })
                }
                OutlinedTextField(link, { link = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.social_link)) }, singleLine = true)
                Group(R.string.picture)
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    val shown: Any? = picture ?: current?.takeIf { !removePicture }?.let { api.absolute(it) }
                    if (shown != null) coil.compose.AsyncImage(shown, null, Modifier.size(64.dp).clip(androidx.compose.foundation.shape.CircleShape), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                    SecondaryButton(onClick = { choose.launch("image/*") }) { Text(stringResource(if (shown == null) R.string.choose_picture else R.string.change_picture)) }
                    if (shown != null) TextButton(onClick = { if (picture != null) picture = null else removePicture = true }) { Text(stringResource(R.string.remove_picture)) }
                }
                if (picture == null) OutlinedTextField(pictureUrl, { pictureUrl = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.picture_link)) }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrimaryButton(enabled = !busy && (alias.isNotBlank() || first.isNotBlank() || last.isNotBlank()), onClick = ::save) { Text(stringResource(if (editing == null) R.string.create else R.string.save)) }
                    if (editing != null) SecondaryButton(onClick = { clear() }) { Text(stringResource(R.string.cancel)) }
                }
                if (message.isNotEmpty()) Text(message, color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
            }
            Panel(heading = stringResource(R.string.people)) {
                OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.search_people)) }, singleLine = true)
                if (all.isEmpty()) Text(stringResource(R.string.no_people))
                for (person in all) Row(Modifier.fillMaxWidth().clickable { edit(person) }.padding(vertical = 4.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Avatar(person, api, 40.dp)
                    Text(person.name, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
    if (picking) {
        val state = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { birthday = java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneOffset.UTC).toLocalDate().toString() }
                    picking = false
                }) { Text(stringResource(R.string.save)) }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text(stringResource(R.string.cancel)) } },
        ) { DatePicker(state) }
    }
}

/** The heading of one group of fields in a form. */
@Composable
private fun Group(title: Int) {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Text(stringResource(title), style = MaterialTheme.typography.titleSmall)
}

/** What to say after asking for an AI step. The server only says that nothing was queued; the reason is worked out here. */
internal fun whyNothing(api: Drollery, item: Item, step: String, answer: Queued): Int = when {
    answer.steps.isNotEmpty() -> R.string.queued
    answer.busy -> R.string.nothing_busy
    step != "transcribe" -> R.string.nothing_no_model
    item.kind == "video" -> R.string.nothing_no_sound
    item.kind == "album" && runCatching {
        api.album(item.id)?.tracks.orEmpty().let { tracks -> tracks.isNotEmpty() && tracks.all { api.transcribed(item.id, it.id) } }
    }.getOrDefault(false) -> R.string.nothing_all_done
    else -> R.string.nothing_no_model
}

/** Ask the server to run an AI step on one item. */
@Composable
fun TaskButtons(api: Drollery, item: Item, onMessage: (String) -> Unit, onFailure: (Throwable) -> Unit, onLookup: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var starting by remember { mutableStateOf(false) }
    fun start(step: String) {
        if (starting) return
        starting = true
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { api.process(item.id, step).let { it to whyNothing(api, item, step, it) } } }
                .onSuccess { (_, why) -> onMessage(context.getString(why)) }
                .onFailure(onFailure)
            starting = false
        }
    }
    Panel(heading = stringResource(R.string.tasks)) {
        FlowRowButtons {
            if (item.kind != "album" && item.kind != "movie") SecondaryButton(enabled = !starting, onClick = { start("describe") }) { Text(stringResource(R.string.task_describe)) }
            if (item.kind in listOf("audio", "video", "album")) SecondaryButton(enabled = !starting, onClick = { start("transcribe") }) { Text(stringResource(R.string.task_transcribe)) }
            if (item.kind == "album" || item.kind == "movie") SecondaryButton(onClick = onLookup) { Text(stringResource(R.string.task_lookup)) }
        }
        if (starting) LinearProgressIndicator(Modifier.fillMaxWidth())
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
    StickerDialog(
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
            if (pick != null) SecondaryButton(enabled = take.isNotEmpty() && !working, onClick = {
                scope.launch {
                    working = true; problem = ""
                    runCatching { withContext(Dispatchers.IO) { api.takeOver(item.id, pick.ref, take.toList()) } }
                        .onSuccess { onClose(true) }.onFailure { problem = explain(it) }
                    working = false
                }
            }) { Text(stringResource(R.string.take_over_button)) }
            else SecondaryButton(onClick = { search() }) { Text(stringResource(R.string.search)) }
        },
        dismissButton = { SecondaryButton(onClick = { if (chosen != null) chosen = null else onClose(false) }) { Text(stringResource(if (chosen != null) R.string.back else R.string.cancel)) } },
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
                    val said = when (action) {
                        "delete" -> R.string.bulk_deleted
                        "ai" -> R.string.bulk_queued
                        else -> R.string.bulk_done
                    }
                    model.notice = Notice(if (it.done == 0) context.getString(R.string.bulk_none) else context.getString(said, it.done), it.undo)
                    pick = Pick.NONE; tags = emptyList(); people = emptyList()
                    model.clearSelection(); model.reload(); then()
                }
                .onFailure { model.notice = Notice(explain(it)); pick = Pick.NONE }
            busy = false
        }
    }

    Column(modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (n > 0) Panel {
            FlowRowButtons {
                SecondaryButton(onClick = { pick = Pick.TAGS }) { Text(stringResource(R.string.bulk_tags)) }
                SecondaryButton(onClick = { pick = Pick.PEOPLE }) { Text(stringResource(R.string.bulk_people)) }
                SecondaryButton(onClick = { pick = Pick.TASKS }) { Text(stringResource(R.string.bulk_tasks)) }
                SecondaryButton(onClick = { pick = Pick.DELETE }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
            }
        }
    }

    val close = { pick = Pick.NONE; tags = emptyList(); people = emptyList() }
    when (pick) {
        Pick.NONE -> {}
        Pick.TAGS -> StickerDialog(
            onDismissRequest = close, title = { Text(stringResource(R.string.bulk_tags)) },
            text = { Column(Modifier.verticalScroll(rememberScrollState())) { TagField(tags, { tags = it }, api) } },
            confirmButton = { SecondaryButton(enabled = tags.isNotEmpty() && !busy, onClick = { run("tag_add") }) { Text(stringResource(R.string.add_to_selected, n)) } },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton(enabled = tags.isNotEmpty() && !busy, onClick = { run("tag_remove") }) { Text(stringResource(R.string.remove_from_selected, n)) }
                    SecondaryButton(onClick = close) { Text(stringResource(R.string.cancel)) }
                }
            },
        )
        Pick.PEOPLE -> StickerDialog(
            onDismissRequest = close, title = { Text(stringResource(R.string.bulk_people)) },
            text = { Column(Modifier.verticalScroll(rememberScrollState())) { if (api != null) PeopleChooser(api, people, emptyList(), { people = it }, explain) } },
            confirmButton = { SecondaryButton(enabled = people.isNotEmpty() && !busy, onClick = { run("person_add") }) { Text(stringResource(R.string.add_to_selected, n)) } },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton(enabled = people.isNotEmpty() && !busy, onClick = { run("person_remove") }) { Text(stringResource(R.string.remove_from_selected, n)) }
                    SecondaryButton(onClick = close) { Text(stringResource(R.string.cancel)) }
                }
            },
        )
        Pick.TASKS -> StickerDialog(
            onDismissRequest = close, title = { Text(stringResource(R.string.bulk_tasks)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton(onClick = { run("ai", "describe") }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.task_describe)) }
                    SecondaryButton(onClick = { run("ai", "transcribe") }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.task_transcribe)) }
                    SecondaryButton(onClick = { run("ai") }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.describe_both)) }
                }
            },
            confirmButton = { SecondaryButton(onClick = close) { Text(stringResource(R.string.cancel)) } },
        )
        Pick.DELETE -> StickerDialog(
            onDismissRequest = close, text = { Text(stringResource(R.string.delete_selected_ask, n)) },
            confirmButton = { SecondaryButton(enabled = !busy, onClick = { run("delete") }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) } },
            dismissButton = { SecondaryButton(onClick = close) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** A person's small round portrait, or their first letter when there is none. */
@Composable
fun Avatar(person: Person, api: Drollery, size: androidx.compose.ui.unit.Dp = 28.dp) {
    val shape = androidx.compose.foundation.shape.CircleShape
    val picture = person.picture
    if (picture != null) coil.compose.AsyncImage(
        api.absolute(picture), null, Modifier.size(size).clip(shape), contentScale = androidx.compose.ui.layout.ContentScale.Crop,
    ) else androidx.compose.foundation.layout.Box(
        Modifier.size(size).clip(shape).background(LocalPalette.current.accent), contentAlignment = androidx.compose.ui.Alignment.Center,
    ) { Text(person.name.take(1).uppercase(), color = LocalPalette.current.onAccent, style = MaterialTheme.typography.labelLarge) }
}

/** The people on an item, each with a small portrait. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PeopleRow(people: List<Person>, api: Drollery) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (person in people) Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Avatar(person, api, 36.dp)
            Text(person.name)
        }
    }
}

/** The links that are open for an item, each with a button that takes it away. Nothing is shown when there are none. */
@Composable
fun SharedLinks(api: Drollery, itemId: Int, refresh: Int, explain: (Throwable) -> String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var links by remember(itemId) { mutableStateOf(listOf<ShareLink>()) }
    var problem by remember(itemId) { mutableStateOf("") }
    var ask by remember(itemId) { mutableStateOf<ShareLink?>(null) }
    var again by remember(itemId) { mutableStateOf(0) }
    LaunchedEffect(itemId, refresh, again) {
        runCatching { withContext(Dispatchers.IO) { api.shares(itemId) } }.onSuccess { links = it.filter { l -> l.open } }.onFailure { problem = explain(it) }
    }
    if (links.isEmpty() && problem.isEmpty()) return
    Panel(heading = stringResource(R.string.open_links)) {
        if (problem.isNotEmpty()) Text(problem, color = MaterialTheme.colorScheme.error)
        for (link in links) Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(link.trackTitle ?: stringResource(R.string.whole_item), style = MaterialTheme.typography.titleSmall)
            val ends = link.expiresAt?.let { java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT).format(java.util.Date((it * 1000).toLong())) }
            Text(
                stringResource(R.string.link_state, ends?.let { context.getString(R.string.until, it) } ?: context.getString(R.string.forever), link.views),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton(onClick = {
                    context.startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, link.url), null))
                }) { Text(stringResource(R.string.share_link)) }
                SecondaryButton(onClick = { ask = link }) { Text(stringResource(R.string.revoke), color = MaterialTheme.colorScheme.error) }
            }
        }
    }
    ask?.let { link ->
        StickerDialog(
            onDismissRequest = { ask = null },
            text = { Text(stringResource(R.string.revoke_ask, link.trackTitle ?: stringResource(R.string.whole_item))) },
            confirmButton = {
                SecondaryButton(onClick = {
                    ask = null
                    scope.launch {
                        runCatching { withContext(Dispatchers.IO) { api.revoke(link.id) } }.onSuccess { problem = ""; again++ }.onFailure { problem = explain(it) }
                    }
                }) { Text(stringResource(R.string.revoke), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { SecondaryButton(onClick = { ask = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}
