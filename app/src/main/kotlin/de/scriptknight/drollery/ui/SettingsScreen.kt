package de.scriptknight.drollery.ui

import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import android.net.Uri
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.scriptknight.drollery.Accent
import de.scriptknight.drollery.CardSize
import de.scriptknight.drollery.Language
import de.scriptknight.drollery.Mode
import de.scriptknight.drollery.activity
import de.scriptknight.drollery.R
import de.scriptknight.drollery.Style
import de.scriptknight.drollery.drollery

private const val KOFI = "https://ko-fi.com/scriptknight"

private val LANGUAGES = listOf(Language.SYSTEM to R.string.language_system, Language.ENGLISH to R.string.language_english, Language.GERMAN to R.string.language_german)
private val MODES = listOf(Mode.SYSTEM to R.string.mode_system, Mode.LIGHT to R.string.mode_light, Mode.DARK to R.string.mode_dark)
private val STYLES = listOf(Style.PLAYFUL to R.string.style_playful, Style.PLAIN to R.string.style_plain, Style.PIXEL to R.string.style_pixel)
private val SIZES = listOf(CardSize.SMALL to R.string.size_small, CardSize.MEDIUM to R.string.size_medium, CardSize.LARGE to R.string.size_large)
private val ACCENT_NAMES = mapOf(
    Accent.GOLD to R.string.accent_gold, Accent.TOMATO to R.string.accent_tomato, Accent.PINK to R.string.accent_pink,
    Accent.GRAPE to R.string.accent_grape, Accent.INDIGO to R.string.accent_indigo, Accent.SKY to R.string.accent_sky,
    Accent.TEAL to R.string.accent_teal, Accent.MINT to R.string.accent_mint, Accent.LIME to R.string.accent_lime,
    Accent.ORANGE to R.string.accent_orange,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(onBack: () -> Unit, onConnected: () -> Unit, onDisconnected: () -> Unit) {
    val context = LocalContext.current
    val store = context.drollery.looks
    val look = store.look
    Column(Modifier.fillMaxSize().wall()) {
        Header(
            stringResource(R.string.settings),
            navigation = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
        )
        Column(Modifier.verticalScroll(rememberScrollState()).imePadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Panel(heading = stringResource(R.string.language)) {
                Choice(stringResource(R.string.language_pick), LANGUAGES, Language.chosen(context)) {
                    Language.choose(context, it)
                    context.activity()?.recreate()                 // every text again, in the new language
                }
            }
            Panel(heading = stringResource(R.string.appearance)) {
                Choice(stringResource(R.string.mode), MODES, look.mode) { store.look = look.copy(mode = it) }
                Choice(stringResource(R.string.style), STYLES, look.style) { store.look = look.copy(style = it) }
                Text(stringResource(R.string.highlight), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (accent in Accent.entries) {
                        val name = stringResource(ACCENT_NAMES.getValue(accent))
                        val chosen = accent == look.accent
                        Box(
                            Modifier.size(44.dp).clip(CircleShape).background(Color(accent.argb))
                                .border(if (chosen) 3.dp else 1.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                .selectable(selected = chosen) { store.look = look.copy(accent = accent) }
                                .semantics { contentDescription = name },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (chosen) Icon(Icons.Filled.Check, null, tint = if (accent.lightText) Color.White else Color.Black)
                        }
                    }
                }
                Choice(stringResource(R.string.card_size), SIZES, look.cards) { store.look = look.copy(cards = it) }
            }
            Panel(heading = stringResource(R.string.server_heading)) {
                ConnectForm(onConnected)
                SecondaryButton(onClick = { context.drollery.disconnect(); onDisconnected() }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.disconnect))
                }
            }
            // the last thing on the page: where to say thanks
            Panel(heading = stringResource(R.string.support)) {
                Text(stringResource(R.string.support_text))
                PrimaryButton(onClick = {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(KOFI))) }
                }, modifier = Modifier.fillMaxWidth()) {
                    Icon(painterResource(R.drawable.ic_kofi), null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.support_kofi))
                }
            }
        }
    }
}

/** One setting with a few choices, all visible at once. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> Choice(label: String, options: List<Pair<T, Int>>, selected: T, onSelect: (T) -> Unit) {
    Text(label, style = MaterialTheme.typography.labelLarge)
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((value, name) in options) {
            FilterChip(selected = value == selected, onClick = { onSelect(value) }, label = { Text(stringResource(name)) })
        }
    }
}
