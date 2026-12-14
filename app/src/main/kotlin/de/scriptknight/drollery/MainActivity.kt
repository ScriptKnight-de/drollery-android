package de.scriptknight.drollery

import de.scriptknight.drollery.ui.Notice
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import de.scriptknight.drollery.ui.LocalPalette
import de.scriptknight.drollery.ui.PrimaryButton
import de.scriptknight.drollery.ui.sticker
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import de.scriptknight.drollery.ui.BoardScreen
import de.scriptknight.drollery.ui.BoardsScreen
import de.scriptknight.drollery.ui.DetailScreen
import de.scriptknight.drollery.ui.DrolleryTheme
import de.scriptknight.drollery.ui.JobsScreen
import de.scriptknight.drollery.ui.LibraryModel
import de.scriptknight.drollery.ui.LibraryScreen
import de.scriptknight.drollery.ui.PeopleScreen
import de.scriptknight.drollery.ui.SettingsScreen
import de.scriptknight.drollery.ui.SetupScreen
import java.io.File

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: android.content.Context) = super.attachBaseContext(Language.wrap(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { DrolleryTheme { Root() } }
    }
}

private const val LIBRARY = 0
private const val SETTINGS = -1
private const val BOARDS = -2
private const val PEOPLE = -3
private const val JOBS = -4

@Composable
private fun Root() {
    val context = LocalContext.current
    val library: LibraryModel = viewModel()
    val grid = rememberLazyGridState()
    var connected by rememberSaveable { mutableStateOf(context.drollery.settings.configured) }
    var screen by rememberSaveable { mutableStateOf(LIBRARY) }            // LIBRARY, SETTINGS, or the id of the open item
    var adding by rememberSaveable { mutableStateOf(false) }
    var board by rememberSaveable { mutableStateOf(0) }                    // the open soundboard; 0 = the list of them
    var fromJobs by rememberSaveable { mutableStateOf(false) }             // the open item was reached from the jobs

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

    fun closeItem() { screen = if (fromJobs) JOBS else LIBRARY; fromJobs = false }
    BackHandler(enabled = screen != LIBRARY) { if (screen == BOARDS && board != 0) board = 0 else if (screen > 0) closeItem() else screen = LIBRARY }
    when (screen) {
        LIBRARY -> LibraryScreen(
            library, api::absolute, { context.explain(it) },
            onOpen = { screen = it.id }, onAdd = { adding = true }, onSettings = { screen = SETTINGS },
            onBoards = { board = 0; screen = BOARDS }, onPeople = { screen = PEOPLE }, onJobs = { screen = JOBS }, grid = grid,
        )
        BOARDS -> if (board == 0) BoardsScreen(api, onBack = { screen = LIBRARY }, onOpen = { board = it })
        else BoardScreen(api, board, onBack = { board = 0 })
        PEOPLE -> PeopleScreen(api, onBack = { screen = LIBRARY })
        JOBS -> JobsScreen(api, onBack = { screen = LIBRARY }, onOpen = { fromJobs = true; screen = it })
        SETTINGS -> SettingsScreen(
            onBack = { screen = LIBRARY },
            onConnected = { screen = LIBRARY },
            onDisconnected = { library.forget(); connected = false },
        )
        else -> DetailScreen(
            screen, api, onBack = ::closeItem, onChanged = { library.reload() },
            known = library.items.firstOrNull { it.id == screen },
            onDeleted = { title, undo -> if (undo != null) library.notice = Notice(context.getString(R.string.item_deleted, title), undo) },
        )
    }

    if (adding) AddDialog(onDismiss = { adding = false }, onFiles = ::clipFiles, onText = { clip.launch(textIntent(context, it)) })
}

/** The ways to clip something from inside the app. */
@OptIn(ExperimentalMaterial3Api::class)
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

    fun paste() {
        val data = context.getSystemService(ClipboardManager::class.java).primaryClip
        val first = data?.takeIf { it.itemCount > 0 }?.getItemAt(0)
        val uri = first?.uri
        val copied = first?.text?.toString()
        when {
            uri?.scheme == "content" -> { onDismiss(); onFiles(listOf(uri)) }
            !copied.isNullOrBlank() -> { onDismiss(); onText(copied) }
            else -> say(R.string.clipboard_empty)
        }
    }
    fun takePhoto() {
        val folder = File(context.cacheDir, "camera").apply { deleteRecursively(); mkdirs() }
        val target = FileProvider.getUriForFile(context, "${context.packageName}.files", File(folder, "photo-${System.currentTimeMillis()}.jpg"))
        photo = target.toString()
        try {
            camera.launch(target)
        } catch (e: ActivityNotFoundException) {
            say(R.string.no_camera)
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.background) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 32.dp).imePadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.add), style = MaterialTheme.typography.headlineSmall)
            if (typing) {
                OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.link_or_text)) })
                PrimaryButton(onClick = { onDismiss(); onText(text) }, enabled = text.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.next))
                }
            } else {
                Way(R.drawable.ic_link, R.string.enter_link, R.string.enter_link_hint) { typing = true }
                Way(R.drawable.ic_paste, R.string.paste, R.string.paste_hint, ::paste)
                Way(R.drawable.ic_folder, R.string.choose_files, R.string.choose_files_hint) { pick.launch(arrayOf("image/*", "video/*", "audio/*")) }
                Way(R.drawable.ic_camera, R.string.take_photo, R.string.take_photo_hint, ::takePhoto)
            }
        }
    }
}

/** One way of clipping: a picture of it, its name and what it does. */
@Composable
private fun Way(icon: Int, title: Int, hint: Int, onClick: () -> Unit) {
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
