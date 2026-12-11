package de.scriptknight.drollery.ui

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil.compose.AsyncImage
import de.scriptknight.drollery.DrolleryApp
import de.scriptknight.drollery.PickedFile
import de.scriptknight.drollery.R
import de.scriptknight.drollery.body
import de.scriptknight.drollery.core.Details
import de.scriptknight.drollery.core.Drollery
import de.scriptknight.drollery.core.Person
import de.scriptknight.drollery.core.parseTags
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
    data class Files(val files: List<PickedFile>) : Draft
}

/** Holds what was typed, and keeps sending when the screen is turned. */
class ClipModel : ViewModel() {
    var title by mutableStateOf("")
    var description by mutableStateOf("")
    var tags by mutableStateOf("")
    var people by mutableStateOf(listOf<Person>())
    var tagIdeas by mutableStateOf(listOf<String>())
        private set
    var knownPeople by mutableStateOf(listOf<Person>())
        private set
    var progress by mutableStateOf("")
        private set
    var done by mutableStateOf("")
        private set
    var error by mutableStateOf("")
        private set
    private var asked = false
    private val sent = mutableSetOf<Int>()           // which files arrived, so "Save" again after a failure sends only the rest

    /** The most used tags and people, to tap instead of type. Not having them is no reason to bother anyone. */
    fun loadIdeas(api: Drollery) {
        if (asked) return
        asked = true
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { api.tags() } }.onSuccess { tagIdeas = it }
            runCatching { withContext(Dispatchers.IO) { api.people() } }.onSuccess { knownPeople = it }
        }
    }

    fun addTag(tag: String) {
        tags = parseTags("$tags $tag").joinToString(" ")
    }

    fun toggle(person: Person) {
        people = if (person in people) people - person else people + person
    }

    /** [context] is the application: it outlives the screen, as the upload does when the phone is turned. */
    fun save(context: DrolleryApp, draft: Draft) {
        val api = context.api ?: return
        if (progress.isNotEmpty()) return
        error = ""
        progress = context.getString(R.string.saving)
        val details = Details(title.trim(), description.trim(), parseTags(tags), people.map { it.id })
        viewModelScope.launch {
            try {
                done = withContext(Dispatchers.IO) {
                    when (draft) {
                        is Draft.Link -> {
                            api.addLink(draft.url, details)
                            context.getString(R.string.done_queued)
                        }
                        is Draft.Text -> {
                            val card = textCard(draft.text).toRequestBody("image/png".toMediaType())
                            val filled = details.copy(
                                title = details.title.ifEmpty { draft.text.replace(Regex("\\s+"), " ").take(80) },
                                description = details.description.ifEmpty { draft.text.take(2000) },
                            )
                            said(context, api.upload("text-clip.png", card, filled).created)
                        }
                        is Draft.Files -> sendFiles(context, api, draft.files, details)
                    }
                }
            } catch (e: Exception) {
                error = context.explain(e)
            } finally {
                progress = ""
            }
        }
    }

    private fun said(context: Context, created: Boolean) = context.getString(if (created) R.string.done_saved else R.string.done_duplicate)

    private fun sendFiles(context: Context, api: Drollery, files: List<PickedFile>, details: Details): String {
        if (files.size == 1) return said(context, api.upload(files[0].name, context.body(files[0]), details).created)
        var failure: Exception? = null
        files.forEachIndexed { n, file ->
            if (n !in sent) {
                progress = context.getString(R.string.saving_n, n + 1, files.size)
                try {
                    api.upload(file.name, context.body(file), details.copy(title = ""))        // one title cannot fit them all
                    sent += n
                } catch (e: Exception) {
                    failure = e                                                                  // the others still go
                }
            }
        }
        failure?.let { if (sent.isEmpty()) throw it }
        return if (failure == null) context.getString(R.string.done_saved) else context.getString(R.string.done_some, sent.size, files.size)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ClipScreen(draft: Draft, model: ClipModel, onClose: () -> Unit) {
    val app = LocalContext.current.drollery
    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.save_to), style = MaterialTheme.typography.headlineSmall)
            if (model.done.isNotEmpty()) {
                Text(model.done, style = MaterialTheme.typography.titleMedium)
                Button(onClick = onClose, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.close)) }
                return@Column
            }
            Preview(draft)
            val many = draft is Draft.Files && draft.files.size > 1
            if (!many) OutlinedTextField(model.title, { model.title = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.title)) }, singleLine = true)
            OutlinedTextField(model.description, { model.description = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.description)) })
            OutlinedTextField(model.tags, { model.tags = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.tags)) })
            val chosen = parseTags(model.tags)
            val ideas = model.tagIdeas.filter { it !in chosen }.take(10)
            if (ideas.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (tag in ideas) SuggestionChip(onClick = { model.addTag(tag) }, label = { Text("#$tag") })
                }
            }
            if (model.knownPeople.isNotEmpty()) {
                Text(stringResource(R.string.people), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (person in model.knownPeople) FilterChip(selected = person in model.people, onClick = { model.toggle(person) }, label = { Text(person.name) })
                }
            }
            if (model.error.isNotEmpty()) Text(model.error, color = MaterialTheme.colorScheme.error)
            if (model.progress.isNotEmpty()) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(model.progress)
            }
            Button(onClick = { model.save(app, draft) }, enabled = model.progress.isEmpty(), modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.save_to)) }
            TextButton(onClick = onClose, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.cancel)) }
        }
    }
}

@Composable
private fun Preview(draft: Draft) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            when (draft) {
                is Draft.Link -> {
                    Text(stringResource(R.string.kind_link), style = MaterialTheme.typography.labelLarge)
                    if (draft.title.isNotEmpty()) Text(draft.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(draft.url, maxLines = 2, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                is Draft.Text -> {
                    Text(stringResource(R.string.kind_text), style = MaterialTheme.typography.labelLarge)
                    Text(draft.text, maxLines = 6, overflow = TextOverflow.Ellipsis)
                }
                is Draft.Files -> {
                    val first = draft.files.first()
                    if (first.mime.startsWith("image/")) AsyncImage(first.uri, null, Modifier.fillMaxWidth().height(180.dp), contentScale = ContentScale.Fit)
                    if (draft.files.size > 1) Text(stringResource(R.string.files_n, draft.files.size), style = MaterialTheme.typography.labelLarge)
                    for (file in draft.files.take(5)) Text(file.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
