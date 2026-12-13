package de.scriptknight.drollery.core

import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What happens when an answer is lost, when somebody else changes a soundboard, and on servers of different ages. */
class ElsewhereTest {
    private val server = MockWebServer().apply { start() }
    private val api = Drollery(server.url("/").toString().trimEnd('/'), "k")
    private val details = Details(title = "Mine", description = "told", tags = listOf("cats", "sofa"), people = listOf(3, 4))

    @AfterTest fun stop() = server.shutdown()

    private fun answer(body: String) = server.enqueue(MockResponse().setBody(body))
    private fun sent() = server.takeRequest().let { it to it.body.readUtf8() }

    @Test fun `the details travel with the file and are not sent twice`() {
        answer("""{"id":7,"created":true,"described":true}""")
        assertTrue(api.upload("a.png", "x".toRequestBody(), details).created)
        val body = sent().second
        for (part in listOf("name=\"title\"", "Mine", "told", "cats sofa", "3,4")) assertTrue(part in body, part)
        assertEquals(1, server.requestCount)
    }

    @Test fun `a lost answer does not lose them`() {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST))
        val failure = assertFailsWith<DrolleryException> { api.upload("a.png", "x".toRequestBody(), details.copy(tags = emptyList())) }
        assertFalse(failure is DetailsNotSaved)
        assertTrue("Mine" in sent().second)                       // the server had everything
        answer("""{"id":7,"created":false}""")
        assertFalse(api.upload("a.png", "x".toRequestBody(), details.copy(tags = emptyList())).created)
    }

    @Test fun `a file that is there already still gains the tags`() {
        answer("""{"id":7,"created":false,"described":true}""")
        answer("""{"id":7,"kind":"image","title":"Old","tags":["old"]}""")
        answer("""{"id":7,"kind":"image","title":"Old","tags":["old","cats","sofa"]}""")
        api.upload("a.png", "x".toRequestBody(), details)
        server.takeRequest()
        server.takeRequest()
        assertTrue("\"old\",\"cats\",\"sofa\"" in sent().second)
    }

    @Test fun `an album takes its people along`() {
        answer("""{"id":9,"created":true,"described":true}""")
        assertTrue(api.createAlbum(listOf("a.mp3" to "x".toRequestBody()), people = listOf(3)).described)
        assertTrue("name=\"people\"" in sent().second)
    }

    private fun board(vararg ids: Int) = ids.joinToString(",", """{"id":1,"name":"Office","sounds":[""", "]}") { """{"id":$it,"kind":"audio","title":"s$it"}""" }

    @Test fun `adding to a board that just changed looks again`() {
        answer(board(1))
        server.enqueue(MockResponse().setResponseCode(409))
        answer(board(1, 2))
        answer(board(1, 2, 5))
        assertEquals(listOf(1, 2, 5), api.addToBoard(1, 5).sounds.map { it.id })
        server.takeRequest()
        assertTrue("\"expected\":[1]" in sent().second)
        server.takeRequest()
        val second = sent().second
        assertTrue("\"sounds\":[1,2,5]" in second && "\"expected\":[1,2]" in second, second)
    }

    @Test fun `only servers from 0_29 can bring a deleted item back`() {
        for (old in listOf("0.28.1", "0.9", "", "?")) assertFalse(canUndoDelete(old), old)
        for (new in listOf("0.29.0", "0.30.1", "1.0")) assertTrue(canUndoDelete(new), new)
    }

    @Test fun `the little Markdown of the privacy text`() {
        val blocks = markdownBlocks("# Title\n\ntwo\nlines\n\n## Part\n\n- **To me:** all\n  of it\n- at <https://example.org/x>.\n")
        assertEquals(
            listOf(
                Block(Block.Kind.TITLE, listOf(Span("Title"))),
                Block(Block.Kind.PARAGRAPH, listOf(Span("two lines"))),
                Block(Block.Kind.HEADING, listOf(Span("Part"))),
                Block(Block.Kind.BULLET, listOf(Span("To me:", bold = true), Span(" all of it"))),
                Block(Block.Kind.BULLET, listOf(Span("at https://example.org/x."))),
            ),
            blocks,
        )
    }
}
