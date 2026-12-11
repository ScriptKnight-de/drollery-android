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
