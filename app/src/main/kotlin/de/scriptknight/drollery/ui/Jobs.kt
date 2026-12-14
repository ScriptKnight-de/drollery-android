package de.scriptknight.drollery.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import de.scriptknight.drollery.R
import de.scriptknight.drollery.core.Drollery
import de.scriptknight.drollery.core.Job
import de.scriptknight.drollery.core.Jobs
import de.scriptknight.drollery.explain
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

private val TYPES = mapOf(
    "fetch" to R.string.job_fetch, "convert" to R.string.job_convert, "trim" to R.string.job_trim, "transcribe" to R.string.job_transcribe,
    "transcribe_track" to R.string.job_transcribe_track, "describe" to R.string.job_describe,
)
private val STATES = mapOf("queued" to R.string.job_queued, "running" to R.string.job_running, "done" to R.string.job_done, "failed" to R.string.job_failed)

/** The server's background work, with what the Jobs page of the web app can do to it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JobsScreen(api: Drollery, onBack: () -> Unit, onOpen: (Int) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var list by remember { mutableStateOf<Jobs?>(null) }
    var problem by remember { mutableStateOf("") }       // the list could not be read
    var refused by remember { mutableStateOf("") }       // what was asked of a job did not work
    var again by remember { mutableStateOf(0) }          // counts up to read the list anew
    var busy by remember { mutableStateOf(false) }
    var clearing by remember { mutableStateOf(false) }

    // read it now, and keep reading while something is waiting or running and the screen is in sight
    LaunchedEffect(again, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            do {
                runCatching { withContext(Dispatchers.IO) { api.jobs() } }
                    .onSuccess { list = it; problem = "" }
                    .onFailure { if (it is CancellationException) throw it; problem = context.explain(it) }   // left or reloaded: no failure
                delay(3_000)
            } while (list?.jobs?.any { it.status == "queued" || it.status == "running" } == true)
        }
    }
    fun act(action: () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { action() } }.onSuccess { refused = "" }.onFailure { refused = context.explain(it) }
            busy = false
            again++
        }
    }

    Column(Modifier.fillMaxSize().wall()) {
        Header(stringResource(R.string.jobs), navigation = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } }) {
            IconButton(onClick = { again++ }) { Icon(Icons.Filled.Refresh, stringResource(R.string.refresh)) }
        }
        val jobs = list
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            for (failure in listOf(problem, refused)) if (failure.isNotEmpty()) item { Panel { Text(failure, color = MaterialTheme.colorScheme.error) } }
            if (jobs == null) {
                if (problem.isEmpty()) item { Placeholder(Modifier.size(96.dp)) }
                return@LazyColumn
            }
            if (jobs.jobs.isEmpty()) item { Panel(heading = stringResource(R.string.jobs_none)) { Text(stringResource(R.string.jobs_none_hint)) } }
            if (jobs.canEdit == null && jobs.jobs.isNotEmpty()) item { Panel { Text(stringResource(R.string.jobs_old_server)) } }
            if (jobs.canEdit == true && jobs.jobs.any { it.status == "failed" }) item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton(onClick = { act(api::retryFailedJobs) }, enabled = !busy) { Text(stringResource(R.string.jobs_retry_failed)) }
                    SecondaryButton(onClick = { clearing = true }, enabled = !busy) { Text(stringResource(R.string.jobs_delete_failed)) }
                }
            }
            items(jobs.jobs, key = { it.id }) { job ->
                JobCard(job, jobs.canEdit, busy, onOpen, { act { api.cancelJob(job.id) } }, { act { api.retryJob(job.id) } }, { act { api.deleteJob(job.id) } })
            }
        }
    }

    if (clearing) AlertDialog(
        onDismissRequest = { clearing = false },
        text = { Text(stringResource(R.string.jobs_delete_failed_sure)) },
        confirmButton = { TextButton(onClick = { clearing = false; act(api::deleteFailedJobs) }) { Text(stringResource(R.string.delete)) } },
        dismissButton = { TextButton(onClick = { clearing = false }) { Text(stringResource(R.string.cancel)) } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun JobCard(job: Job, canEdit: Boolean?, busy: Boolean, onOpen: (Int) -> Unit, onCancel: () -> Unit, onRetry: () -> Unit, onDelete: () -> Unit) {
    val context = LocalContext.current
    val format = remember { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, context.resources.configuration.locales[0]) }
    fun time(seconds: Double) = format.format(Date((seconds * 1000).toLong()))
    var whole by remember { mutableStateOf(false) }      // the error in full
    val type = TYPES[job.type]?.let { stringResource(it) } ?: job.type.replace('_', ' ')
    val state = STATES[job.status]?.let { stringResource(it) } ?: job.status
    val colour = when (job.status) {
        "failed" -> MaterialTheme.colorScheme.error
        "running" -> LocalPalette.current.accent
        else -> MaterialTheme.colorScheme.outline
    }
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(12.dp).background(colour, CircleShape))
            Text("$type · $state" + if (job.attempts > 1) " ×${job.attempts}" else "", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Text("#${job.id}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        val item = job.itemId
        val label = job.label.ifEmpty { item?.let { "#$it" }.orEmpty() }
        if (item != null) Text(label, Modifier.clickable { onOpen(item) }.padding(vertical = 6.dp), color = MaterialTheme.colorScheme.primary, maxLines = 2, overflow = TextOverflow.Ellipsis)
        else if (label.isNotEmpty()) Text(label, maxLines = 2, overflow = TextOverflow.Ellipsis)
        val times = listOfNotNull(
            stringResource(R.string.job_added, time(job.created)),
            job.started?.let { stringResource(R.string.job_started, time(it)) },
            if (job.status == "done" || job.status == "failed") stringResource(R.string.job_finished, time(job.updated)) else null,
        )
        Text(times.joinToString("\n"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (job.error.isNotEmpty()) Text(
            if (job.error == "Cancelled") stringResource(R.string.job_cancelled) else job.error,
            Modifier.clickable { whole = !whole }, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall,
            maxLines = if (whole) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis,
        )
        val cancel = canEdit == true && job.cancellable
        val failed = job.status == "failed" && canEdit != false
        if (cancel || failed) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (cancel) SecondaryButton(onClick = onCancel, enabled = !busy) { Text(stringResource(R.string.cancel)) }
            if (failed) SecondaryButton(onClick = onRetry, enabled = !busy) { Text(stringResource(R.string.job_retry)) }
            if (failed && canEdit == true) SecondaryButton(onClick = onDelete, enabled = !busy) { Text(stringResource(R.string.delete)) }
        }
    }
}
