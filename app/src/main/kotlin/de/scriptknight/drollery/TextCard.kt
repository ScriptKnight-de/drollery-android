package de.scriptknight.drollery

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import java.io.ByteArrayOutputStream

/** A clipped passage as a picture, so it has a card in the library. The full text goes into the description. */
fun textCard(text: String): ByteArray {
    val width = 1080
    val margin = 80
    val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#2B2115")
        textSize = if (text.length < 120) 68f else 46f
        typeface = Typeface.SERIF
    }
    val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, width - 2 * margin)
        .setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(0f, 1.2f).setMaxLines(24)
        .setEllipsize(android.text.TextUtils.TruncateAt.END).build()
    val height = maxOf(layout.height + 2 * margin, width * 3 / 4)
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    Canvas(bitmap).apply {
        drawColor(Color.parseColor("#FFF3D6"))
        translate(margin.toFloat(), (height - layout.height) / 2f)
        layout.draw(this)
    }
    return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
}
