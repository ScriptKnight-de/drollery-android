package de.scriptknight.drollery.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import kotlinx.coroutines.delay

/** The colour a sound gets in the web app: spread over the colour wheel by its number, so neighbours differ. */
fun soundHue(id: Int): Float = ((id * 137.508) % 360).toFloat()

/** A tint of the sound's colour for what lies behind its button: a card, a pad, the stage of its own page. */
fun soundTint(id: Int, base: Color, amount: Float = 0.16f): Color = Color.hsl(soundHue(id), 0.75f, 0.55f).copy(alpha = amount).compositeOverColor(base)

private fun Color.compositeOverColor(background: Color): Color {
    val a = alpha
    return Color(red * a + background.red * (1 - a), green * a + background.green * (1 - a), blue * a + background.blue * (1 - a), 1f)
}

private val INK = Color(0xFF16120A)

/**
 * The round soundboard button of the web app: a glossy ball in the sound's own colour on a darker edge. It sinks when the
 * sound plays, shows play or pause, and a ring fills round it as the sound goes on ([progress], 0 to 1, while [loaded], that is
 * while this is the sound the player holds, playing or not). [accent] colours the ring.
 */
@Composable
fun SoundButton(
    id: Int,
    playing: Boolean,
    loaded: Boolean,
    progress: Float,
    accent: Color,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val hue = soundHue(id)
    val light = Color.hsl(hue, 0.90f, 0.74f)
    val main = Color.hsl(hue, 0.76f, 0.52f)
    val edge = Color.hsl(hue, 0.70f, 0.30f)
    // pressed, it sits 5 dp lower and its edge shows only 2 dp: the same two numbers as in the web app (7 and 2)
    val sunk by animateDpAsState(if (playing) 5.dp else 0.dp, tween(100), label = "sink")
    Canvas(
        modifier.aspectRatio(1f)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .semantics { contentDescription = label },
    ) {
        val inset = 10.dp.toPx()
        val diameter = size.width - 2 * inset
        val radius = diameter / 2
        val top = size.height / 2 - radius - 3.dp.toPx() + sunk.toPx()
        val centre = Offset(size.width / 2, top + radius)
        val depth = (7.dp - sunk).toPx().coerceAtLeast(2.dp.toPx())

        if (loaded) drawRing(centre, radius + 7.dp.toPx() - 2.5.dp.toPx(), progress, accent)
        // the soft shadow on the ground, then the edge, then the ball
        for (step in 0..5) drawCircle(Color.Black.copy(alpha = 0.035f), radius + step * 1.6.dp.toPx(), centre + Offset(0f, depth + 4.dp.toPx()))
        drawCircle(edge, radius, centre + Offset(0f, depth))
        drawCircle(
            Brush.radialGradient(
                0f to light, 0.62f to main, 1f to main,
                center = Offset(centre.x - radius + diameter * 0.35f, centre.y - radius + diameter * 0.28f), radius = diameter * 0.97f,
            ),
            radius, centre,
        )
        drawSymbol(centre, diameter, playing)
    }
}

private fun DrawScope.drawRing(centre: Offset, radius: Float, progress: Float, accent: Color) {
    val width = 5.dp.toPx()
    val box = Size(radius * 2, radius * 2)
    val corner = Offset(centre.x - radius, centre.y - radius)
    drawArc(accent.copy(alpha = 0.22f), 0f, 360f, false, corner, box, style = Stroke(width))
    drawArc(accent, -90f, 360f * progress.coerceIn(0f, 1f), false, corner, box, style = Stroke(width, cap = StrokeCap.Butt))
}

private fun DrawScope.drawSymbol(centre: Offset, diameter: Float, playing: Boolean) {
    val half = diameter * 0.42f / 2                       // the symbol is 42% of the button
    if (playing) {
        val bar = half * 0.62f
        drawRect(INK, Offset(centre.x - half * 0.78f, centre.y - half), Size(bar, half * 2))
        drawRect(INK, Offset(centre.x + half * 0.78f - bar, centre.y - half), Size(bar, half * 2))
    } else {
        val nudge = diameter * 0.04f                      // a triangle looks centred when it sits a little right
        drawPath(
            Path().apply {
                moveTo(centre.x - half * 0.72f + nudge, centre.y - half)
                lineTo(centre.x + half * 0.95f + nudge, centre.y)
                lineTo(centre.x - half * 0.72f + nudge, centre.y + half)
                close()
            },
            INK,
        )
    }
}

/** How far the player is through the sound it holds, 0 to 1. It looks about five times a second, and only while sounding. */
@Composable
fun rememberProgress(player: Player?): Float {
    var fraction by remember(player) { mutableStateOf(0f) }
    var running by remember(player) { mutableStateOf(player?.isPlaying == true) }
    fun read(p: Player) {
        val length = p.duration
        fraction = if (length > 0) (p.currentPosition.toFloat() / length).coerceIn(0f, 1f) else 0f
    }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onEvents(source: Player, events: Player.Events) {
                running = source.isPlaying
                read(source)
            }
        }
        player?.addListener(listener)
        onDispose { player?.removeListener(listener) }
    }
    LaunchedEffect(player, running) {
        while (running && player != null) {
            read(player)
            delay(200)
        }
    }
    return fraction
}
