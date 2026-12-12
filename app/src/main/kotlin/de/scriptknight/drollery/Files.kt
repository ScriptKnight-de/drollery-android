package de.scriptknight.drollery

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import de.scriptknight.drollery.core.Drollery
import de.scriptknight.drollery.core.Item
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.RequestBody
import okio.BufferedSink
import okio.source
import java.io.File
import java.io.IOException

data class PickedFile(val uri: Uri, val name: String, val mime: String, val size: Long)

/** The name, type and size of something another app handed over. Drollery decides by the name's ending what it is. */
fun Context.describeFile(uri: Uri): PickedFile {
    var name = ""
    var size = -1L
    runCatching {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use {
            if (it.moveToFirst()) {
                name = it.getString(0).orEmpty()
                if (!it.isNull(1)) size = it.getLong(1)
            }
        }
    }
    val mime = contentResolver.getType(uri) ?: "application/octet-stream"
    if (name.isEmpty()) name = uri.lastPathSegment?.substringAfterLast('/').orEmpty().ifEmpty { "file" }
    val ending = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)
    if ('.' !in name && ending != null) name = "$name.$ending"
    return PickedFile(uri, name, mime, size)
}

/** Streams the file while it is sent, so a long video never has to fit into memory. */
fun Context.body(file: PickedFile): RequestBody = object : RequestBody() {
    override fun contentType() = file.mime.toMediaTypeOrNull()
    override fun contentLength() = file.size
    override fun writeTo(sink: BufferedSink) {
        val input = contentResolver.openInputStream(file.uri) ?: throw IOException("cannot read ${file.name}")
        input.use { sink.writeAll(it.source()) }
    }
}

/** Fetch an item's file and hand it to another app (a messenger, say) as a file, not as a link. Blocks. */
fun Context.fetchForSharing(api: Drollery, item: Item): Intent {
    val folder = File(cacheDir, "shared").apply { deleteRecursively(); mkdirs() }
    val base = item.title.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]+"), " ").trim().take(80).ifEmpty { "drollery" }
    val target = File(folder, base + item.ext)
    api.download(item.url ?: throw IOException("no file"), target)
    val uri = FileProvider.getUriForFile(this, "$packageName.files", target)
    // a browser-friendly copy is served as MP4 whatever the original was; the original is what "?original=1" would give
    val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(item.ext.removePrefix(".")) ?: item.mime
    return Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        .apply { clipData = android.content.ClipData.newRawUri("", uri) }
}

/** Fetch one track of an album and hand it to another app as a file. Blocks. */
fun Context.fetchTrackForSharing(api: Drollery, track: de.scriptknight.drollery.core.Track): Intent {
    val folder = File(cacheDir, "shared").apply { deleteRecursively(); mkdirs() }
    val (file, mime) = api.downloadNamed(track.url, folder, track.title.ifBlank { "track" } + ".mp3")
    val uri = FileProvider.getUriForFile(this, "$packageName.files", file)
    return Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        .apply { clipData = android.content.ClipData.newRawUri("", uri) }
}
