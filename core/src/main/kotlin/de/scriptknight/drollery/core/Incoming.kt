package de.scriptknight.drollery.core

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** What a piece of shared or pasted text means. */
sealed interface Incoming {
    /** An address: Drollery downloads what is behind it. [title] is what came along with it, if anything. */
    data class Link(val url: String, val title: String = "") : Incoming
    /** Plain text: saved as a card picture with the text as its description. */
    data class Text(val text: String) : Incoming
    data object Nothing : Incoming
}

private val URL_IN_TEXT = Regex("https?://[^\\s<>\"]+", RegexOption.IGNORE_CASE)

/**
 * Apps share a link in many shapes: the address alone, "Look at this! https://…", or a headline on one line and the
 * address on the next. A short text with one address is a link; a long passage that mentions one is a quote.
 */
fun readShared(text: String?, subject: String? = null): Incoming {
    val body = text?.trim().orEmpty()
    if (body.isEmpty()) return Incoming.Nothing
    val found = URL_IN_TEXT.findAll(body).map { it.value.trimEnd('.', ',', ';', ':', '!', '?', ')', ']', '"', '\'') }.toList()
    val around = URL_IN_TEXT.replace(body, " ").replace(Regex("\\s+"), " ").trim()
    val url = found.singleOrNull()?.takeIf { it.toHttpUrlOrNull() != null }
    if (url != null && around.length <= 200) {
        val title = subject?.trim().orEmpty().ifEmpty { around }.trimEnd(':', '-', ' ').take(120)
        return Incoming.Link(youtubeVideo(url) ?: socialPost(url) ?: url, title)
    }
    return Incoming.Text(body.take(5000))
}

/** The plain address of a YouTube video, without playlist, start time and tracking; null for anything else. */
fun youtubeVideo(address: String): String? {
    val url = address.toHttpUrlOrNull() ?: return null
    val host = url.host.removePrefix("www.").removePrefix("m.").removePrefix("music.")
    val path = url.pathSegments.filter { it.isNotEmpty() }
    val id = when {
        host == "youtu.be" -> path.firstOrNull()
        host != "youtube.com" -> null
        path.firstOrNull() == "watch" -> url.queryParameter("v")
        path.firstOrNull() in listOf("shorts", "live", "embed") -> path.getOrNull(1)
        else -> null
    }
    return id?.takeIf { Regex("[\\w-]{11}").matches(it) }?.let { "https://www.youtube.com/watch?v=$it" }
}

/**
 * A post on a site whose page does not show its video to a phone (the page is built by scripts, so only a preview picture is
 * in it): the address of the post, without tracking, or null for anything else. Drollery's server downloads these itself.
 */
fun socialPost(address: String): String? {
    val url = address.toHttpUrlOrNull() ?: return null
    val host = url.host.removePrefix("www.").removePrefix("mobile.").removePrefix("m.")
    val path = url.pathSegments.filter { it.isNotEmpty() }
    return when {
        (host == "x.com" || host == "twitter.com") && "status" in path && path.size >= 3 ->
            "https://$host/" + path.take(path.indexOf("status") + 2).joinToString("/")          // no ?s=20&t=... and no /photo/1
        host == "fxtwitter.com" || host == "vxtwitter.com" -> null
        host == "tiktok.com" || host.endsWith(".tiktok.com") || host == "vm.tiktok.com" -> url.newBuilder().query(null).fragment(null).build().toString()
        host == "instagram.com" && path.firstOrNull() in listOf("p", "reel", "reels", "tv") -> url.newBuilder().query(null).fragment(null).build().toString()
        host == "vimeo.com" && path.firstOrNull()?.all { it.isDigit() } == true -> url.newBuilder().query(null).fragment(null).build().toString()
        host == "reddit.com" && "comments" in path -> url.newBuilder().query(null).fragment(null).build().toString()
        else -> null
    }
}

/** Whether Drollery's server is the one that finds the video behind this address, so the phone need not look into the page. */
fun serverFindsMedia(address: String): Boolean = youtubeVideo(address) != null || socialPost(address) != null

/** Whether [address] is an ordinary http or https page, safe to hand to a browser. Returns it tidied, else null. */
fun webPage(address: String): String? = address.trim().toHttpUrlOrNull()?.toString()

/** Tags the way Drollery writes them: no #, lower case, no repeats. Spaces, commas and line breaks separate them. */
fun parseTags(text: String): List<String> =
    text.split(Regex("[\\s,;]+")).map { it.trimStart('#').lowercase().take(60) }.filter { it.isNotEmpty() }.distinct().take(50)
