package de.scriptknight.drollery

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

enum class Mode { SYSTEM, LIGHT, DARK }

/** The three styles of the web app: a medieval fair, no decoration, and block-built pixel scenery. */
enum class Style { PLAYFUL, PLAIN, PIXEL }

/** The ten highlight colours of the web app. [lightText]: white reads better than dark on the two deepest. */
enum class Accent(val argb: Long, val lightText: Boolean = false) {
    GOLD(0xFFFFB800), TOMATO(0xFFFF3D2E), PINK(0xFFFF2D87), GRAPE(0xFF9B3DFF, true), INDIGO(0xFF4457FF, true),
    SKY(0xFF00A2FF), TEAL(0xFF00C9A7), MINT(0xFF1FD65F), LIME(0xFFA3E000), ORANGE(0xFFFF7A00),
}

/** How big the cards in the library are: [width] is the least a card takes, so a phone shows three, two or one per row. */
enum class CardSize(val width: Int) { SMALL(100), MEDIUM(148), LARGE(260) }

data class Look(
    val mode: Mode = Mode.SYSTEM,
    val style: Style = Style.PLAYFUL,
    val accent: Accent = Accent.GOLD,
    val cards: CardSize = CardSize.MEDIUM,
)

/** Appearance, kept apart from the connection so that disconnecting does not reset it. Screens redraw when it changes. */
class LookStore(context: Context) {
    private val prefs = context.getSharedPreferences("look", Context.MODE_PRIVATE)

    private var state by mutableStateOf(
        Look(
            read("mode", Mode.SYSTEM), read("style", Style.PLAYFUL), read("accent", Accent.GOLD), read("cards", CardSize.MEDIUM),
        ),
    )

    var look: Look
        get() = state
        set(value) {
            state = value
            prefs.edit().putString("mode", value.mode.name).putString("style", value.style.name)
                .putString("accent", value.accent.name).putString("cards", value.cards.name).apply()
        }

    private inline fun <reified T : Enum<T>> read(key: String, fallback: T): T =
        enumValues<T>().firstOrNull { it.name == prefs.getString(key, null) } ?: fallback
}
