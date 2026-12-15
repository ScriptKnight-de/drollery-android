package de.scriptknight.drollery.core

import org.json.JSONArray
import org.json.JSONObject

data class Item(
    val id: Int,
    val kind: String,                    // image | gif | video | audio | album | movie
    val title: String,
    val description: String,
    val tags: List<String>,
    val aiTags: List<String>,
    val mime: String,
    val ext: String,
    val size: Long,
    val duration: Double?,
    val width: Int?,
    val height: Int?,
    val originalName: String,
    val sourceUrl: String,
    val transcript: String,
    /** Path of the file on the server; null for an album, which has tracks instead. */
    val url: String?,
    val thumbUrl: String?,
    val cardUrl: String?,
    /** The people on it. Only a single item's answer lists them; in the library lists this is empty. */
    val people: List<Person> = emptyList(),
) {
    val isPicture get() = kind == "image" || kind == "gif"
    val isPlayable get() = kind == "video" || kind == "movie" || kind == "audio"
}

/** One track of an album, or chapter of an audiobook. */
data class Track(val id: Int, val position: Int, val title: String, val duration: Double?, val url: String)

data class Album(val artist: String, val audiobook: Boolean, val tracks: List<Track>)

/**
 * One background job of the server. [status] is queued, running, done or failed; times are seconds since 1970.
 * [label] is the link being downloaded or the title of the item it works on.
 */
data class Job(
    val id: Int, val type: String, val itemId: Int?, val label: String, val status: String, val attempts: Int, val error: String,
    val created: Double, val started: Double?, val updated: Double, val cancellable: Boolean,
)

/** [canEdit] says whether this key may act on jobs; null on a server that can only run a failed job again. */
data class Jobs(val jobs: List<Job>, val canEdit: Boolean?)

/** A soundboard in the list: its name and how many sounds it holds. */
data class Board(val id: Int, val name: String, val count: Int)

/** A soundboard opened: its sounds in the order chosen for them. */
data class BoardSounds(val id: Int, val name: String, val sounds: List<Item>)

/** The answer to starting an AI step: what was queued, and whether it was refused because the item already has a job. */
data class Queued(val steps: List<String>, val busy: Boolean)

data class Me(val username: String, val version: String)
/** [picture] is the path of the person's small portrait on the server, if they have one. */
data class Person(val id: Int, val name: String, val picture: String? = null)

/** Everything the server knows about one person (the fields of the web form). */
data class PersonDetails(
    val id: Int, val name: String, val firstName: String, val surname: String, val birthday: String, val gender: String, val link: String, val picture: String?,
)

/** A public link to an item (or to one track of an album). [status] is active, permanent, expired or revoked. */
data class ShareLink(
    val id: Int, val trackTitle: String?, val url: String, val status: String, val expiresAt: Double?, val views: Int,
) {
    val open get() = status == "active" || status == "permanent"
}

/**
 * Where an item's card image comes from. [x], [y] and [s] are fractions: the square's top-left corner of the picture's
 * width and height, and its side of the picture's shorter edge; null while the card is automatic. [t] is the video second.
 */
data class CardState(
    val hasCard: Boolean, val kind: String, val duration: Double, val t: Double, val x: Double?, val y: Double?, val s: Double?,
    val custom: Boolean, val hasPicture: Boolean,
)

/** What a bulk action did: items changed, ids that were not there, and the token that takes a delete back. */
data class Bulk(val done: Int, val gone: Int, val undo: String?)

/** One online match for an album or movie: [ref] is what to send back to take it over. */
data class Candidate(val ref: String, val title: String, val by: String, val year: String, val note: String)
/** [described]: the server has taken the details that came with a new file, so they need not be sent again. */
data class Uploaded(val id: Int, val created: Boolean, val described: Boolean = false)

/** What someone typed to go with a clip. */
data class Details(
    val title: String = "",
    val description: String = "",
    val tags: List<String> = emptyList(),
    val people: List<Int> = emptyList(),
)

internal fun JSONArray?.strings(): List<String> = if (this == null) emptyList() else (0 until length()).map { getString(it) }

private fun JSONObject.text(name: String): String = if (isNull(name)) "" else optString(name)
private fun JSONObject.textOrNull(name: String): String? = text(name).ifEmpty { null }
private fun JSONObject.intOrNull(name: String): Int? = if (isNull(name)) null else optInt(name)

