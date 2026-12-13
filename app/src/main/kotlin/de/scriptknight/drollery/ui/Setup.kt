package de.scriptknight.drollery.ui

import de.scriptknight.drollery.activity
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.runtime.remember
import android.os.Build
import android.view.View
import android.view.autofill.AutofillManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.scriptknight.drollery.R
import de.scriptknight.drollery.core.Address
import de.scriptknight.drollery.core.AddressProblem
import de.scriptknight.drollery.core.Drollery
import de.scriptknight.drollery.core.normalizeServer
import de.scriptknight.drollery.drollery
import de.scriptknight.drollery.explain
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The first start. */
@Composable
fun SetupScreen(onConnected: () -> Unit) {
    Column(Modifier.fillMaxSize().wall()) {
        Header("Drollery")
        Column(Modifier.verticalScroll(rememberScrollState()).imePadding().padding(16.dp)) {
            Panel {
                Text(stringResource(R.string.connect_title), style = MaterialTheme.typography.headlineMedium)
                Text(stringResource(R.string.connect_text), color = MaterialTheme.colorScheme.onSurfaceVariant)
                ConnectForm(onConnected)
            }
        }
    }
}

/** A key typed but not yet connected with. It outlives a rebuilt screen and, being a secret, is never written to saved state. */
class KeyDraft : ViewModel() {
    var typed by mutableStateOf<String?>(null)
}

/** Server address and key, checked against the server before they are kept. */
@Composable
fun ConnectForm(onConnected: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings = context.drollery.settings
    var server by rememberSaveable { mutableStateOf(settings.server) }
    val draft: KeyDraft = viewModel()
    val key = draft.typed ?: settings.key
    val activity = context.activity()
    DisposableEffect(Unit) {
        onDispose { if (activity?.isChangingConfigurations != true) draft.typed = null }      // left, not merely rebuilt
    }
    var busy by rememberSaveable { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf("") }

    fun connect() {
        val address = normalizeServer(server)
        if (address is Address.Bad) {
            error = context.getString(
                when (address.problem) {
                    AddressProblem.EMPTY -> R.string.err_empty
                    AddressProblem.NOT_AN_ADDRESS -> R.string.err_address
                    AddressProblem.NEEDS_HTTPS -> R.string.err_https
                },
            )
            return
        }
        if (key.isBlank()) {
            error = context.getString(R.string.err_key)
            return
        }
        val url = (address as Address.Ok).url
        busy = true
        error = ""
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { Drollery(url, key.trim()).me() } }
                .onSuccess {
                    // tells the password manager that the sign-in worked, so it can offer to save it
                    if (Build.VERSION.SDK_INT >= 26) context.getSystemService(AutofillManager::class.java)?.commit()
                    context.drollery.connect(url, key.trim())
                    draft.typed = null
                    onConnected()
                }
                .onFailure { error = context.explain(it) }
            busy = false
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        LoginField(stringResource(R.string.server), server, { server = it }, View.AUTOFILL_HINT_USERNAME)
        LoginField(stringResource(R.string.api_key), key, { draft.typed = it }, View.AUTOFILL_HINT_PASSWORD, secret = true)
        if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error)
        PrimaryButton(onClick = ::connect, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.connect)) }
    }
}
