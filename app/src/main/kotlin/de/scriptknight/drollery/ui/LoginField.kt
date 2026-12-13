package de.scriptknight.drollery.ui

import android.os.Build
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.util.TypedValue
import android.view.View
import android.widget.EditText
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import de.scriptknight.drollery.R

/**
 * A field of the sign-in form. It is Android's own text field, not a drawn one, because that is what password managers
 * (Bitwarden, 1Password, Google) recognise: it says what it holds through its autofill hint and input type.
 * [hint] is View.AUTOFILL_HINT_USERNAME or View.AUTOFILL_HINT_PASSWORD; [secret] hides what is typed.
 */
@Composable
fun LoginField(label: String, value: String, onChange: (String) -> Unit, hint: String, secret: Boolean = false) {
    var shown by rememberSaveable { mutableStateOf(false) }
    val change by rememberUpdatedState(onChange)
    val text = MaterialTheme.colorScheme.onSurface.toArgb()
    val faint = MaterialTheme.colorScheme.onSurfaceVariant.toArgb()
    val placeholder = remember(secret) { if (secret) "drl_…" else "drollery.example.org" }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        Row(Modifier.fillMaxWidth().sticker(depth = 3.dp).heightIn(min = 52.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            AndroidView(
                modifier = Modifier.weight(1f),
                factory = { context ->
                    EditText(context).apply {
                        id = if (secret) R.id.login_password else R.id.login_username       // an id lets a manager find the field again
                        background = null
                        isSingleLine = true
                        isSaveEnabled = !secret                  // the key is not written into the saved screen state
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                        contentDescription = label
                        this.hint = placeholder
                        if (Build.VERSION.SDK_INT >= 26) {
                            setAutofillHints(hint)
                            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_YES
                        }
                        addTextChangedListener(object : TextWatcher {
                            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                            override fun afterTextChanged(s: Editable?) = change(s?.toString().orEmpty())
                        })
                    }
                },
                update = { field ->
                    field.setTextColor(text)
                    field.setHintTextColor(faint)
                    val type = InputType.TYPE_CLASS_TEXT or when {
                        !secret -> InputType.TYPE_TEXT_VARIATION_URI or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                        shown -> InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                        else -> InputType.TYPE_TEXT_VARIATION_PASSWORD
                    }
                    if (field.inputType != type) field.inputType = type
                    if (field.text.toString() != value) field.setText(value)
                },
            )
            if (secret) TextButton(onClick = { shown = !shown }) { Text(stringResource(if (shown) R.string.hide else R.string.show)) }
        }
    }
}
