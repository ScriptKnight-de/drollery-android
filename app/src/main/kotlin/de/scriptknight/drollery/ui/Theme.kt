package de.scriptknight.drollery.ui

import androidx.compose.ui.text.style.LineBreak
import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.core.view.WindowCompat
import de.scriptknight.drollery.Look
import de.scriptknight.drollery.Mode
import de.scriptknight.drollery.R
import de.scriptknight.drollery.Style
import de.scriptknight.drollery.drollery

/** The colours Material has no name for. The values are those of the web app's stylesheets. */
@Immutable
data class Palette(
    val style: Style,
    val dark: Boolean,
    val accent: Color,
    val onAccent: Color,
    val panel: Color,
    val ink: Color,              // outlines
    val shadow: Color,           // the hard, coloured shadow under things
    val bunting: List<Color>,
    val display: FontFamily,     // headings
)

val LocalPalette = staticCompositionLocalOf<Palette> { error("DrolleryTheme is missing") }

private val Almendra = FontFamily(Font(R.font.almendra_bold, FontWeight.Bold))
private val Pixelify = FontFamily(Font(R.font.pixelify_sans))

/** The colour of each kind of item, so they can be told apart at a glance. */
fun kindColor(kind: String, dark: Boolean): Color = Color(
    when (kind) {
        "image" -> if (dark) 0xFFFF5FA8 else 0xFFC81E6C
        "gif" -> if (dark) 0xFFB58CFF else 0xFF7A33C4
        "video" -> if (dark) 0xFF3DB5FF else 0xFF0869B4
        "audio" -> if (dark) 0xFF3FE086 else 0xFF0A7A42
        "album" -> if (dark) 0xFFFFA23D else 0xFFA84F07
        else -> if (dark) 0xFFFF7A6B else 0xFFB8332A
    },
)

fun isDark(look: Look, system: Boolean) = when (look.mode) {
    Mode.SYSTEM -> system
    Mode.LIGHT -> false
    Mode.DARK -> true
}

@Composable
fun DrolleryTheme(content: @Composable () -> Unit) {
    val look = LocalContext.current.drollery.looks.look
    val dark = isDark(look, isSystemInDarkTheme())
    val accent = Color(look.accent.argb)
    val onAccent = if (look.accent.lightText) Color.White else Color(0xFF16120A)
    // the highlight colour as text: darker on a light page, lighter on a dark one, so that it can be read
    val accentInk = if (dark) lerp(accent, Color.White, 0.3f) else lerp(accent, Color.Black, 0.5f)
    val background = if (dark) Color(0xFF15141A) else Color(0xFFFBF7EF)
    val panel = if (dark) Color(0xFF1D1C24) else Color(0xFFFFFFFF)
    val panel2 = if (dark) Color(0xFF272531) else Color(0xFFF1EBDD)
    val text = if (dark) Color(0xFFF1EEF8) else Color(0xFF26222E)
    val text2 = if (dark) Color(0xFFB0ABC2) else Color(0xFF5E586C)
    val line = if (dark) Color(0x55FFFFFF) else Color(0x55281E0A)
    val ink = when {
        look.style == Style.PLAIN -> line.compositeOver(panel)
        dark -> Color(0xFF05040A)
        else -> Color(0xFF33261A)
    }

    val scheme = (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = accentInk, onPrimary = background,
        primaryContainer = accent, onPrimaryContainer = onAccent,
        secondaryContainer = accent, onSecondaryContainer = onAccent,
        background = background, onBackground = text,
        surface = panel, onSurface = text,
        surfaceVariant = panel2, onSurfaceVariant = text2,
        surfaceContainer = panel, surfaceContainerHigh = panel, surfaceContainerHighest = panel2, surfaceContainerLow = panel,
        outline = text2, outlineVariant = line.compositeOver(panel),
        error = if (dark) Color(0xFFFF8A80) else Color(0xFFB3261E),
    )
    val display = when (look.style) {
        Style.PLAYFUL -> Almendra
        Style.PIXEL -> Pixelify
        Style.PLAIN -> FontFamily.Default
    }
    val base = Typography()
    fun TextStyle.heading() = copy(fontFamily = display, fontWeight = if (look.style == Style.PIXEL) FontWeight.Normal else FontWeight.Bold, lineBreak = LineBreak.Heading)
    fun TextStyle.body() = if (look.style == Style.PIXEL) copy(fontFamily = Pixelify) else this
    val type = Typography(
        headlineMedium = base.headlineMedium.heading(), headlineSmall = base.headlineSmall.heading(),
        titleLarge = base.titleLarge.heading(), titleMedium = base.titleMedium.heading(),
        titleSmall = base.titleSmall.body(), bodyLarge = base.bodyLarge.body(), bodyMedium = base.bodyMedium.body(), bodySmall = base.bodySmall.body(),
        labelLarge = base.labelLarge.body(), labelMedium = base.labelMedium.body(), labelSmall = base.labelSmall.body(),
    )
    val palette = Palette(
        style = look.style, dark = dark, accent = accent, onAccent = onAccent, panel = panel, ink = ink,
        shadow = lerp(accent, Color.Black, if (dark) 0.55f else 0.4f),
        bunting = listOf(accent, rotate(accent, 130f), rotate(accent, 250f), Color(0xFFFFF6DC)),
        display = display,
    )

    // the system's status bar takes the colour of the app's header, with icons that can be seen on it
    val view = LocalView.current
    val bar = headerColor(palette)
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            window.statusBarColor = bar.toArgb()
            window.navigationBarColor = background.toArgb()
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !dark
            WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = !dark
        }
    }
    MaterialTheme(colorScheme = scheme, typography = type) {
        // our panels are not Material surfaces, so the text colour is set here: without it text is black, also on dark
        CompositionLocalProvider(LocalPalette provides palette, LocalContentColor provides text, content = content)
    }
}

/** Digits of one width, so a running time does not jitter. */
fun TextStyle.tabular(): TextStyle = copy(fontFeatureSettings = "tnum")

fun headerColor(p: Palette): Color = if (p.style == Style.PLAIN) p.panel else p.accent.copy(alpha = 0.16f).compositeOver(p.panel)

private fun rotate(color: Color, degrees: Float): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(color.toArgb(), hsv)
    hsv[0] = (hsv[0] + degrees) % 360
    return Color(android.graphics.Color.HSVToColor(hsv))
}
