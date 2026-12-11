package de.scriptknight.drollery.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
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

/** Connecting to a server; also the settings screen once connected. */
@Composable
fun SetupScreen(onConnected: () -> Unit, onBack: (() -> Unit)?, onDisconnected: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings = context.drollery.settings
    var server by rememberSaveable { mutableStateOf(settings.server) }
    var key by rememberSaveable { mutableStateOf(settings.key) }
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
                .onSuccess { context.drollery.connect(url, key.trim()); onConnected() }
                .onFailure { error = context.explain(it) }
            busy = false
        }
    }

    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (onBack != null) TextButton(onClick = onBack) { Text(stringResource(R.string.back)) }
            Text(stringResource(R.string.connect_title), style = MaterialTheme.typography.headlineMedium)
            Text(stringResource(R.string.connect_text), color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(
                server, { server = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.server)) },
                placeholder = { Text("drollery.example.org") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrect = false),
            )
            OutlinedTextField(
                key, { key = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.api_key)) }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrect = false),
            )
            if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error)
            Button(onClick = ::connect, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.connect)) }
            if (onBack != null && settings.configured) {
                OutlinedButton(onClick = { context.drollery.disconnect(); onDisconnected() }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.disconnect))
                }
            }
        }
    }
}
