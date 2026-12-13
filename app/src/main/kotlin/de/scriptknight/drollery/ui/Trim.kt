package de.scriptknight.drollery.ui

import androidx.compose.material3.LocalTextStyle
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import de.scriptknight.drollery.R
import de.scriptknight.drollery.core.Drollery
import de.scriptknight.drollery.core.Item
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val SHORTEST = 0.2f

/** 5.0 -> "0:05.0", 72.54 -> "1:12.5": seconds with a tenth, as in the web app. */
internal fun tenths(seconds: Float): String {
    val whole = seconds.coerceAtLeast(0f)
    val minutes = (whole / 60).toInt()
    return "%d:%04.1f".format(minutes, whole - minutes * 60)
}

/**
 * Cut a clip or sound down to the part that matters: play it, take "start here" and "end here" from where it is (or
 * drag the two ends), play the cut to see it, then make it a new item. The original stays as it is unless it is replaced.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun TrimEditor(api: Drollery, item: Item, onClose: (queued: Boolean) -> Unit, explain: (Throwable) -> String) {
    val scope = rememberCoroutineScope()
    val player = rememberVideoPlayer(api, api.absolute(item.url ?: return))
    var total by remember { mutableFloatStateOf((item.duration ?: 0.0).toFloat()) }
    var start by remember { mutableFloatStateOf(0f) }
    var end by remember { mutableFloatStateOf(total) }
    var replace by remember { mutableStateOf(false) }
    var previewing by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf("") }

    LaunchedEffect(player) {                                       // the length can be known only when the file is
        while (total <= 0f) {
            val known = player.duration
            if (known > 0 && known != androidx.media3.common.C.TIME_UNSET) { total = known / 1000f; end = total } else delay(200)
        }
    }
    LaunchedEffect(previewing) {                                   // play the cut, and stop at its end
        if (!previewing) return@LaunchedEffect
        player.seekTo((start * 1000).toLong())
        player.play()
        while (previewing && player.currentPosition < end * 1000) delay(60)
        player.pause()
        previewing = false
    }
    val ok = end - start >= SHORTEST

    Dialog(onDismissRequest = { onClose(false) }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(stringResource(R.string.cut), style = MaterialTheme.typography.headlineSmall)
                Text(stringResource(R.string.cut_hint), color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (item.kind == "video") {
                    val shape = if (item.width != null && item.height != null && item.height!! > 0) (item.width!!.toFloat() / item.height!!).coerceIn(0.6f, 2.4f) else 1.6f
                    VideoPicture(player, Modifier.fillMaxWidth().aspectRatio(shape).then(Modifier.padding(0.dp)))
                }
                VideoControls(player, fullscreen = false, onFullscreen = null)
                if (total > 0f) {
                    RangeSlider(
                        value = start..end,
                        onValueChange = { range ->
                            val moved = if (range.start != start) range.start else range.endInclusive
                            start = range.start; end = range.endInclusive
                            player.seekTo((moved * 1000).toLong())             // look at the end that is being dragged
                        },
                        valueRange = 0f..total,
                    )
                    Text(
                        stringResource(R.string.cut_range, tenths(start), tenths(end), tenths(end - start)),
                        color = if (ok) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
                        style = LocalTextStyle.current.tabular(),
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SecondaryButton(onClick = {
                        start = (player.currentPosition / 1000f).coerceIn(0f, total)
                        if (end <= start) end = (start + 1f).coerceAtMost(total)
                    }) { Text(stringResource(R.string.cut_start_here)) }
                    SecondaryButton(onClick = { end = (player.currentPosition / 1000f).coerceIn(0f, total) }) { Text(stringResource(R.string.cut_end_here)) }
                    SecondaryButton(onClick = { previewing = !previewing }, enabled = ok) { Text(stringResource(if (previewing) R.string.pause else R.string.cut_play)) }
                }
                Row(Modifier.fillMaxWidth().toggleable(replace, onValueChange = { replace = it }), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(replace, null)
                    Text(stringResource(R.string.cut_replace))
                }
                if (problem.isNotEmpty()) Text(problem, color = MaterialTheme.colorScheme.error)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PrimaryButton(enabled = ok && !busy, onClick = {
                        busy = true; problem = ""
                        scope.launch {
                            runCatching { withContext(Dispatchers.IO) { api.trim(item.id, start.toDouble(), end.toDouble(), replace) } }
                                .onSuccess { onClose(true) }
                                .onFailure { problem = explain(it) }
                            busy = false
                        }
                    }) { Text(stringResource(R.string.cut)) }
                    SecondaryButton(onClick = { onClose(false) }) { Text(stringResource(R.string.cancel)) }
                }
            }
        }
    }
}
