package de.scriptknight.drollery.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class IncomingTest {
    private val watch = "https://www.youtube.com/watch?v=dQw4w9WgXcQ"

    @Test fun `an address alone is a link`() {
        assertEquals(Incoming.Link("https://example.org/cat.mp4"), readShared("  https://example.org/cat.mp4 "))
    }

    @Test fun `words around a link become its title`() {
        assertEquals(Incoming.Link("https://example.org/a", "Look at this"), readShared("Look at this: https://example.org/a."))
        assertEquals(Incoming.Link("https://example.org/a", "The headline"), readShared("https://example.org/a", "The headline"))
    }

    @Test fun `youtube links are made plain`() {
        for (shared in listOf("https://youtu.be/dQw4w9WgXcQ?si=abc", "$watch&list=PL1&t=3", "https://m.youtube.com/shorts/dQw4w9WgXcQ")) {
            assertEquals(watch, assertIs<Incoming.Link>(readShared(shared)).url)
        }
        assertEquals(null, youtubeVideo("https://www.youtube.com/playlist?list=PL1"))
        assertEquals(null, youtubeVideo("https://notyoutube.com/watch?v=dQw4w9WgXcQ"))
    }

    @Test fun `posts on sites that hide their video from a phone are made plain and left to the server`() {
        val post = "https://x.com/someone/status/1234567890123456789"
        for (shared in listOf(post, "$post?s=20&t=abc", "https://twitter.com/someone/status/1234567890123456789/photo/1", "https://mobile.twitter.com/someone/status/1234567890123456789?s=09")) {
            val link = assertIs<Incoming.Link>(readShared("Look at this $shared"))
            assertEquals(shared.substringBefore("?").substringBefore("/photo").replace("mobile.", ""), link.url)
            assertEquals(true, serverFindsMedia(link.url))
        }
        assertEquals("https://www.tiktok.com/@a/video/123", socialPost("https://www.tiktok.com/@a/video/123?lang=en"))
        assertEquals(null, socialPost("https://x.com/someone"))                  // a profile is not a post
        assertEquals(null, socialPost("https://example.org/status/1/2"))
        assertEquals(true, serverFindsMedia(watch))
        assertEquals(false, serverFindsMedia("https://example.org/page"))
    }

    @Test fun `a long passage or two addresses is text`() {
        assertIs<Incoming.Text>(readShared("word ".repeat(60) + "https://example.org"))
        assertIs<Incoming.Text>(readShared("https://a.example and https://b.example"))
        assertIs<Incoming.Text>(readShared("To be or not to be"))
        assertEquals(Incoming.Nothing, readShared("   "))
        assertEquals(Incoming.Nothing, readShared(null))
    }

    @Test fun `tags are written the way Drollery writes them`() {
        assertEquals(listOf("cats", "sofa", "funny"), parseTags("#Cats, sofa  CATS;\nfunny"))
    }

    @Test fun `the server address needs https unless it is local`() {
        assertEquals(Address.Ok("https://lib.example.org"), normalizeServer("lib.example.org/"))
        assertEquals(Address.Ok("http://192.168.1.5:8080"), normalizeServer("192.168.1.5:8080"))
        assertEquals(Address.Ok("http://nas:8080/drollery"), normalizeServer("http://nas:8080/drollery/?x=1"))
        assertEquals(Address.Bad(AddressProblem.NEEDS_HTTPS), normalizeServer("http://lib.example.org"))
        assertEquals(Address.Bad(AddressProblem.EMPTY), normalizeServer(" "))
        assertEquals(Address.Bad(AddressProblem.NOT_AN_ADDRESS), normalizeServer("ftp://x"))
        assertEquals(Address.Bad(AddressProblem.NOT_AN_ADDRESS), normalizeServer("https://me:pw@lib.example.org"))
    }
}
