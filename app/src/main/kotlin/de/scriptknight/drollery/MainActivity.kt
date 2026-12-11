package de.scriptknight.drollery

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.FileProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import de.scriptknight.drollery.ui.DetailScreen
import de.scriptknight.drollery.ui.DrolleryTheme
import de.scriptknight.drollery.ui.LibraryModel
import de.scriptknight.drollery.ui.LibraryScreen
import de.scriptknight.drollery.ui.SettingsScreen
import de.scriptknight.drollery.ui.SetupScreen
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { DrolleryTheme { Root() } }
    }
}

private const val LIBRARY = 0
private const val SETTINGS = -1

@Composable
private fun Root() {
    val context = LocalContext.current
    val library: LibraryModel = viewModel()
    val grid = rememberLazyGridState()
    var connected by rememberSaveable { mutableStateOf(context.drollery.settings.configured) }
    var screen by rememberSaveable { mutableStateOf(LIBRARY) }            // LIBRARY, SETTINGS, or the id of the open item
    var adding by rememberSaveable { mutableStateOf(false) }

    val api = if (connected) context.drollery.api else null
    if (api == null) {
        SetupScreen(onConnected = { connected = true; screen = LIBRARY })
        return
    }
    LaunchedEffect(api) {
        if (library.api !== api) {
            library.api = api
            library.reload()
        }
    }

    // anything clipped from here comes back to a fresh library
    val clip = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { library.reload() }
    fun clipFiles(uris: List<Uri>) {
        if (uris.isNotEmpty()) clip.launch(shareIntent(context, uris))
    }

    BackHandler(enabled = screen != LIBRARY) { screen = LIBRARY }
    when (screen) {
        LIBRARY -> LibraryScreen(
            library, api::absolute, { context.explain(it) },
            onOpen = { screen = it.id }, onAdd = { adding = true }, onSettings = { screen = SETTINGS }, grid = grid,
        )
        SETTINGS -> SettingsScreen(
            onBack = { screen = LIBRARY },
            onConnected = { screen = LIBRARY },
            onDisconnected = { library.forget(); connected = false },
        )
        else -> DetailScreen(screen, api, onBack = { screen = LIBRARY }, onChanged = { library.reload() })
    }

    if (adding) AddDialog(onDismiss = { adding = false }, onFiles = ::clipFiles, onText = { clip.launch(textIntent(context, it)) })
}

/** The ways to clip something from inside the app. */
@Composable
private fun AddDialog(onDismiss: () -> Unit, onFiles: (List<Uri>) -> Unit, onText: (String) -> Unit) {
    val context = LocalContext.current
    var typing by rememberSaveable { mutableStateOf(false) }
    var text by rememberSaveable { mutableStateOf("") }
    var photo by rememberSaveable { mutableStateOf("") }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { onDismiss(); onFiles(it) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        onDismiss()
        if (taken) onFiles(listOf(Uri.parse(photo)))
    }
    fun say(message: Int) = Toast.makeText(context, message, Toast.LENGTH_SHORT).show()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.add)) },
        text = {
            Column {
                if (typing) {
                    OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.link_or_text)) })
                    return@Column
                }
                val wide = Modifier.fillMaxWidth()
                TextButton(onClick = {
                    val data = context.getSystemService(ClipboardManager::class.java).primaryClip
                    val first = data?.takeIf { it.itemCount > 0 }?.getItemAt(0)
                    val uri = first?.uri
                    val copied = first?.text?.toString()
                    when {
                        uri?.scheme == "content" -> { onDismiss(); onFiles(listOf(uri)) }
                        !copied.isNullOrBlank() -> { onDismiss(); onText(copied) }
                        else -> say(R.string.clipboard_empty)
                    }
                }, modifier = wide) { Text(stringResource(R.string.paste)) }
                TextButton(onClick = { pick.launch(arrayOf("image/*", "video/*", "audio/*")) }, modifier = wide) { Text(stringResource(R.string.choose_files)) }
                TextButton(onClick = {
                    val folder = File(context.cacheDir, "camera").apply { deleteRecursively(); mkdirs() }
                    val target = FileProvider.getUriForFile(context, "${context.packageName}.files", File(folder, "photo-${System.currentTimeMillis()}.jpg"))
                    photo = target.toString()
                    try {
                        camera.launch(target)
                    } catch (e: ActivityNotFoundException) {
                        say(R.string.no_camera)
                    }
                }, modifier = wide) { Text(stringResource(R.string.take_photo)) }
                TextButton(onClick = { typing = true }, modifier = wide) { Text(stringResource(R.string.enter_link)) }
            }
        },
        confirmButton = {
            if (typing) TextButton(onClick = { onDismiss(); onText(text) }, enabled = text.isNotBlank()) { Text(stringResource(R.string.next)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

private fun textIntent(context: Context, text: String) =
    Intent(context, ShareActivity::class.java).setAction(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)

private fun shareIntent(context: Context, uris: List<Uri>): Intent {
    val data = ClipData.newRawUri("", uris.first())
    uris.drop(1).forEach { data.addItem(ClipData.Item(it)) }
    return Intent(context, ShareActivity::class.java)
        .setAction(Intent.ACTION_SEND_MULTIPLE).setType("*/*")
        .putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        .apply { clipData = data }
}