internal fun jobs(o: JSONObject): Jobs {
    val list = o.getJSONArray("jobs")
    return Jobs(
        (0 until list.length()).map {
            list.getJSONObject(it).let { j ->
                // an older server sends no label: of a download it can be told from the job itself
                val label = j.text("label").ifEmpty { runCatching { JSONObject(j.text("payload")).optString("url") }.getOrDefault("") }
                Job(
                    j.getInt("id"), j.getString("type"), j.intOrNull("item_id"), label, j.getString("status"), j.optInt("attempts"), j.text("error"),
                    j.optDouble("created_at", 0.0), if (j.isNull("started_at")) null else j.optDouble("started_at"), j.optDouble("updated_at", 0.0),
                    j.optBoolean("cancellable"),
                )
            }
        },
        if (o.has("can_edit")) o.getBoolean("can_edit") else null,
    )
}

internal fun album(o: JSONObject): Album {
    val list = o.getJSONArray("tracks")
    return Album(
        artist = o.text("artist"),
        audiobook = o.text("subtype") == "audiobook",
        tracks = (0 until list.length()).map {
            val t = list.getJSONObject(it)
            Track(t.getInt("id"), t.getInt("position"), t.text("title"), if (t.isNull("duration")) null else t.optDouble("duration"), t.getString("url"))
        },
    )
}

/**
 * The server gives a deleted item's number to the next new one, so "/thumb/25" can mean another picture tomorrow. With the
 * time of the last change in the address, a kept copy of a picture is only ever used for the very item it came from.
 */
private fun versioned(path: String?, o: JSONObject): String? {
    if (path == null) return null
    val stamp = (o.optDouble("updated_at", 0.0) * 1000).toLong()
    return if (stamp > 0) "$path${if ('?' in path) '&' else '?'}v=$stamp" else path
}

internal fun boardSounds(o: JSONObject): BoardSounds {
    val list = o.getJSONArray("sounds")
    return BoardSounds(o.getInt("id"), o.text("name"), (0 until list.length()).map { item(list.getJSONObject(it)) })
}

internal fun item(o: JSONObject) = Item(
    id = o.getInt("id"),
    kind = o.getString("kind"),
    title = o.text("title"),
    description = o.text("description"),
    tags = o.optJSONArray("tags").strings(),
    aiTags = o.optJSONArray("ai_tags").strings(),
    mime = o.text("mime"),
    ext = o.text("ext"),
    size = o.optLong("size"),
    duration = if (o.isNull("duration")) null else o.optDouble("duration"),
    width = o.intOrNull("width"),
    height = o.intOrNull("height"),
    originalName = o.text("original_name"),
    sourceUrl = o.text("source_url"),
    transcript = o.text("transcript"),
    url = versioned(o.textOrNull("url"), o),
    thumbUrl = versioned(o.textOrNull("thumb_url"), o),
    cardUrl = versioned(o.textOrNull("card_url"), o),
    people = o.optJSONArray("people")?.let { list -> (0 until list.length()).map { list.getJSONObject(it).let { p -> Person(p.getInt("id"), p.optString("name"), if (p.isNull("picture_url")) null else p.optString("picture_url").ifEmpty { null }) } } }.orEmpty(),
)

internal fun personDetails(o: JSONObject) = PersonDetails(
    o.getInt("id"), o.text("name"), o.text("first_name"), o.text("surname"), o.text("birthday"), o.text("gender"), o.text("link"), o.textOrNull("picture_url"),
)

internal fun shareLink(o: JSONObject) = ShareLink(
    o.getInt("id"), o.textOrNull("track_title"), o.getString("url"), o.optString("status"), if (o.isNull("expires_at")) null else o.optDouble("expires_at"), o.optInt("views"),
)

internal fun cardState(o: JSONObject) = CardState(
    o.optBoolean("has_card"), o.optString("kind"), o.optDouble("duration", 0.0), o.optDouble("t", 0.0),
    if (o.isNull("x")) null else o.optDouble("x"), if (o.isNull("y")) null else o.optDouble("y"), if (o.isNull("s")) null else o.optDouble("s"),
    o.optBoolean("custom"), o.optBoolean("has_picture", true),
)
