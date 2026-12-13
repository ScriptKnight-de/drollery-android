package de.scriptknight.drollery.core

import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import kotlin.concurrent.thread
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Calling an upload off, saying that details did not arrive, and deleting so that it can be undone. */
class SafetyTest {
    private val server = MockWebServer().apply { start() }
    private val api = Drollery(server.url("/").toString().trimEnd('/'), "k")

    @AfterTest fun stop() = server.shutdown()

    @Test fun `stopping ends the call under way and every later one`() {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        val stop = Stop()
        val job = api.stoppable(stop)
        var failure: Throwable? = null
        val sending = thread { failure = runCatching { job.upload("a.png", "x".toRequestBody()) }.exceptionOrNull() }
        server.takeRequest()                                      // it is on its way
        stop.stop()
        sending.join(5_000)
        assertTrue(!sending.isAlive && failure is DrolleryException)
        assertFailsWith<DrolleryException> { job.upload("b.png", "x".toRequestBody()) }
        assertEquals(1, server.requestCount)
        server.enqueue(MockResponse().setBody("""{"username":"demo"}"""))
        assertEquals("demo", api.me().username)                   // the connection itself is untouched
    }

    @Test fun `an upload whose details are refused says which item it made`() {
        server.enqueue(MockResponse().setBody("""{"id":7,"created":true}"""))
        server.enqueue(MockResponse().setResponseCode(500))
        val failure = assertFailsWith<DetailsNotSaved> { api.upload("a.png", "x".toRequestBody(), Details(title = "Mine")) }
        assertEquals(7, failure.id)
        assertEquals(500, failure.status)
    }

    @Test fun `an older server deletes for good`() {
        server.enqueue(MockResponse().setResponseCode(405))
        server.enqueue(MockResponse().setResponseCode(204))
        assertNull(api.deleteUndoably(3))
        server.takeRequest()
        assertEquals("DELETE", server.takeRequest().method)
    }

    @Test fun `a newer one gives the token to undo with`() {
        server.enqueue(MockResponse().setBody("""{"done":1,"gone":0,"undo":"abc"}"""))
        assertEquals("abc", api.deleteUndoably(3))
    }

    @Test fun `only web pages are opened`() {
        assertEquals("https://example.org/a", webPage("HTTPS://example.org/a"))
        for (other in listOf("intent://x#Intent;end", "javascript:alert(1)", "file:///etc/hosts", "tel:123", "")) assertNull(webPage(other))
    }
}
