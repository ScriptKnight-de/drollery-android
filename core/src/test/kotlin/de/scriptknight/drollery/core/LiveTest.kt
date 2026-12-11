package de.scriptknight.drollery.core

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Against a real server. Does nothing unless DROLLERY_TEST_URL and DROLLERY_TEST_KEY are set. It adds one item and removes it again. */
class LiveTest {
    private val url = System.getenv("DROLLERY_TEST_URL")
    private val key = System.getenv("DROLLERY_TEST_KEY")

    @Test fun `browse, upload, edit, share, download and delete`() {
        if (url.isNullOrBlank() || key.isNullOrBlank()) return println("LiveTest skipped: no server given")
        val api = Drollery(url, key)
        println("server ${api.me().version}, signed in as ${api.me().username}")

        val all = api.items()
        assertTrue(all.isNotEmpty())
        val withPicture = all.first { it.thumbUrl != null }
        val thumb = File.createTempFile("thumb", ".jpg").apply { deleteOnExit() }
        api.download(withPicture.thumbUrl!!, thumb)
        assertTrue(thumb.length() > 100)
        assertEquals(withPicture.title, api.item(withPicture.id).title)
        assertTrue(api.items(kind = "audio").all { it.kind == "audio" })
        api.tags(); api.people()

        val albumItem = api.items(kind = "album").firstOrNull()
        if (albumItem != null) {
            val tracks = api.album(albumItem.id)!!.tracks
            assertTrue(tracks.isNotEmpty())
            assertEquals(tracks.indices.map { it + 1 }, tracks.map { it.position })
            val first = File.createTempFile("track", ".bin").apply { deleteOnExit() }
            api.download(tracks.first().url, first)
            assertTrue(first.length() > 1000)
        }

        val sounds = api.items(kind = "audio").take(3).map { it.id }
        if (api.boards() != null && sounds.size == 3) {
            val board = api.createBoard("App test board")
            try {
                assertEquals(sounds, api.changeBoard(board.id, sounds = sounds).sounds.map { it.id })
                assertEquals(sounds.reversed(), api.changeBoard(board.id, sounds = sounds.reversed()).sounds.map { it.id })
                assertEquals(3, api.boards()!!.single { it.id == board.id }.count)
            } finally {
                api.deleteBoard(board.id)
            }
        }

        // a 1x1 PNG
        val png = Base64.getDecoder().decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==")
        val made = api.upload("from-the-app-test.png", png.toRequestBody("image/png".toMediaType()), Details(title = "App test", tags = listOf("apptest")))
        try {
            assertEquals("App test", api.item(made.id).title)
            assertEquals(listOf("apptest"), api.item(made.id).tags)
            assertEquals("Renamed", api.update(made.id, title = "Renamed").title)
            assertTrue("/s/" in api.share(made.id, 3600))
        } finally {
            api.delete(made.id)
        }
        assertTrue(api.items("apptest").none { it.id == made.id })
    }
}
