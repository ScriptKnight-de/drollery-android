package de.scriptknight.drollery.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import de.scriptknight.drollery.R
import de.scriptknight.drollery.body
import de.scriptknight.drollery.core.CardState
import de.scriptknight.drollery.core.Drollery
import de.scriptknight.drollery.core.Item
import de.scriptknight.drollery.describeFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Choose the picture an item shows in the library: a video's frame (slider), a square cut from it (drag it, resize it),
 * a picture of your own, or the automatic one again. The cut is shown on the still it is made from.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CardEditor(api: Drollery, item: Item, onClose: (changed: Boolean) -> Unit, explain: (Throwable) -> String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf<CardState?>(null) }
    var seconds by remember { mutableFloatStateOf(0f) }           // where the slider is
    var shownAt by remember { mutableFloatStateOf(0f) }           // the second the still on screen is from
    var version by remember { mutableIntStateOf(0) }              // changes when the still itself is another picture
    var x by remember { mutableFloatStateOf(0f) }
    var y by remember { mutableFloatStateOf(0f) }
    var side by remember { mutableFloatStateOf(1f) }
    var natural by remember { mutableStateOf(Size.Zero) }         // the still's own size, once loaded
    var center by remember { mutableStateOf(true) }               // no cut yet: start with the biggest square in the middle
    var problem by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var changed by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }

    fun take(card: CardState) {
        state = card
        seconds = card.t.toFloat(); shownAt = seconds
        if (card.x != null && card.y != null && card.s != null) { x = card.x!!.toFloat(); y = card.y!!.toFloat(); side = card.s!!.toFloat(); center = false } else center = true
    }
    fun run(block: () -> CardState, done: Boolean = true) {
        busy = true; problem = ""
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { block() } }
                .onSuccess { take(it); version++; if (done) changed = true }
                .onFailure { problem = explain(it); failed = true }
            busy = false
        }
    }
    LaunchedEffect(Unit) { runCatching { withContext(Dispatchers.IO) { api.card(item.id) } }.onSuccess { take(it) }.onFailure { problem = explain(it); failed = true } }
    LaunchedEffect(natural, center) {
        if (center && natural.width > 0f) {                         // the biggest square, in the middle
            val m = minOf(natural.width, natural.height)
            side = 1f; x = (1f - m / natural.width) / 2f; y = (1f - m / natural.height) / 2f
        }
    }
    val own = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) run({ context.describeFile(uri).let { f -> api.cardPicture(item.id, f.name, context.body(f)) } })
    }

    Dialog(onDismissRequest = { onClose(changed) }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(stringResource(R.string.card_image), style = MaterialTheme.typography.headlineSmall)
                val card = state
                if (card != null && !card.hasPicture) Text(stringResource(R.string.card_no_picture))
                else Box(Modifier.fillMaxWidth().then(if (natural.width > 0f) Modifier.aspectRatio(natural.width / natural.height) else Modifier.padding(vertical = 60.dp))) {
                    AsyncImage(
                        api.frameUrl(item.id, shownAt.toDouble()) + "&v=$version", null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds,
                        onSuccess = { natural = it.painter.intrinsicSize },
                    )
                    if (natural.width > 0f) Canvas(
                        Modifier.fillMaxSize().pointerInput(natural) {
                            detectDragGestures { _, drag ->
                                val w = size.width.toFloat(); val h = size.height.toFloat()
                                val px = side * minOf(w, h)
                                x = (x + drag.x / w).coerceIn(0f, 1f - px / w); y = (y + drag.y / h).coerceIn(0f, 1f - px / h)
                            }
                        },
                    ) {
                        val px = side * minOf(size.width, size.height)
                        val left = x * size.width; val top = y * size.height
                        val dim = Color(0x99000000)
                        drawRect(dim, Offset.Zero, Size(size.width, top))
                        drawRect(dim, Offset(0f, top + px), Size(size.width, size.height - top - px))
                        drawRect(dim, Offset(0f, top), Size(left, px))
                        drawRect(dim, Offset(left + px, top), Size(size.width - left - px, px))
                        drawRect(Color.White, Offset(left, top), Size(px, px), style = Stroke(3.dp.toPx()))
                    }
                }
                if (card != null && card.kind != "image" && card.kind != "gif" && card.kind != "album" && card.duration > 0) {
                    Text(stringResource(R.string.card_moment, clock(seconds.toDouble())), style = MaterialTheme.typography.labelLarge)
                    Slider(seconds, { seconds = it }, valueRange = 0f..card.duration.toFloat(), onValueChangeFinished = { shownAt = seconds })
                }
                if (natural.width > 0f) {
                    Text(stringResource(R.string.card_size), style = MaterialTheme.typography.labelLarge)
                    Slider(side, { v ->
                        side = v
                        val w = natural.width; val h = natural.height; val px = v * minOf(w, h)
                        x = x.coerceIn(0f, 1f - px / w); y = y.coerceIn(0f, 1f - px / h)
                    }, valueRange = 0.1f..1f)
                }
                if (problem.isNotEmpty()) Text(problem, color = MaterialTheme.colorScheme.error)
                if (!failed && changed && problem.isEmpty()) Text(stringResource(R.string.card_saved))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    PrimaryButton(enabled = !busy && natural.width > 0f, onClick = { run({ api.setCard(item.id, shownAt.toDouble(), x.toDouble(), y.toDouble(), side.toDouble()) }) }) { Text(stringResource(R.string.save)) }
                    SecondaryButton(onClick = { own.launch("image/*") }) { Text(stringResource(R.string.card_own_picture)) }
                    if (card?.hasCard == true) SecondaryButton(onClick = { run({ api.resetCard(item.id) }) }) { Text(stringResource(R.string.card_automatic)) }
                    SecondaryButton(onClick = { onClose(changed) }) { Text(stringResource(R.string.close)) }
                }
            }
        }
    }
}
