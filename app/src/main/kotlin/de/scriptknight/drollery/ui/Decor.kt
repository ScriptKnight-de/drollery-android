package de.scriptknight.drollery.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.scriptknight.drollery.R
import de.scriptknight.drollery.Style

/** The shape of cards, panels and buttons: hand-drawn and uneven, gently rounded, or square blocks. */
@Composable
fun stickerShape(): Shape = when (LocalPalette.current.style) {
    Style.PLAYFUL -> RoundedCornerShape(topStart = 18.dp, topEnd = 12.dp, bottomEnd = 20.dp, bottomStart = 14.dp)
    Style.PLAIN -> RoundedCornerShape(14.dp)
    Style.PIXEL -> RectangleShape
}

/** Outline and hard shadow, then the fill. */
@Composable
fun Modifier.sticker(fill: Color = LocalPalette.current.panel, depth: Dp = 4.dp, shape: Shape = stickerShape()): Modifier {
    val p = LocalPalette.current
    val plain = p.style == Style.PLAIN
    val shadowed = if (plain) this else drawBehind {
        val outline: Outline = shape.createOutline(size, layoutDirection, this)
        translate(depth.toPx(), depth.toPx()) { drawOutline(outline, p.shadow) }
    }
    return shadowed.clip(shape).background(fill).border(if (plain) 1.dp else 2.5.dp, p.ink, shape)
}

/** A block of content that belongs together, set off from what is around it. */
@Composable
fun Panel(modifier: Modifier = Modifier, heading: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().sticker().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (heading != null) Text(heading, style = MaterialTheme.typography.titleMedium)
        content()
    }
}

/** The main action of a screen, in the highlight colour. */
@Composable
fun PrimaryButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) {
    val p = LocalPalette.current
    Button(
        onClick, modifier.heightIn(min = 46.dp), enabled = enabled, shape = stickerShape(),
        border = if (p.style == Style.PLAIN) null else BorderStroke(2.dp, p.ink),
        colors = ButtonDefaults.buttonColors(containerColor = p.accent, contentColor = p.onAccent),
        content = content,
    )
}

@Composable
fun SecondaryButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) {
    val p = LocalPalette.current
    OutlinedButton(
        onClick, modifier.heightIn(min = 46.dp), enabled = enabled, shape = stickerShape(),
        border = BorderStroke(if (p.style == Style.PLAIN) 1.dp else 2.dp, p.ink.takeIf { p.style != Style.PLAIN } ?: MaterialTheme.colorScheme.outline),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = p.panel, contentColor = MaterialTheme.colorScheme.onSurface),
        content = content,
    )
}

/** The wall behind everything: weathered stone, nothing, or bricks, washed with the highlight colour. */
@Composable
fun Modifier.wall(): Modifier {
    val p = LocalPalette.current
    val background = MaterialTheme.colorScheme.background
    val resources = LocalContext.current.resources
    val density = LocalDensity.current.density
    val brush = remember(p.style, p.dark, density) {
        val picture = when (p.style) {
            Style.PLAYFUL -> if (p.dark) R.drawable.wall_dark else R.drawable.wall_light
            Style.PIXEL -> if (p.dark) R.drawable.bricks_dark else R.drawable.bricks_light
            Style.PLAIN -> null
        } ?: return@remember null
        val bitmap = android.graphics.BitmapFactory.decodeResource(resources, picture) ?: return@remember null
        // the stones are drawn for a screen of 1 px per point: scaled to the phone's density, blocky ones stay sharp
        val scaled = android.graphics.Bitmap.createScaledBitmap(
            bitmap, (bitmap.width * density / 2).toInt(), (bitmap.height * density / 2).toInt(), p.style != Style.PIXEL,
        ).asImageBitmap()
        ShaderBrush(ImageShader(scaled, TileMode.Repeated, TileMode.Repeated))
    }
    return background(background).drawBehind {
        if (p.style == Style.PIXEL) drawRect(p.accent.copy(alpha = 0.18f))
        if (brush != null) drawRect(brush)
        if (p.style == Style.PLAYFUL) drawRect(p.accent.copy(alpha = 0.10f))
    }
}

/** The string of little flags under the header (Playful only), or a plain line. */
@Composable
fun Bunting(modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    if (p.style != Style.PLAYFUL) {
        Box(modifier.fillMaxWidth().height(if (p.style == Style.PIXEL) 4.dp else 1.dp).background(p.ink))
        return
    }
    Column(modifier) {
        Box(Modifier.fillMaxWidth().height(2.5.dp).background(p.ink))
        Canvas(Modifier.fillMaxWidth().height(16.dp)) {
            val flag = 24.dp.toPx()
            var x = 0f
            var n = 0
            while (x < size.width) {
                val path = Path().apply {
                    moveTo(x + 2.dp.toPx(), 0f)
                    lineTo(x + flag - 2.dp.toPx(), 0f)
                    lineTo(x + flag / 2, size.height)
                    close()
                }
                drawPath(path, p.bunting[n % p.bunting.size])
                x += flag
                n++
            }
        }
    }
}

/** The bar at the top of a screen. */
@Composable
fun Header(title: String, modifier: Modifier = Modifier, navigation: (@Composable () -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) {
    val p = LocalPalette.current
    Column(modifier) {
        Row(
            Modifier.fillMaxWidth().background(headerColor(p)).padding(PaddingValues(start = if (navigation == null) 16.dp else 4.dp, end = 4.dp)).heightIn(min = 60.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            navigation?.invoke()
            Text(title, Modifier.weight(1f).padding(vertical = 8.dp), style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface)
            actions()
        }
        Bunting()
    }
}

/** A strip of tape across the top of a card. */
@Composable
fun Tape(number: Int, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    Box(modifier.height(14.dp).background(p.bunting[number % 3].copy(alpha = 0.9f)))
}
