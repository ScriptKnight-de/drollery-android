package de.scriptknight.drollery.ui

import androidx.compose.foundation.background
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

/** The other places of the app, floating in the middle of the screen. A tap beside it closes it. */
@Composable
fun MainMenu(onDismiss: () -> Unit, onBoards: () -> Unit, onPeople: () -> Unit, onJobs: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().sticker(fill = MaterialTheme.colorScheme.background, depth = 6.dp).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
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
    Dialog(onDismissRequest = onDismissRequest) {
        Column(
            Modifier.fillMaxWidth().sticker(fill = MaterialTheme.colorScheme.background, depth = 6.dp).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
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
            Modifier.size(44.dp).background(LocalPalette.current.accent, CircleShape).padding(10.dp), tint = LocalPalette.current.onAccent,
        )
        Column {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
