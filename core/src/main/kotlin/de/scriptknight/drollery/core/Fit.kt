package de.scriptknight.drollery.core

/** Why a file cannot go into the library. */
enum class Unfit { TYPE, EMPTY }

// what the server takes: it decides by the file name's ending (pictures, video and sound; no SVG, no documents)
private val ENDINGS = setOf(
    "jpg", "jpeg", "jfif", "png", "gif", "webp", "avif", "bmp", "tif", "tiff", "heic", "heif",
    "mp4", "m4v", "webm", "mov", "mkv", "avi", "3gp", "3g2", "ts", "mts", "m2ts", "flv", "wmv", "mpg", "mpeg", "ogv",
    "mp3", "m4a", "m4b", "aac", "ogg", "oga", "opus", "wav", "flac", "wma", "amr", "mid", "weba", "mka",
)

/** Checked before anything is sent, so nobody waits for an upload that is refused at the end. Null means it fits. */
fun unfit(name: String, size: Long): Unfit? = when {
    name.substringAfterLast('.', "").lowercase() !in ENDINGS -> Unfit.TYPE
    size == 0L -> Unfit.EMPTY
    else -> null
}
