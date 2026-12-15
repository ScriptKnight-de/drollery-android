package de.scriptknight.drollery

import android.content.ComponentName
import android.content.Intent
import androidx.media3.session.MediaSessionService
import org.robolectric.Robolectric
import android.os.Looper
import de.scriptknight.drollery.core.Queued
import de.scriptknight.drollery.ui.whyNothing
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Collections

/** Against a stand-in server: retrying, cancelling, undo, and who may connect to the player. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h851dp-420dpi")
class ChangesTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val app = ApplicationProvider.getApplicationContext<DrolleryApp>()
    private val server = MockWebServer()
    private val asked = Collections.synchronizedList(mutableListOf<String>())

    private fun serve(answer: (RecordedRequest) -> MockResponse) {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty().substringBefore('?')
                asked.add("${request.method} $path")
                return answer(request)
            }
        }
        server.start()
        app.connect(server.url("/").toString().trimEnd('/'), "k")
    }

    @After fun stop() {
        service?.onDestroy()
        runCatching { server.shutdown() }
    }

    private var service: PlaybackService? = null

    /** The playback service, as Android would start it when the library binds to it. */
    private fun player() {
        val started = Robolectric.buildService(PlaybackService::class.java).create().get()
        val name = ComponentName(app, PlaybackService::class.java)
        shadowOf(app).setComponentNameAndServiceForBindService(name, started.onBind(Intent(MediaSessionService.SERVICE_INTERFACE).setComponent(name)))
        service = started
    }

    private fun json(body: String) = MockResponse().setBody(body)
    private val item = """{"id":5,"kind":"image","title":"A snail","tags":["slow"],"url":"/media/5","ext":".png"}"""

    private fun eventually(what: String, check: () -> Boolean) {
        val end = System.currentTimeMillis() + 15_000
        while (System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idle()
            compose.mainClock.advanceTimeBy(100)
            if (check()) return
            Thread.sleep(30)
        }
        throw AssertionError("never happened: $what; asked: $asked")
    }

    private fun shows(text: String) = compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
    private fun click(text: String) = compose.onAllNodes(hasText(text) and hasClickAction()).onLast().performSemanticsAction(SemanticsActions.OnClick)

    private fun described(label: String) = compose.onAllNodesWithContentDescription(label).fetchSemanticsNodes().isNotEmpty()
    private fun press(label: String) = compose.onAllNodesWithContentDescription(label).onLast().performSemanticsAction(SemanticsActions.OnClick)

    private fun share(vararg names: String): Intent {
        val uris = names.map { android.net.Uri.parse("content://test/$it") }
        for ((uri, name) in uris.zip(names)) {
            shadowOf(app.contentResolver).registerInputStreamSupplier(uri) { "x".byteInputStream() }
            android.webkit.MimeTypeMap.getSingleton().let { shadowOf(it).addExtensionMimeTypeMapping(name.substringAfterLast('.'), "image/png") }
        }
        return Intent(app, ShareActivity::class.java).setAction(Intent.ACTION_SEND_MULTIPLE).setType("image/*")
            .putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
    }

    @Test fun `files that failed can be sent again, and only those`() {
        var uploads = 0
        serve { request ->
            when {
                request.method == "POST" && request.path == "/api/v1/items" ->
                    if (++uploads == 2) MockResponse().setResponseCode(500) else json("""{"id":$uploads,"created":true}""")
                else -> json("[]")
            }
        }
        ActivityScenario.launch<ShareActivity>(share("a.png", "b.png")).use {
            eventually("the form") { shows("2 files") }
            click("Save to Drollery")
            eventually("the failure is said") { shows("1 of 2 saved") }
            click("Save to Drollery")
            eventually("the rest arrived") { shows("Saved to Drollery") && !shows("1 of 2") }
        }
        assertEquals(3, uploads)
    }

    @Test fun `when the details did not arrive, saving again sends them and not the file`() {
        var patches = 0
        serve { request ->
            when (request.method) {
                "POST" -> json("""{"id":5,"created":true}""")
                "PATCH" -> if (++patches == 1) MockResponse().setResponseCode(500) else json(item)
                else -> json("[]")
            }
        }
        val intent = share("a.png", "b.png").setAction(Intent.ACTION_SEND)
            .putExtra(Intent.EXTRA_STREAM, android.net.Uri.parse("content://test/a.png"))
        ActivityScenario.launch<ShareActivity>(intent).use {
            eventually("the form") { shows("a.png") }
            compose.onAllNodes(hasText("Title") and androidx.compose.ui.test.hasSetTextAction()).onFirst()
                .performSemanticsAction(SemanticsActions.SetText) { it(androidx.compose.ui.text.AnnotatedString("Mine")) }
            click("Save to Drollery")
            eventually("it is said") { shows("details did not arrive") }
            click("Save to Drollery")
            eventually("done") { shows("Saved to Drollery") }
        }
        assertEquals(1, asked.count { it == "POST /api/v1/items" })
        assertEquals(2, patches)
    }

    @Test fun `cancel sends nothing more`() {
        serve { request ->
            if (request.method == "POST") json("""{"id":1,"created":true}""").setHeadersDelay(2, java.util.concurrent.TimeUnit.SECONDS)
            else json("[]")
        }
        ActivityScenario.launch<ShareActivity>(share("a.png", "b.png", "c.png")).use {
            eventually("the form") { shows("3 files") }
            click("Save to Drollery")
            eventually("the first is on its way") { asked.contains("POST /api/v1/items") }
            click("Cancel")
            repeat(20) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(200) }      // longer than the other two would take
        }
        assertEquals(1, asked.count { it == "POST /api/v1/items" })
    }

    @Test fun `several deleted at once can be undone`() {
        serve { request ->
            when (request.path.orEmpty().substringBefore('?')) {
                "/api/v1/items" -> json("""{"items":[$item]}""")
                "/api/v1/items/bulk" -> json("""{"done":1,"gone":0,"undo":"tok"}""")
                "/api/v1/undo/tok" -> json("""{"restored":1}""")
                else -> MockResponse().setResponseCode(404)
            }
        }
        player()
        ActivityScenario.launch(MainActivity::class.java).use {
            eventually("the library") { shows("A snail") }
            compose.onAllNodes(hasText("A snail") and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnLongClick)
            eventually("picking") { shows("1 selected") }
            click("Delete")                                        // the bar, then the question
            eventually("the question") { shows("Delete 1 items?") }
            click("Delete")
            eventually("the way back is offered") { shows("Undo") }
            click("Undo")
            eventually("restored") { asked.contains("POST /api/v1/undo/tok") }
        }
    }

    @Test fun `one item deleted from its page can be undone, and a removed tag too`() {
        serve { request ->
            when (request.path.orEmpty().substringBefore('?')) {
                "/api/v1/items" -> json("""{"items":[$item]}""")
                "/api/v1/items/5" -> json(if (request.method == "PATCH") item.replace("[\"slow\"]", request.body.readUtf8().substringAfter("\"tags\":").substringBefore("}")) else item)
                "/api/v1/items/bulk" -> json("""{"done":1,"gone":0,"undo":"tok"}""")
                "/api/v1/items/5/shares" -> json("""{"shares":[]}""")
                "/api/v1/me" -> json("""{"username":"demo","version":"0.30.1"}""")
                else -> MockResponse().setResponseCode(404)
            }
        }
        player()
        ActivityScenario.launch(MainActivity::class.java).use {
            eventually("the library") { shows("A snail") }
            click("A snail")
            eventually("the item") { shows("#slow") }
            click("#slow")
            eventually("the tag is gone and can return") { shows("Removed #slow") }
            click("Undo")
            eventually("sent twice") { asked.count { it == "PATCH /api/v1/items/5" } == 2 }
            click("More")
            eventually("the menu") { shows("Card image") }
            click("Delete")
            eventually("the question") { shows("Delete “A snail”?") && !shows("cannot be undone") }
            click("Delete")
            eventually("back in the library, with undo") { shows("Deleted “A snail”") && shows("Undo") }
        }
    }

    @Test fun `an older server is said to delete for good`() {
        serve { request ->
            when (request.path.orEmpty().substringBefore('?')) {
                "/api/v1/items" -> json("""{"items":[$item]}""")
                "/api/v1/items/5" -> json(item)
                "/api/v1/me" -> json("""{"username":"demo","version":"0.28.1"}""")
                else -> MockResponse().setResponseCode(404)
            }
        }
        player()
        ActivityScenario.launch(MainActivity::class.java).use {
            eventually("the library") { shows("A snail") }
            click("A snail")
            eventually("the item") { shows("#slow") }
            click("More")
            eventually("the menu") { shows("Card image") }
            click("Delete")
            eventually("the warning") { shows("Delete “A snail”? This cannot be undone.") }
        }
    }

    @Test fun `a soundboard changed elsewhere is not overwritten`() {
        var changed = false
        var sent = ""
        fun sound(id: Int, title: String) = """{"id":$id,"kind":"audio","title":"$title","url":"/media/$id"}"""
        serve { request ->
            when (request.path.orEmpty().substringBefore('?')) {
                "/api/v1/items" -> json("""{"items":[$item]}""")
                "/api/v1/boards" -> json("""{"boards":[{"id":1,"name":"Office","sounds":2}]}""")
                "/api/v1/boards/1" -> if (request.method == "PATCH") {
                    sent = request.body.readUtf8()
                    changed = true
                    MockResponse().setResponseCode(409)
                } else {
                    json("""{"id":1,"name":"Office","sounds":[${sound(11, "First")},${sound(12, if (changed) "Newcomer" else "Second")}]}""")
                }
                else -> MockResponse().setResponseCode(404)
            }
        }
        player()
        ActivityScenario.launch(MainActivity::class.java).use {
            eventually("the library") { shows("A snail") }
            press("More")
            eventually("the menu") { shows("Soundboards") }
            click("Soundboards")
            eventually("the boards") { shows("Office") }
            click("Office")
            eventually("the board") { shows("First") }
            press("Edit")
            eventually("arranging") { described("Remove First") }
            press("Remove First")
            eventually("said, and shown as it is now") { shows("changed somewhere else") && shows("Newcomer") }
        }
        assertTrue(sent, "\"expected\":[11,12]" in sent)
    }

    @Test fun `a typed key outlives a rebuilt screen`() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            fun field(activity: MainActivity) = activity.findViewById<android.widget.EditText>(R.id.login_password)
            eventually("the form") { var there = false; scenario.onActivity { there = field(it) != null }; there }
            scenario.onActivity { field(it).setText("typed-not-connected") }
            eventually("typed") { true }
            scenario.recreate()
            var after = ""
            eventually("the key is still there") { scenario.onActivity { after = field(it)?.text?.toString().orEmpty() }; after == "typed-not-connected" }
        }
    }

    @Test fun `the privacy text and the licences are inside the app`() {
        for (file in listOf("PRIVACY.md", "PRIVACY.de.md", "THIRD-PARTY.txt", "Apache-2.0.txt", "jsoup-MIT.txt", "Almendra-OFL.txt", "PixelifySans-OFL.txt"))
            assertTrue(file, app.assets.open(file).use { it.read() } > 0)
    }

    @Test fun `only trusted callers may connect to the player`() {
        assertTrue(admitted(own = true, trusted = false, notification = false, caller = "x", sdk = 34))
        assertTrue(admitted(own = false, trusted = true, notification = false, caller = "com.android.systemui", sdk = 34))
        assertTrue(admitted(own = false, trusted = false, notification = true, caller = "x", sdk = 34))
        assertFalse(admitted(own = false, trusted = false, notification = false, caller = "com.other.app", sdk = 34))
        assertTrue(admitted(own = false, trusted = false, notification = false, caller = "android.media.session.MediaController", sdk = 26))
        assertFalse(admitted(own = false, trusted = false, notification = false, caller = "android.media.session.MediaController", sdk = 34))
    }

    @Test fun `when nothing is queued the reason given is the right one`() {
        var kind = "audio"
        var done = true
        serve {
            if (it.path.orEmpty().endsWith("/transcript")) json("""{"done":$done}""")
            else if (it.path.orEmpty().endsWith("/tracks")) json("""{"artist":"","subtype":"album","tracks":[{"id":1,"position":1,"title":"a","url":"/albums/5/track/1"}]}""")
            else json(item.replace("image", kind))
        }
        val api = app.api!!
        fun why(of: String, step: String = "transcribe", busy: Boolean = false): Int {
            kind = of
            return whyNothing(api, api.item(5), step, Queued(emptyList(), busy))
        }
        assertEquals(R.string.nothing_busy, why("audio", busy = true))
        assertEquals(R.string.nothing_no_model, why("audio"))
        assertEquals(R.string.nothing_no_model, why("image", "describe"))
        assertEquals(R.string.nothing_no_sound, why("video"))
        assertEquals(R.string.nothing_all_done, why("album"))
        done = false
        assertEquals(R.string.nothing_no_model, why("album"))
    }
}
