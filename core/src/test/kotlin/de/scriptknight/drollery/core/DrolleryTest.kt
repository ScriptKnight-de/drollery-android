package de.scriptknight.drollery.core

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONObject
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class DrolleryTest {
    private val server = MockWebServer().apply { start() }
    private val api = Drollery(server.url("/").toString().trimEnd('/'), "drl_secret")

    @AfterTest fun stop() = server.shutdown()

    private fun answer(body: String, code: Int = 200) = server.enqueue(MockResponse().setResponseCode(code).setBody(body))

    private val itemJson = """{"id":5,"kind":"album","title":"Toots","description":"","tags":["a"],"ai_tags":[],"mime":"x","ext":"",
        "size":10,"duration":null,"width":null,"height":null,"original_name":"","source_url":"","transcript":"",
        "url":null,"thumb_url":"/thumb/5","card_url":"/thumb/5"}"""

    @Test fun `items are read, with the key on the request`() {
        answer("""{"items":[$itemJson]}""")
        val item = api.items("cat dog", "album").single()
        assertEquals("Toots", item.title)
        assertNull(item.url)
        assertNull(item.duration)
        val sent = server.takeRequest()
        assertEquals("Bearer drl_secret", sent.getHeader("Authorization"))
        assertEquals("cat dog", sent.requestUrl!!.queryParameter("q"))
    }

    @Test fun `the key is not given to other servers`() {
        val other = MockWebServer().apply { start(); enqueue(MockResponse().setBody("x")) }
        api.http.newCall(Request.Builder().url(other.url("/picture.jpg")).build()).execute().close()
        assertNull(other.takeRequest().getHeader("Authorization"))
        other.shutdown()
    }

    @Test fun `jobs are read and acted on`() {
        answer("""{"can_edit":true,"jobs":[{"id":3,"type":"fetch","item_id":null,"payload":"{}","status":"running","attempts":1,"error":"",
            "created_at":10.0,"started_at":11.0,"updated_at":12.0,"label":"https://example.org/v","cancellable":true}]}""")
        val list = api.jobs()
        assertEquals(true, list.canEdit)
        assertEquals(Job(3, "fetch", null, "https://example.org/v", "running", 1, "", 10.0, 11.0, 12.0, true), list.jobs.single())
        assertEquals("/api/v1/jobs?limit=100", server.takeRequest().path)
        for ((call, expected) in listOf<Pair<() -> Unit, String>>(
            { api.retryJob(3) } to "POST /api/v1/jobs/3/retry", { api.cancelJob(3) } to "POST /api/v1/jobs/3/cancel",
            { api.deleteJob(3) } to "DELETE /api/v1/jobs/3", { api.retryFailedJobs() } to "POST /api/v1/jobs/retry-failed",
            { api.deleteFailedJobs() } to "POST /api/v1/jobs/delete-failed",
        )) {
            answer("", 204)
            call()
            val sent = server.takeRequest()
            assertEquals(expected, "${sent.method} ${sent.path}")
        }
    }

    @Test fun `an older server's jobs say less`() {
        answer("""{"jobs":[{"id":2,"type":"fetch","item_id":null,"payload":"{\"url\":\"https://example.org/a\"}","status":"failed",
            "attempts":3,"error":"Cancelled","created_at":1.0,"updated_at":2.0}]}""")
        val list = api.jobs()
        assertNull(list.canEdit)
        assertEquals("https://example.org/a", list.jobs.single().label)
        assertNull(list.jobs.single().started)
    }

    @Test fun `several items are changed in one call, and a delete can be undone`() {
        answer("""{"done":2,"gone":1,"undo":null}""")
        val r = api.bulk(listOf(1, 2, 3), "tag_add", tags = listOf("cats"))
        assertEquals(Bulk(2, 1, null), r)
        val sent = server.takeRequest()
        assertEquals("/api/v1/items/bulk", sent.path)
        val body = JSONObject(sent.body.readUtf8())
        assertEquals(setOf("ids", "action", "tags"), body.keySet())
        answer("""{"done":1,"gone":0,"undo":"tok123"}""")
        assertEquals("tok123", api.bulk(listOf(1), "delete").undo)
        server.takeRequest()
        answer("""{"restored":1}""")
        assertEquals(1, api.undo("tok123"))
        assertEquals("/api/v1/undo/tok123", server.takeRequest().path)
    }

    @Test fun `people, tasks and the online search`() {
        answer("""{"id":7,"name":"Ada"}""", 201)
        assertEquals(Person(7, "Ada"), api.createPerson(" Ada "))
        assertEquals("Ada", JSONObject(server.takeRequest().body.readUtf8()).getString("name"))
        answer("""{"queued":["describe"],"busy":false}""", 202)
        assertEquals(listOf("describe"), api.process(5, "describe").steps)
        server.takeRequest()
        answer("""{"kind":"album","candidates":[{"ref":"abc","title":"Toots","by":"Band","year":"1999","note":"deluxe"}]}""")
        assertEquals(Candidate("abc", "Toots", "Band", "1999", "deluxe"), api.candidates(5).single())
        server.takeRequest()
        answer("""{"changed":["details"]}""")
        assertEquals(listOf("details"), api.takeOver(5, "abc", listOf("details")))
    }

    @Test fun `a person is sent with every field and then gets a picture`() {
        answer("""{"id":7,"name":"Grace"}""", 201)
        api.createPerson("Grace", "Grace", "Hopper", "1906-12-09", "female", "https://example.org/g", "https://example.org/g.jpg")
        val body = JSONObject(server.takeRequest().body.readUtf8())
        assertEquals(setOf("name", "first_name", "surname", "birthday", "gender", "link", "picture_url"), body.keySet())
        answer("""{"id":7,"picture_url":"/people/7/picture"}""")
        api.setPersonPicture(7, "g.png", "x".toRequestBody("image/png".toMediaType()))
        val sent = server.takeRequest()
        assertEquals("/api/v1/people/7/picture", sent.path)
        assert(sent.getHeader("Content-Type")!!.startsWith("multipart/form-data"))
    }

    @Test fun `a person is read and changed`() {
        answer("""{"id":7,"name":"Grace","first_name":"G","surname":"Hopper","birthday":"1906-12-09","gender":"female","link":"","picture_url":"/people/7/picture?v=1"}""")
        val p = api.person(7)
        assertEquals("Hopper", p.surname)
        assertEquals("/people/7/picture?v=1", p.picture)
        server.takeRequest()
        answer("""{"id":7,"name":"Grace","first_name":"G","surname":"H","birthday":"","gender":"","link":"","picture_url":null}""")
        assertNull(api.editPerson(7, "Grace", "G", "H", "", "", "", removePicture = true).picture)
        val sent = server.takeRequest()
        assertEquals("PATCH", sent.method)
        assertEquals(true, JSONObject(sent.body.readUtf8()).getBoolean("remove_picture"))
    }

    @Test fun `one track of an album is shared by link or as a file`() {
        answer("""{"url":"https://x.example/s/abc"}""", 201)
        assertEquals("https://x.example/s/abc", api.share(5, 3600, track = 12))
        assertEquals(12, JSONObject(server.takeRequest().body.readUtf8()).getInt("track_id"))
        server.enqueue(MockResponse().setHeader("Content-Disposition", "inline; filename=\"01 Intro.mp3\"").setHeader("Content-Type", "audio/mpeg").setBody("abc"))
        val folder = java.nio.file.Files.createTempDirectory("tracks").toFile()
        val (file, type) = api.downloadNamed("/albums/5/track/12", folder, "fallback.mp3")
        assertEquals("01 Intro.mp3", file.name)
        assertEquals("audio/mpeg", type)
        assertEquals("abc", file.readText())
        folder.deleteRecursively()
    }

    @Test fun `open links are listed and can be revoked`() {
        answer("""{"shares":[{"id":4,"track_id":12,"track_title":"Intro","url":"https://x/s/a","status":"active","expires_at":1.8e9,"views":3},
            {"id":5,"track_id":null,"track_title":null,"url":"https://x/s/b","status":"revoked","expires_at":null,"views":0}]}""")
        val links = api.shares(5)
        assertEquals(listOf(true, false), links.map { it.open })
        assertEquals("Intro", links[0].trackTitle)
        assertNull(links[1].trackTitle)
        server.takeRequest()
        answer("", 204)
        api.revoke(4)
        val sent = server.takeRequest()
        assertEquals("DELETE", sent.method)
        assertEquals("/api/v1/shares/4", sent.path)
    }

    @Test fun `a card image is read, cut, replaced by a picture and reset`() {
        val state = """{"has_card":true,"kind":"video","duration":12.5,"t":3.0,"x":0.1,"y":0.2,"s":0.5,"custom":false,"has_picture":true}"""
        answer(state)
        val card = api.card(5)
        assertEquals(CardState(true, "video", 12.5, 3.0, 0.1, 0.2, 0.5, false, true), card)
        server.takeRequest()
        answer(state)
        api.setCard(5, 3.0, 0.1, 0.2, 0.5)
        val sent = server.takeRequest()
        assertEquals("PUT", sent.method)
        assertEquals(setOf("t", "x", "y", "s"), JSONObject(sent.body.readUtf8()).keySet())
        answer("""{"has_card":false,"kind":"video","duration":0,"t":0,"x":null,"y":null,"s":null,"custom":false}""")
        assertNull(api.resetCard(5).x)
        assertEquals("DELETE", server.takeRequest().method)
        assert(api.frameUrl(5, 2.5).endsWith("/api/v1/items/5/frame?t=2.5"))
    }

    @Test fun `an album and a movie are made from files`() {
        answer("""{"id":8,"created":true}""", 201)
        val file = "x".toRequestBody("audio/mpeg".toMediaType())
        assertEquals(Uploaded(8, true), api.createAlbum(listOf("a.mp3" to file, "b.mp3" to file), title = "Hits", artist = "Band", subtype = "audiobook", tags = listOf("old")))
        val sent = server.takeRequest()
        assertEquals("/api/v1/albums", sent.path)
        val text = sent.body.readUtf8()
        assertEquals(2, Regex("name=\"files\"").findAll(text).count())
        assert("audiobook" in text && "Band" in text)
        answer("""{"id":9,"created":true}""", 201)
        assertEquals(9, api.createMovie("m.mp4", "x".toRequestBody("video/mp4".toMediaType()), title = "Quest", originalTitle = "Q", subtype = "parody").id)
        assertEquals("/api/v1/movies", server.takeRequest().path)
    }

    @Test fun `a cut is queued with its start, end and whether it replaces the original`() {
        answer("""{"job_id":31}""", 202)
        assertEquals(31, api.trim(5, 2.0, 7.5, replace = true))
        val sent = server.takeRequest()
        assertEquals("/api/v1/items/5/trim", sent.path)
        val body = JSONObject(sent.body.readUtf8())
        assertEquals(2.0, body.getDouble("start"))
        assertEquals(7.5, body.getDouble("end"))
        assertEquals(true, body.getBoolean("replace"))
    }

    @Test fun `an old server is told apart from other errors, and a single item lists its people`() {
        answer("""{"detail":"Method Not Allowed"}""", 405)
        val e = assertFailsWith<DrolleryException> { api.bulk(listOf(1), "delete") }
        assertEquals(405, e.status)
        assert("newer" in e.message!!)
        answer("""{"id":5,"kind":"image","title":"x","people":[{"id":3,"name":"Ada","picture_url":"/people/3/picture?v=1"},{"id":4,"name":"Bo","picture_url":null}],"updated_at":1.0}""")
        assertEquals(listOf(Person(3, "Ada", "/people/3/picture?v=1"), Person(4, "Bo")), api.item(5).people)
    }

    @Test fun `a link is sent with only what was filled in`() {
        answer("""{"job_id":9}""", 202)
        assertEquals(9, api.addLink("https://example.org/v", Details(tags = listOf("cats"))))
        val body = JSONObject(server.takeRequest().body.readUtf8())
        assertEquals(setOf("url", "tags"), body.keySet())
    }

    @Test fun `a file the library has already only gains the tags`() {
        answer("""{"id":5,"created":false}""")
        answer(itemJson)
        answer(itemJson)
        api.upload("a.png", "x".toRequestBody("image/png".toMediaType()), Details(title = "New name", tags = listOf("b")))
        server.takeRequest(); server.takeRequest()
        val patch = JSONObject(server.takeRequest().body.readUtf8())
        assertEquals(setOf("tags"), patch.keySet())
        assertEquals("""["a","b"]""", patch.getJSONArray("tags").toString())
    }

    @Test fun `picture addresses change with the item, so a reused number does not show a deleted picture`() {
        answer("""{"items":[${itemJson.replace("\"id\":5", "\"id\":5,\"updated_at\":1700000000.5")}]}""")
        answer("""{"items":[${itemJson.replace("\"id\":5", "\"id\":5,\"updated_at\":1700000099.0")}]}""")
        val before = api.items().single()
        val after = api.items().single()                       // a new item that got the deleted one's number
        assertEquals("/thumb/5?v=1700000000500", before.thumbUrl)
        assertEquals("/thumb/5?v=1700000099000", after.thumbUrl)
    }

    @Test fun `soundboards are listed and rearranged`() {
        answer("""{"boards":[{"id":2,"name":"Office","sounds":3}]}""")
        answer("""{"id":2,"name":"Office","sounds":[$itemJson]}""")
        assertEquals(listOf(Board(2, "Office", 3)), api.boards())
        assertEquals("Toots", api.changeBoard(2, sounds = listOf(5, 4)).sounds.single().title)
        server.takeRequest()
        val sent = server.takeRequest()
        assertEquals("PATCH", sent.method)
        assertEquals("""{"sounds":[5,4]}""", sent.body.readUtf8())
    }

    @Test fun `an older server has no soundboards`() {
        answer("""{"detail":"Not Found"}""", 404)
        assertNull(api.boards())
    }

    @Test fun `the tracks of an album`() {
        answer("""{"artist":"Jesters","subtype":"audiobook","tracks":[{"id":3,"position":1,"title":"One","duration":null,"mime":"audio/mpeg","size":5,"url":"/albums/5/track/3"}]}""")
        val album = api.album(5)!!
        assertEquals(true, album.audiobook)
        assertEquals("/albums/5/track/3", album.tracks.single().url)
        assertEquals("/api/v1/albums/5/tracks", server.takeRequest().path)
    }

    @Test fun `an older server has no track list`() {
        answer("""{"detail":"Not Found"}""", 404)
        assertNull(api.album(5))
    }

    @Test fun `the server's reason and an unreachable server are told apart`() {
        answer("""{"detail":"Missing or invalid API key"}""", 401)
        val refused = assertFailsWith<DrolleryException> { api.me() }
        assertEquals(401, refused.status)
        assertEquals("Missing or invalid API key", refused.message)
        answer("<html>a login page</html>")
        assertEquals(-1, assertFailsWith<DrolleryException> { api.me() }.status)
        assertEquals(0, assertFailsWith<DrolleryException> { Drollery("http://127.0.0.1:1", "k").me() }.status)
    }
}
