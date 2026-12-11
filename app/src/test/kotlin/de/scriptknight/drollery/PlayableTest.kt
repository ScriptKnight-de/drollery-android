package de.scriptknight.drollery

import androidx.media3.common.MediaItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The playback service is reachable by other apps, so what it agrees to play is checked. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PlayableTest {
    private val server = "https://lib.example.org"
    private fun item(id: String) = MediaItem.Builder().setMediaId(id).build()

    @Test fun `our own server's files get their address back`() {
        val got = playable(listOf(item("$server/albums/1/track/2")), server, fromThisApp = true)!!
        assertEquals("$server/albums/1/track/2", got.single().localConfiguration!!.uri.toString())
    }

    @Test fun `anything else is refused`() {
        for (bad in listOf("file:///data/data/de.scriptknight.drollery/shared_prefs/settings.xml", "https://other.example/a.mp3", "$server.evil.example/a.mp3"))
            assertNull(bad, playable(listOf(item(bad)), server, fromThisApp = true))
        assertNull(playable(listOf(item("$server/media/1")), server, fromThisApp = false))
        assertNull(playable(listOf(item("/media/1")), "", fromThisApp = true))
    }
}
