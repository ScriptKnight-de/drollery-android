package de.scriptknight.drollery.ui

import androidx.compose.foundation.background
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.window.DialogProperties
import de.scriptknight.drollery.Style
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import de.scriptknight.drollery.R

/**
 * The surface of every menu and dialog, drawn the way the style of the app draws its panels: a paper card with bunting and a
 * springy pop-in (playful), a block with a bevel and a stripe of the highlight colour (pixel), a flat rounded card (plain).
 */
@Composable
private fun DialogSurface(content: @Composable ColumnScope.() -> Unit) {
    val p = LocalPalette.current
    val pop = remember { Animatable(if (p.style == Style.PLAYFUL) 0.86f else 1f) }
    LaunchedEffect(Unit) { pop.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium)) }
    Column(
        Modifier.fillMaxWidth().widthIn(max = 440.dp)
            .graphicsLayer { scaleX = pop.value; scaleY = pop.value }
            .sticker(fill = p.panel, depth = if (p.style == Style.PLAIN) 0.dp else 6.dp)
            .bevel(),
    ) {
        when (p.style) {
            Style.PLAYFUL -> Bunting()
            Style.PIXEL -> Box(Modifier.fillMaxWidth().height(8.dp).background(p.accent))
            Style.PLAIN -> {}
        }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

/** The lit top and left edge and the shaded bottom and right edge of a pixel block; nothing in the other styles. */
@Composable
private fun Modifier.bevel(): Modifier {
    if (LocalPalette.current.style != Style.PIXEL) return this
    return drawWithContent {
        drawContent()
        val e = 3.dp.toPx()
        val light = Color.White.copy(alpha = 0.5f)
        val shade = Color.Black.copy(alpha = 0.4f)
        drawRect(light, Offset.Zero, Size(size.width, e)); drawRect(light, Offset.Zero, Size(e, size.height))
        drawRect(shade, Offset(0f, size.height - e), Size(size.width, e)); drawRect(shade, Offset(size.width - e, 0f), Size(e, size.height))
    }
}

/** Something floating in the middle of the screen, in the look of the style; a tap beside it closes it. */
@Composable
fun Floating(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 24.dp), contentAlignment = Alignment.Center) { DialogSurface(content) }
    }
}

/** The other places of the app, floating in the middle of the screen. A tap beside it closes it. */
@Composable
fun MainMenu(onDismiss: () -> Unit, onBoards: () -> Unit, onPeople: () -> Unit, onJobs: () -> Unit) {
    Floating(onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.more), style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface)
            fun go(to: () -> Unit) { onDismiss(); to() }
            Way(R.drawable.ic_lute, R.string.soundboards, R.string.soundboards_hint) { go(onBoards) }
            Way(R.drawable.ic_people, R.string.people, R.string.people_hint) { go(onPeople) }
            Way(R.drawable.ic_jobs, R.string.jobs, R.string.jobs_hint) { go(onJobs) }
        }
    }
}

/**
 * A dialog in the app's own look, floating in the middle of the screen; it takes the place of the system's dialogs and
 * drop-down menus. [text] scrolls itself if it can get long.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StickerDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
) {
    Floating(onDismissRequest) {
        if (title != null) CompositionLocalProvider(
            LocalTextStyle provides MaterialTheme.typography.headlineSmall, LocalContentColor provides MaterialTheme.colorScheme.onSurface, content = title,
        )
        if (text != null) Box(Modifier.weight(1f, fill = false)) { text() }
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            dismissButton?.invoke()
            confirmButton()
        }
    }
}

/** One thing to choose: a picture of it, its name and what it does. */
@Composable
fun Way(icon: Int, title: Int, hint: Int, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().sticker().clickable(onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(
            painterResource(icon), null,
            Modifier.size(44.dp).background(LocalPalette.current.accent, if (LocalPalette.current.style == Style.PIXEL) RectangleShape else CircleShape).padding(10.dp), tint = LocalPalette.current.onAccent,
        )
        Column {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
