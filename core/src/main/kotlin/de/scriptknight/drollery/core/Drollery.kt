package de.scriptknight.drollery.core

import okhttp3.Call
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/** [status] is the HTTP status, or 0 when the server could not be reached. */
open class DrolleryException(val status: Int, message: String, cause: Throwable? = null) : IOException(message, cause)

/** The file arrived as item [id], but its title, tags or people did not. Sending it again would not add them: [Drollery.describe] does. */
class DetailsNotSaved(val id: Int, cause: DrolleryException) : DrolleryException(cause.status, cause.message.orEmpty(), cause)

/** Whether a server of this [version] can bring a deleted item back (from 0.29). Unknown versions are taken to be old. */
fun canUndoDelete(version: String): Boolean {
    val (major, minor) = (version.split(".").map { it.toIntOrNull() } + listOf(null, null))
    return major != null && minor != null && (major > 0 || minor >= 29)
}

/** Ends what a [Drollery.stoppable] connection is doing: the call under way, and every call after it. */
class Stop {
    private var call: Call? = null

    @Volatile
    var stopped = false
        private set

    @Synchronized
    fun stop() {
        stopped = true
        call?.cancel()
    }

    @Synchronized
    internal fun watch(next: Call) {
        call = next
        if (stopped) next.cancel()
    }
}

/** The part of Drollery's HTTP API the app uses (docs/api.md in the Drollery project). All calls block. */
class Drollery(val base: String, private val key: String, client: OkHttpClient = OkHttpClient(), private val stop: Stop? = null) {

    /** The same connection for one job that can be called off, without touching what else is loading or playing. */
    fun stoppable(stop: Stop) = Drollery(base, key, http, stop)

