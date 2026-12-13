package de.scriptknight.drollery.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.scriptknight.drollery.R
import kotlinx.coroutines.delay

/** What just happened, with a way back while it is still there. It goes away by itself. */
@Composable
fun UndoBar(message: String, onUndo: (() -> Unit)?, onGone: () -> Unit, modifier: Modifier = Modifier) {
    val gone by rememberUpdatedState(onGone)
    LaunchedEffect(message, onUndo == null) {
        delay(12_000)
        gone()
    }
    Panel(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(message, Modifier.weight(1f))
            if (onUndo != null) TextButton(onClick = onUndo) { Text(stringResource(R.string.undo)) }
        }
    }
}

/** The shape of something that is on its way, so the page does not jump when it arrives. */
@Composable
fun Placeholder(modifier: Modifier) {
    val label = stringResource(R.string.loading)
    Box(modifier.fillMaxWidth().sticker(fill = MaterialTheme.colorScheme.surfaceVariant).semantics { contentDescription = label })
}
