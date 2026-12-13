package de.scriptknight.drollery

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import de.scriptknight.drollery.core.Incoming
import de.scriptknight.drollery.core.readShared
import de.scriptknight.drollery.ui.ClipModel
import de.scriptknight.drollery.ui.ClipScreen
import de.scriptknight.drollery.ui.Draft
import de.scriptknight.drollery.ui.DrolleryTheme
import de.scriptknight.drollery.ui.Header
import de.scriptknight.drollery.ui.Panel
import de.scriptknight.drollery.ui.PrimaryButton
import de.scriptknight.drollery.ui.SecondaryButton
import de.scriptknight.drollery.ui.wall

/** Everything that goes into the library goes through here: shared from another app, or picked inside this one. */
class ShareActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: android.content.Context) = super.attachBaseContext(Language.wrap(newBase))

    private val model: ClipModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val draft = draftFrom(this, intent)
        val api = drollery.api
        if (draft != null && api != null) {
            model.loadIdeas(api)
            model.lookInto(draft)
        }
        setContent {
            DrolleryTheme {
                when {
                    api == null -> Message(stringResource(R.string.connect_first), stringResource(R.string.open_app)) {
                        startActivity(Intent(this, MainActivity::class.java)); finish()
                    }
                    draft == null -> Message(stringResource(R.string.nothing_shared), stringResource(R.string.close)) { finish() }
                    else -> ClipScreen(draft, model) {
                        if (model.done.isNotEmpty()) setResult(RESULT_OK)
                        finish()
                    }
                }
            }
        }
    }

    /** Cancel, back, or anything else that closes the screen for good stops the upload. */
    override fun onDestroy() {
        if (isFinishing) model.cancel()
        super.onDestroy()
    }

    @androidx.compose.runtime.Composable
    private fun Message(text: String, button: String, onClick: () -> Unit) {
        Column(Modifier.fillMaxSize().wall()) {
            Header("Drollery")
            Column(Modifier.padding(16.dp)) {
                Panel {
                    Text(text)
                    PrimaryButton(onClick = onClick) { Text(button) }
                    SecondaryButton(onClick = { finish() }) { Text(stringResource(R.string.cancel)) }
                }
            }
        }
    }
}

/**
 * What an intent brings. Only content:// addresses are taken as files: a file:// address could point another app's request
 * at this app's own private files, the API key among them.
 */
fun draftFrom(context: Context, intent: Intent): Draft? {
    val streams: List<Uri> = when (intent.action) {
        Intent.ACTION_SEND -> listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
        Intent.ACTION_SEND_MULTIPLE -> IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
        else -> emptyList()
    }
    if (streams.isNotEmpty()) {
        val files = streams.filter { it.scheme == "content" }.take(100).map { context.describeFile(it) }
        return if (files.isEmpty()) null else Draft.Files(files)
    }
    val text = when (intent.action) {
        Intent.ACTION_SEND -> intent.getCharSequenceExtra(Intent.EXTRA_TEXT)
        Intent.ACTION_PROCESS_TEXT -> intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)
        else -> null
    }?.toString()
    return when (val shared = readShared(text, intent.getStringExtra(Intent.EXTRA_SUBJECT))) {
        is Incoming.Link -> Draft.Link(shared.url, shared.title)
        is Incoming.Text -> Draft.Text(shared.text)
        Incoming.Nothing -> null
    }
}