    /** For loading pictures and media too: adds the key, but only to requests that go to this server. */
    val http: OkHttpClient = client.newBuilder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.MINUTES)
        .followSslRedirects(false)
        .addInterceptor { chain ->
            val request = chain.request()
            val server = base.toHttpUrl()
            val ours = request.url.host == server.host && request.url.port == server.port && request.url.scheme == server.scheme
            chain.proceed(if (ours) request.newBuilder().header("Authorization", "Bearer $key").build() else request)
        }
        .build()

    /** A path the server gave ("/thumb/5") as a full address. */
    fun absolute(path: String): String = if (path.startsWith("http")) path else base + path

    fun itemPage(id: Int): String = "$base/items/$id"

    fun me(): Me = parsed(call(request("/api/v1/me").build())) { JSONObject(it).let { o -> Me(o.getString("username"), o.optString("version")) } }

    fun items(query: String = "", kind: String = "", offset: Int = 0, limit: Int = 60): List<Item> {
        val url = "$base/api/v1/items".toHttpUrl().newBuilder()
            .addQueryParameter("q", query).addQueryParameter("kind", kind)
            .addQueryParameter("offset", offset.toString()).addQueryParameter("limit", limit.toString()).build()
        return parsed(call(Request.Builder().url(url).build())) { text ->
            val list = JSONObject(text).getJSONArray("items")
            (0 until list.length()).map { item(list.getJSONObject(it)) }
        }
    }

    fun item(id: Int): Item = parsed(call(request("/api/v1/items/$id").build())) { item(JSONObject(it)) }

    /** The tracks of an album in playing order; null when the server is too old to list them (before Drollery 0.26). */
    fun album(id: Int): Album? = try {
        parsed(call(request("/api/v1/albums/$id/tracks").build())) { album(JSONObject(it)) }
    } catch (e: DrolleryException) {
        if (e.status == 404) null else throw e
    }

    /** The soundboards; null when the server is too old to have an API for them (before Drollery 0.28). */
    fun boards(): List<Board>? = try {
        parsed(call(request("/api/v1/boards").build())) { text ->
            val list = JSONObject(text).getJSONArray("boards")
            (0 until list.length()).map { list.getJSONObject(it).let { b -> Board(b.getInt("id"), b.getString("name"), b.getInt("sounds")) } }
        }
    } catch (e: DrolleryException) {
        if (e.status == 404) null else throw e
    }

    fun board(id: Int): BoardSounds = parsed(call(request("/api/v1/boards/$id").build())) { boardSounds(JSONObject(it)) }

    fun createBoard(name: String): BoardSounds =
        parsed(call(request("/api/v1/boards").post(JSONObject().put("name", name).json()).build())) { boardSounds(JSONObject(it)) }

    /**
     * Rename a soundboard, and/or say exactly which sounds are on it, in order. With [expected] (what the board held when
     * the change was made) a newer server changes nothing and answers 409 if it holds something else by now.
     */
    fun changeBoard(id: Int, name: String? = null, sounds: List<Int>? = null, expected: List<Int>? = null): BoardSounds {
        val body = JSONObject()
        name?.let { body.put("name", it) }
        sounds?.let { body.put("sounds", JSONArray(it)) }
        expected?.let { body.put("expected", JSONArray(it)) }
        return parsed(call(request("/api/v1/boards/$id").patch(body.json()).build())) { boardSounds(JSONObject(it)) }
    }

    /** Put a sound at the end of a soundboard without undoing what somebody else changes on it at the same moment. */
    fun addToBoard(id: Int, item: Int): BoardSounds {
        var tries = 0
        while (true) {
            val board = board(id)
            val on = board.sounds.map { it.id }
            if (item in on) return board
            try {
                return changeBoard(id, sounds = on + item, expected = on)
            } catch (e: DrolleryException) {
                if (e.status != 409 || ++tries == 3) throw e         // changed in between: look again
            }
        }
    }

    fun deleteBoard(id: Int) {
        call(request("/api/v1/boards/$id").delete().build())
    }

    fun update(id: Int, title: String? = null, description: String? = null, tags: List<String>? = null, people: List<Int>? = null): Item {
        val body = JSONObject()
        title?.let { body.put("title", it) }
        description?.let { body.put("description", it) }
        tags?.let { body.put("tags", JSONArray(it)) }
        people?.let { body.put("people", JSONArray(it)) }
        return parsed(call(request("/api/v1/items/$id").patch(body.json()).build())) { item(JSONObject(it)) }
    }

    fun delete(id: Int) {
        call(request("/api/v1/items/$id").delete().build())
    }

    /** Let the server download what is behind [address]. Returns the job's id. */
    fun addLink(address: String, details: Details = Details(), foundOn: String = ""): Int {
        val body = JSONObject().put("url", address)
        if (foundOn.isNotEmpty()) body.put("referer", foundOn)      // some sites only hand a file out to their own pages
        if (details.title.isNotBlank()) body.put("title", details.title.trim())
        if (details.description.isNotBlank()) body.put("description", details.description.trim())
        if (details.tags.isNotEmpty()) body.put("tags", JSONArray(details.tags))
        if (details.people.isNotEmpty()) body.put("people", JSONArray(details.people))
        return parsed(call(request("/api/v1/ingest").post(body.json()).build())) { JSONObject(it).getInt("job_id") }
    }

    /**
     * Upload one file with its details. A file the library already has is not stored twice: it keeps its title and
     * description and gains the tags.
     *
     * The details travel with the file, so that they are not lost when the answer is. A server that does not take them that
     * way (it does not say "described") gets them in a second call.
     */
    fun upload(name: String, content: RequestBody, details: Details = Details()): Uploaded {
        val form = MultipartBody.Builder().setType(MultipartBody.FORM).addFormDataPart("file", name, content)
        fun add(field: String, value: String) {
            if (value.isNotEmpty()) form.addFormDataPart(field, value)
        }
        add("title", details.title.trim())
        add("description", details.description.trim())
        add("tags", details.tags.joinToString(" "))
        add("people", details.people.joinToString(","))
        val done = parsed(call(request("/api/v1/items").post(form.build()).build()), ::uploaded)
        if (done.created) {
            if (details != Details() && !done.described) {
                try {
                    describe(done.id, details)
                } catch (e: DrolleryException) {
                    throw DetailsNotSaved(done.id, e)
                }
            }
        } else if (details.tags.isNotEmpty()) {
            update(done.id, tags = (item(done.id).tags + details.tags).distinct())
        }
        return done
    }

    /** Give an item what was typed for it; an empty field is left as it is. */
    fun describe(id: Int, details: Details) {
        update(
            id,
            title = details.title.trim().ifEmpty { null },
            description = details.description.trim().ifEmpty { null },
            tags = details.tags.ifEmpty { null },
            people = details.people.ifEmpty { null },
        )
    }

    private fun uploaded(answer: String): Uploaded =
        JSONObject(answer).let { Uploaded(it.getInt("id"), it.optBoolean("created"), it.optBoolean("described")) }

    /** Delete one item. Returns what [undo] takes to bring it back, or null on a server that cannot (before 0.29). */
    fun deleteUndoably(id: Int): String? = try {
        bulk(listOf(id), "delete").undo
    } catch (e: DrolleryException) {
        if (e.status != 404 && e.status != 405) throw e
        delete(id)
        null
    }

    /** The newest background jobs, as the Jobs page of the web app lists them. */
    fun jobs(limit: Int = 100): Jobs = parsed(call(request("/api/v1/jobs?limit=$limit").build())) { jobs(JSONObject(it)) }

    /** Run one failed job again. */
    fun retryJob(id: Int) {
        call(request("/api/v1/jobs/$id/retry").post(nothing()).build())
    }

    /** Stop a queued job, or a running one that can be stopped: it ends up as failed. */
    fun cancelJob(id: Int) {
        call(request("/api/v1/jobs/$id/cancel").post(nothing()).build())
    }

    /** Take one failed job off the list. No item is touched. */
    fun deleteJob(id: Int) {
        call(request("/api/v1/jobs/$id").delete().build())
    }

    fun retryFailedJobs() {
        call(request("/api/v1/jobs/retry-failed").post(nothing()).build())
    }

    fun deleteFailedJobs() {
        call(request("/api/v1/jobs/delete-failed").post(nothing()).build())
    }

    private fun nothing() = "{}".toRequestBody("application/json".toMediaType())

    fun tags(query: String = "", limit: Int = 12): List<String> {
        val url = "$base/api/v1/tags".toHttpUrl().newBuilder().addQueryParameter("q", query).addQueryParameter("limit", limit.toString()).build()
        return parsed(call(Request.Builder().url(url).build())) { text ->
            val list = JSONArray(text)
            (0 until list.length()).map { list.getJSONObject(it).getString("tag") }
        }
    }

    fun people(query: String = "", limit: Int = 12): List<Person> {
        val url = "$base/api/v1/people".toHttpUrl().newBuilder().addQueryParameter("q", query).addQueryParameter("limit", limit.toString()).build()
        return parsed(call(Request.Builder().url(url).build())) { text ->
            val list = JSONArray(text)
            (0 until list.length()).map { list.getJSONObject(it).let { p -> Person(p.getInt("id"), p.getString("name"), p.optString("picture_url", "").ifEmpty { null }.takeIf { !p.isNull("picture_url") }) } }
        }
    }

    /**
     * One action for many items: tag_add, tag_remove, person_add, person_remove, ai or delete. [step] is "transcribe" or
     * "describe" for ai. A delete can be taken back with [undo] for a minute.
     */
    fun bulk(ids: List<Int>, action: String, tags: List<String> = emptyList(), people: List<Int> = emptyList(), step: String = ""): Bulk {
        val body = JSONObject().put("ids", JSONArray(ids)).put("action", action)
        if (tags.isNotEmpty()) body.put("tags", JSONArray(tags))
        if (people.isNotEmpty()) body.put("people", JSONArray(people))
        if (step.isNotEmpty()) body.put("step", step)
        return parsed(newer(request("/api/v1/items/bulk").post(body.json()).build())) {
            JSONObject(it).let { o -> Bulk(o.getInt("done"), o.getInt("gone"), if (o.isNull("undo")) null else o.optString("undo")) }
        }
    }

    fun undo(token: String): Int = parsed(newer(request("/api/v1/undo/$token").post("{}".toRequestBody("application/json".toMediaType())).build())) {
        JSONObject(it).getInt("restored")
    }

    /** Make a person. [birthday] is YYYY-MM-DD, [gender] female, male, nonbinary or other; [pictureUrl] is fetched by the server. */
    fun createPerson(
        name: String, firstName: String = "", surname: String = "", birthday: String = "", gender: String = "", link: String = "", pictureUrl: String = "",
    ): Person {
        val body = JSONObject().put("name", name.trim()).put("first_name", firstName.trim()).put("surname", surname.trim())
        if (birthday.isNotBlank()) body.put("birthday", birthday.trim())
        if (gender.isNotBlank()) body.put("gender", gender)
        if (link.isNotBlank()) body.put("link", link.trim())
        if (pictureUrl.isNotBlank()) body.put("picture_url", pictureUrl.trim())
        return parsed(newer(request("/api/v1/people").post(body.json()).build())) { JSONObject(it).let { p -> Person(p.getInt("id"), p.getString("name"), if (p.isNull("picture_url")) null else p.optString("picture_url").ifEmpty { null }) } }
    }

    fun person(id: Int): PersonDetails = parsed(newer(request("/api/v1/people/$id").build())) { personDetails(JSONObject(it)) }

    /** Change a person: every field is sent, so a cleared one is cleared. [removePicture] drops the picture, [pictureUrl] fetches a new one (needs Drollery 0.29.2). */
    fun editPerson(
        id: Int, name: String, firstName: String, surname: String, birthday: String, gender: String, link: String,
        pictureUrl: String = "", removePicture: Boolean = false,
    ): PersonDetails {
        val body = JSONObject().put("name", name.trim()).put("first_name", firstName.trim()).put("surname", surname.trim())
            .put("birthday", birthday.trim()).put("gender", gender).put("link", link.trim())
        if (pictureUrl.isNotBlank()) body.put("picture_url", pictureUrl.trim())
        if (removePicture) body.put("remove_picture", true)
        return parsed(newer(request("/api/v1/people/$id").patch(body.json()).build())) { personDetails(JSONObject(it)) }
    }

    /** Give a person a picture from a file (needs Drollery 0.29.1). */
    fun setPersonPicture(id: Int, name: String, content: RequestBody) {
        val form = MultipartBody.Builder().setType(MultipartBody.FORM).addFormDataPart("file", name, content).build()
        call(request("/api/v1/people/$id/picture").post(form).build())
    }

    /** Start an AI step by hand ("transcribe", "describe"). Nothing is queued while a job of the item is waiting or running. */
    fun process(id: Int, step: String): Queued =
        parsed(newer(request("/api/v1/items/$id/process").post(JSONObject().put("step", step).json()).build())) {
            JSONObject(it).let { o -> Queued(o.getJSONArray("queued").strings(), o.optBoolean("busy")) }
        }

    /** Has this track of an album been transcribed already? */
    fun transcribed(id: Int, track: Int): Boolean =
        parsed(call(request("/albums/$id/track/$track/transcript").build())) { JSONObject(it).getBoolean("done") }

    /** Online matches for an album or movie; [q] empty searches for its own title. */
    fun candidates(id: Int, q: String = ""): List<Candidate> {
        val url = "$base/api/v1/items/$id/lookup".toHttpUrl().newBuilder().addQueryParameter("q", q).build()
        return parsed(newer(Request.Builder().url(url).build())) { text ->
            val list = JSONObject(text).getJSONArray("candidates")
            (0 until list.length()).map {
                list.getJSONObject(it).let { c -> Candidate(c.getString("ref"), c.optString("title"), c.optString("by"), c.optString("year"), c.optString("note")) }
            }
        }
    }

    /** Take over what [take] names (title, details, cover, artist, tracks, plot, poster) from a match. Returns what changed. */
    fun takeOver(id: Int, ref: String, take: List<String>): List<String> =
        parsed(newer(request("/api/v1/items/$id/lookup").post(JSONObject().put("ref", ref).put("take", JSONArray(take)).json()).build())) {
            JSONObject(it).getJSONArray("changed").strings()
        }

    /** A public link to one item; [seconds] null means it works until it is revoked. */
    fun share(id: Int, seconds: Int?, track: Int? = null): String {
        val body = JSONObject().put("expires_in", seconds ?: JSONObject.NULL)
        track?.let { body.put("track_id", it) }                  // one track of an album
        return parsed(call(request("/api/v1/items/$id/shares").post(body.json()).build())) { JSONObject(it).getString("url") }
    }

    /** The still the card image is cut from: a picture as it is, a video's frame at [t] seconds. Needs Drollery 0.30. */
    fun frameUrl(id: Int, t: Double): String = "$base/api/v1/items/$id/frame?t=$t"

    fun card(id: Int): CardState = parsed(newer(request("/api/v1/items/$id/card").build())) { cardState(JSONObject(it)) }

    /** Cut the square at ([x], [y]) with side [s] from the still at [t] and make it the card image. */
    fun setCard(id: Int, t: Double, x: Double, y: Double, s: Double): CardState =
        parsed(newer(request("/api/v1/items/$id/card").put(JSONObject().put("t", t).put("x", x).put("y", y).put("s", s).json()).build())) { cardState(JSONObject(it)) }

    /** Use a picture file as the card image (an album's cover). */
    fun cardPicture(id: Int, name: String, content: RequestBody): CardState {
        val form = MultipartBody.Builder().setType(MultipartBody.FORM).addFormDataPart("file", name, content).build()
        return parsed(newer(request("/api/v1/items/$id/card/picture").post(form).build())) { cardState(JSONObject(it)) }
    }

    /** Back to the automatic card image. */
    fun resetCard(id: Int): CardState = parsed(newer(request("/api/v1/items/$id/card").delete().build())) { cardState(JSONObject(it)) }

    /** Make one album (or audiobook) of several audio files, with an optional cover. Needs Drollery 0.30. */
    fun createAlbum(
        files: List<Pair<String, RequestBody>>, cover: Pair<String, RequestBody>? = null, title: String = "", artist: String = "",
        subtype: String = "album", description: String = "", tags: List<String> = emptyList(), people: List<Int> = emptyList(),
    ): Uploaded {
        val form = MultipartBody.Builder().setType(MultipartBody.FORM)
        files.forEach { (name, body) -> form.addFormDataPart("files", name, body) }
        cover?.let { (name, body) -> form.addFormDataPart("cover", name, body) }
        form.addFormDataPart("title", title.trim()).addFormDataPart("artist", artist.trim()).addFormDataPart("subtype", subtype)
            .addFormDataPart("description", description.trim()).addFormDataPart("tags", tags.joinToString(" "))
        if (people.isNotEmpty()) form.addFormDataPart("people", people.joinToString(","))
        return parsed(newer(request("/api/v1/albums").post(form.build()).build()), ::uploaded)
    }

    /** Add one video file as a movie (subtype movie, parody or synchro). */
    fun createMovie(
        name: String, content: RequestBody, title: String = "", originalTitle: String = "", subtype: String = "movie",
        description: String = "", tags: List<String> = emptyList(), people: List<Int> = emptyList(),
    ): Uploaded {
        val form = MultipartBody.Builder().setType(MultipartBody.FORM).addFormDataPart("file", name, content)
            .addFormDataPart("title", title.trim()).addFormDataPart("original_title", originalTitle.trim()).addFormDataPart("subtype", subtype)
            .addFormDataPart("description", description.trim()).addFormDataPart("tags", tags.joinToString(" "))
        if (people.isNotEmpty()) form.addFormDataPart("people", people.joinToString(","))
        return parsed(newer(request("/api/v1/movies").post(form.build()).build()), ::uploaded)
    }

    /**
     * Cut a clip or sound down to [start]..[end] seconds as a new item with the same title, tags and people; with [replace] the
     * original is deleted when the cut is made. Runs in the background; returns the job's id. Needs Drollery 0.30.
     */
    fun trim(id: Int, start: Double, end: Double, replace: Boolean = false): Int {
        val body = JSONObject().put("start", start).put("end", end).put("replace", replace)
        return parsed(newer(request("/api/v1/items/$id/trim").post(body.json()).build())) { JSONObject(it).getInt("job_id") }
    }

    /** The links made for an item, newest first (those that still work and those that no longer do). */
    fun shares(id: Int): List<ShareLink> = parsed(call(request("/api/v1/items/$id/shares").build())) { text ->
        val list = JSONObject(text).getJSONArray("shares")
        (0 until list.length()).map { shareLink(list.getJSONObject(it)) }
    }

    /** Take a link away: it stops working at once. */
    fun revoke(shareId: Int) {
        call(request("/api/v1/shares/$shareId").delete().build())
    }

    /**
     * Fetch a file of the server into [folder] under the name the server gives it (an album track's own file name), or
     * [fallback]. Returns the file and its type.
     */
    fun downloadNamed(path: String, folder: File, fallback: String): Pair<File, String> =
        execute(Request.Builder().url(absolute(path)).build()) { response ->
            val body = response.body ?: throw DrolleryException(response.code, "empty answer")
            val given = Regex("filename\\*?=(?:UTF-8'')?\"?([^\";]+)").find(response.header("Content-Disposition").orEmpty())?.groupValues?.get(1)
            val name = java.net.URLDecoder.decode(given ?: fallback, "UTF-8").replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]+"), " ").trim().take(120).ifEmpty { fallback }
            val target = File(folder, name)
            target.outputStream().use { out -> body.byteStream().copyTo(out) }
            target to (response.header("Content-Type")?.substringBefore(';')?.trim() ?: "audio/mpeg")
        }

    /** Fetch a file of the server into [target]. */
    fun download(path: String, target: File) {
        execute(Request.Builder().url(absolute(path)).build()) { response ->
            val body = response.body ?: throw DrolleryException(response.code, "empty answer")
            target.outputStream().use { out -> body.byteStream().copyTo(out) }
        }
    }

    private fun request(path: String) = Request.Builder().url(base + path)
    private fun JSONObject.json() = toString().toRequestBody("application/json".toMediaType())

    /** An answer that is not what Drollery sends (a login page of a proxy, another website) is an error like any other. */
    private fun <T> parsed(text: String, read: (String) -> T): T = try {
        read(text)
    } catch (e: org.json.JSONException) {
        throw DrolleryException(-1, "this does not look like a Drollery server", e)
    }

    /** A call that older servers do not have answers 405 (its path exists for other methods): say what is missing. */
    private fun newer(request: Request): String = try {
        call(request)
    } catch (e: DrolleryException) {
        if (e.status == 405) throw DrolleryException(405, "This needs a newer Drollery server (0.30.0 or later)", e) else throw e
    }

    private fun call(request: Request): String = execute(request) { it.body?.string().orEmpty() }

    private fun <T> execute(request: Request, read: (okhttp3.Response) -> T): T {
        try {
            http.newCall(request).also { stop?.watch(it) }.execute().use { response ->
                if (!response.isSuccessful) {
                    val detail = runCatching { JSONObject(response.body?.string().orEmpty()).optString("detail") }.getOrDefault("")
                    throw DrolleryException(response.code, detail.ifEmpty { "HTTP ${response.code}" })
                }
                return read(response)
            }
        } catch (e: DrolleryException) {
            throw e
        } catch (e: IOException) {
            throw DrolleryException(0, e.message ?: "unreachable", e)
        }
    }
}
