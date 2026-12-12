package de.scriptknight.drollery.core

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import java.util.concurrent.TimeUnit

/** Something on a web page that can be saved on its own. [kind] is image, video or audio; [preview] a picture of it. */
data class Asset(val url: String, val kind: String, val preview: String?, val label: String)

/** What looking at a shared link found. [problem] is set when the page could not be read at all. */
data class Page(val title: String, val assets: List<Asset>, val problem: Boolean = false)

private const val MOST = 60
private const val PAGE_BYTES = 4L * 1024 * 1024
private val MEDIA_ENDING = Regex("\\.(jpe?g|png|gif|webp|avif|mp4|webm|mov|m4v|mp3|m4a|ogg|opus|wav|flac)$", RegexOption.IGNORE_CASE)

private fun kindOf(path: String): String? = when (MEDIA_ENDING.find(path)?.groupValues?.get(1)?.lowercase()) {
    null -> null
    "mp4", "webm", "mov", "m4v" -> "video"
    "mp3", "m4a", "ogg", "opus", "wav", "flac" -> "audio"
    else -> "image"
}

/** The pictures, videos and sounds in a page's HTML, the ones the page presents itself with first. */
fun assetsIn(html: String, address: String): Page {
    val doc = Jsoup.parse(html, address)
    val found = LinkedHashMap<String, Asset>()

    fun add(raw: String, kind: String, preview: String? = null, label: String = "") {
        val url = raw.toHttpUrlOrNull() ?: return                        // data:, blob: and the like cannot be fetched by the server
        val path = url.encodedPath.lowercase()
        if (path.endsWith(".svg") || path.endsWith(".ico")) return
        val key = url.toString()
        if (key !in found && found.size < MOST) found[key] = Asset(key, kind, preview ?: key.takeIf { kind == "image" }, label.trim().take(120))
    }
    fun meta(name: String): List<Element> = doc.select("meta[property=$name], meta[name=$name]")

    val poster = meta("og:image").firstOrNull()?.absUrl("content")?.ifEmpty { null }
    for (tag in listOf("og:video:secure_url", "og:video:url", "og:video", "twitter:player:stream")) {
        for (m in meta(tag)) m.absUrl("content").let { if (it.isNotEmpty() && kindOf(it.substringBefore('?')) == "video") add(it, "video", poster) }
    }
    for (video in doc.select("video")) {
        val still = video.absUrl("poster").ifEmpty { null }
        (listOf(video) + video.select("source")).forEach { add(it.absUrl("src"), "video", still) }
    }
    for (audio in doc.select("audio")) (listOf(audio) + audio.select("source")).forEach { add(it.absUrl("src"), "audio") }
    for (tag in listOf("og:image:secure_url", "og:image", "twitter:image")) for (m in meta(tag)) add(m.absUrl("content"), "image")
    for (img in doc.select("img")) {
        // icons and tracking pixels say so with their size
        val width = img.attr("width").toIntOrNull()
        val height = img.attr("height").toIntOrNull()
        if ((width != null && width < 48) || (height != null && height < 48)) continue
        // pages that load pictures late keep the real address in a data attribute, and the largest one in srcset
        val best = largest(img, "srcset") ?: largest(img, "data-srcset")
        val source = best ?: listOf("data-src", "data-original", "data-lazy-src", "src").firstNotNullOfOrNull { img.absUrl(it).takeIf(String::isNotEmpty) }
        if (source != null) add(source, "image", label = img.attr("alt"))
    }
    for (link in doc.select("a[href]")) {
        val target = link.absUrl("href")
        kindOf(target.substringBefore('?'))?.let { add(target, it, label = link.text()) }
    }
    val title = meta("og:title").firstOrNull()?.attr("content").orEmpty().ifEmpty { doc.title() }
    return Page(title.trim().take(120), found.values.toList())
}

private fun largest(img: Element, attribute: String): String? {
    val set = img.attr(attribute)
    if (set.isBlank()) return null
    val best = set.split(Regex(",\\s+|,(?=https?:|/)")).mapNotNull { entry ->
        val parts = entry.trim().split(Regex("\\s+"))
        val size = parts.getOrNull(1)?.dropLast(1)?.toDoubleOrNull() ?: 1.0
        parts.firstOrNull()?.takeIf { it.isNotEmpty() && !it.startsWith("data:") }?.let { it to size }
    }.maxByOrNull { it.second } ?: return null
    return img.baseUri().toHttpUrlOrNull()?.resolve(best.first)?.toString()
}

/**
 * Fetch a shared link from the phone and see what is on it. A link to a file is that one file. Anything that goes wrong
 * is not an error: the link can still be saved as it is, and the server tries its own ways.
 */
fun lookAt(address: String, client: OkHttpClient = OkHttpClient()): Page {
    val wrapped = googleImage(address)
    if (wrapped != null) {                                               // Google Images: the picture, then the page it sits on
        val (picture, source) = wrapped
        val page = if (source != null) lookAt(source, client) else Page("", emptyList())
        val first = picture?.let { Asset(it, "image", it, "") }
        val assets = (listOfNotNull(first) + page.assets.filter { it.url != picture }).take(MOST)
        return page.copy(assets = assets, problem = page.problem && assets.isEmpty())
    }
    val limited = client.newBuilder().callTimeout(20, TimeUnit.SECONDS).build()
    return try {
        val request = Request.Builder().url(address)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android) DrolleryClipper")
            .header("Accept", "text/html,*/*;q=0.8").build()
        limited.newCall(request).execute().use { response ->
            val body = response.body
            if (!response.isSuccessful || body == null) return Page("", emptyList(), problem = true)
            val landed = googleImage(response.request.url.toString())     // short share links end up on an image result
            if (landed != null && landed.second != null && landed.second != address) return lookAt(response.request.url.toString(), client)
            val type = body.contentType()
            val main = type?.type?.lowercase()
            if (main == "image" || main == "video" || main == "audio") {
                val url = response.request.url.toString()
                return Page("", listOf(Asset(url, main, url.takeIf { main == "image" }, "")))
            }
            if (type?.subtype?.contains("html") != true) return Page("", emptyList())
            val source = body.source()
            source.request(PAGE_BYTES)                                   // the start of a huge page is enough
            val bytes = source.buffer.readByteArray(minOf(source.buffer.size, PAGE_BYTES))
            assetsIn(String(bytes, type.charset(Charsets.UTF_8) ?: Charsets.UTF_8), response.request.url.toString())
        }
    } catch (e: java.io.IOException) {
        Page("", emptyList(), problem = true)
    } catch (e: IllegalArgumentException) {
        Page("", emptyList(), problem = true)
    }
}

/**
 * A Google Images result link carries the picture (imgurl) and the page it was found on (imgrefurl); the result page
 * itself only shows thumbnails. Also unwraps google.com/url?q=... redirects. Null for any other address.
 */
fun googleImage(address: String): Pair<String?, String?>? {
    val url = address.toHttpUrlOrNull() ?: return null
    val host = url.host.removePrefix("www.")
    if (!(host == "google.com" || host.startsWith("google.") || host.contains(".google."))) return null
    fun web(name: String) = url.queryParameter(name)?.takeIf { it.toHttpUrlOrNull() != null }
    return when (url.encodedPath) {
        "/imgres" -> (web("imgurl") to web("imgrefurl")).takeIf { it.first != null || it.second != null }
        "/url" -> (web("q") ?: web("url"))?.let { null to it }
        else -> null
    }
}
