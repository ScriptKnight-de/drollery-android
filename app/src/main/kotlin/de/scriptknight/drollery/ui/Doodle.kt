package de.scriptknight.drollery.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.scriptknight.drollery.Style

/** The wizard: the web app shows him on empty soundboards and an empty job list. */
const val WIZARD = "wizard"

/**
 * An empty page as the web app shows it: a drawing (a random one unless [doodle] names it), what is the matter and what
 * helps. The plain style has no drawings.
 */
@Composable
fun Empty(title: String, hint: String = "", doodle: String? = null, content: @Composable () -> Unit = {}) {
    val p = LocalPalette.current
    val picked = rememberSaveable { DOODLES.indices.random() }
    Column(
        Modifier.fillMaxWidth().padding(vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (p.style != Style.PLAIN) Doodle(DOODLES.firstOrNull { it.name == doodle } ?: DOODLES[picked])
        // the words sit straight on the wall: a label plate each
        Text(
            title,
            (if (p.style == Style.PLAYFUL) Modifier.rotate(-1.5f) else Modifier).sticker(depth = 3.dp).padding(horizontal = 20.dp, vertical = 8.dp),
            style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center,
        )
        if (hint.isNotEmpty()) Text(
            hint, Modifier.sticker(depth = 2.dp).padding(horizontal = 14.dp, vertical = 8.dp),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
        )
        content()
    }
}

/** Line art in the highlight colour that bobs a little (playful), or a scene of blocks (pixel). */
@Composable
private fun Doodle(art: DoodleArt) {
    val p = LocalPalette.current
    val size = Modifier.widthIn(max = 280.dp).fillMaxWidth(0.8f)
    if (p.style == Style.PIXEL) {
        val blocks = remember(art) { art.pixels.split(';').map { it.split(' ') } }
        Canvas(size.aspectRatio(art.width.toFloat() / art.height)) {
            val cell = this.size.width / art.width
            for ((key, x, y, w, h) in blocks) drawRect(
                pixelColor(key, p.accent), Offset(x.toInt() * cell, y.toInt() * cell),
                Size(w.toInt() * cell + 0.5f, h.toInt() * cell + 0.5f),          // a hair more, so no seams show between blocks
            )
        }
        return
    }
    val solid = remember(art) { PathParser().parsePathString(art.lines).toPath() }
    val faint = remember(art) { PathParser().parsePathString(art.faint).toPath() }
    // a few bobs when it appears, then it rests: an empty page has no business drawing for ever
    val bob = remember(art) { Animatable(0f) }
    LaunchedEffect(art) {
        repeat(3) {
            bob.animateTo(-9f, tween(1700))
            bob.animateTo(0f, tween(1700))
        }
    }
    Canvas(size.aspectRatio(240f / 112f).graphicsLayer { translationY = bob.value * density }) {
        val line = Stroke(3f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        scale(this.size.width / 240f, pivot = Offset.Zero) {
            drawPath(faint, p.accent.copy(alpha = 0.36f), style = line)
            drawPath(solid, p.accent.copy(alpha = 0.9f), style = line)
        }
    }
}

/** The colours of the web app's pixel art (the .p* classes of style-pixel.css). */
private fun pixelColor(key: String, accent: Color): Color = when (key) {
    "A" -> accent
    "a" -> lerp(accent, Color.Black, 0.38f)
    "q" -> lerp(accent, Color.White, 0.4f)
    else -> Color(
        when (key) {
            "K" -> 0xFF1B1822; "S" -> 0xFFA3A9B0; "s" -> 0xFF737A82; "d" -> 0xFF4D5259; "W" -> 0xFF8A5A2B; "w" -> 0xFF5C3A1A
            "G" -> 0xFF5EA83B; "g" -> 0xFF3C7A28; "F" -> 0xFFF0B88A; "Y" -> 0xFFFFC233; "y" -> 0xFFC98A10; "R" -> 0xFFD63A3A
            "B" -> 0xFF3A6FD6; "b" -> 0xFF24448A; "E" -> 0xFFFFFFFF; "M" -> 0xFFCFD6DD; "m" -> 0xFF8D96A0; "O" -> 0xFFFF8A1F
            else -> 0xFF1B1822
        },
    )
}
