package de.scriptknight.drollery.core

import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PageTest {
    private val html = """
        <html><head><title>A page</title>
          <meta property="og:title" content="Cats of the week">
          <meta property="og:image" content="/share.jpg">
        </head><body>
          <img src="/cat.jpg" alt="A cat">
          <img src="data:image/gif;base64,R0lGOD" data-src="/lazy.webp">
          <img src="/small.jpg" srcset="/small.jpg 320w, /big.jpg 1280w">
          <img src="/pixel.png" width="1" height="1">
          <img src="/logo.svg">
          <img src="/cat.jpg">
          <video poster="/still.jpg"><source src="https://cdn.example.org/clip.mp4"></video>
          <audio src="/meow.mp3"></audio>
          <a href="/download/dog.gif?x=1">the dog</a>
          <a href="/about">about</a>
        </body></html>"""

    @Test fun `the pictures, videos and sounds of a page are found once each`() {
        val page = assetsIn(html, "https://example.org/post/1")
        assertEquals("Cats of the week", page.title)
        assertEquals(
            listOf(
                "video https://cdn.example.org/clip.mp4", "audio https://example.org/meow.mp3", "image https://example.org/share.jpg",
                "image https://example.org/cat.jpg", "image https://example.org/lazy.webp", "image https://example.org/big.jpg",
                "image https://example.org/download/dog.gif?x=1",
            ),
            page.assets.map { "${it.kind} ${it.url}" },
        )
        assertEquals("https://example.org/still.jpg", page.assets.first().preview)
        assertEquals("A cat", page.assets.single { it.url.endsWith("/cat.jpg") }.label)
    }

    @Test fun `a link to a file is that file, and an unreachable page is no crash`() {
        val server = MockWebServer().apply { start() }
        server.enqueue(MockResponse().setHeader("Content-Type", "image/png").setBody("x"))
        server.enqueue(MockResponse().setHeader("Content-Type", "text/html; charset=utf-8").setBody(html))
        server.enqueue(MockResponse().setResponseCode(403))
        assertEquals("image", lookAt(server.url("/a.png").toString()).assets.single().kind)
        assertEquals(7, lookAt(server.url("/post").toString()).assets.size)
        assertTrue(lookAt(server.url("/private").toString()).problem)
        server.shutdown()
        assertTrue(lookAt("http://127.0.0.1:1/").problem)
    }

    @Test fun `a Google Images link leads to the picture and the page it sits on`() {
        val link = "https://www.google.com/imgres?imgurl=https%3A%2F%2Fexample.org%2Fbig.jpg&imgrefurl=https%3A%2F%2Fexample.org%2Fpost&tbnid=x"
        assertEquals("https://example.org/big.jpg" to "https://example.org/post", googleImage(link))
        assertEquals(null to "https://example.org/a", googleImage("https://www.google.de/url?q=https://example.org/a&sa=U"))
        assertEquals(null, googleImage("https://example.org/imgres?imgurl=https://example.org/b.jpg"))
        assertEquals(null, googleImage("https://www.google.com/search?q=cats&udm=2"))
    }

    @Test fun `files the library cannot take are caught before they are sent`() {
        assertNull(unfit("photo.HEIC", 10))
        assertNull(unfit("clip.mp4", -1))                      // size unknown: let the server decide
        for (name in listOf("drawing.svg", "report.pdf", "notes.txt", "archive.zip", "noending")) assertEquals(Unfit.TYPE, unfit(name, 10), name)
        assertEquals(Unfit.EMPTY, unfit("photo.jpg", 0))
    }
}
