package de.scriptknight.drollery

import android.content.ComponentName
import android.content.Intent
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.geometry.Offset
import java.util.Collections
import androidx.compose.ui.test.onAllNodesWithContentDescription
import android.content.pm.ActivityInfo
import org.junit.Assert.assertFalse
import androidx.compose.ui.test.onNodeWithContentDescription
import android.widget.EditText
import android.view.ViewGroup
import android.view.View
import android.text.InputType
import android.os.Looper
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ActivityScenario
import androidx.media3.session.MediaSessionService
import androidx.test.core.app.ApplicationProvider
import coil.Coil
import coil.ImageLoader
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The real activities, run on the JVM. The ones that need a server run only with DROLLERY_TEST_URL and DROLLERY_TEST_KEY
 * (use a demo library: the clip test adds an item and removes it again).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h851dp-420dpi")
class ScreensTest {
    @get:Rule val compose = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<DrolleryApp>()
    private val url = System.getenv("DROLLERY_TEST_URL").orEmpty()
    private val key = System.getenv("DROLLERY_TEST_KEY").orEmpty()

    private fun connect() {
        assumeTrue("no test server given", url.isNotEmpty() && key.isNotEmpty())
        app.connect(url, key)
        service = startPlaybackService()                     // the library connects to it as soon as it is shown
        // Android's ImageDecoder (which the app uses, for animated GIFs) does not work on the JVM: pictures for these
        // screens are decoded the plain way, through the same HTTP client and key
        Coil.setImageLoader(ImageLoader.Builder(app).okHttpClient(app.api!!.http).respectCacheHeaders(false).allowHardware(false).build())
    }

    private fun waitFor(text: String) {
        val end = System.currentTimeMillis() + 15_000
        while (System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idle()
            compose.mainClock.advanceTimeBy(500)
            if (compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()) return
            Thread.sleep(50)
        }
        runCatching { compose.onRoot().captureRoboImage("build/screens/failed.png") }
        throw AssertionError("\"$text\" never appeared")
    }

    /** Give pictures time to arrive, then write the screen to build/screens. */
    private fun picture(name: String) {
        repeat(30) { shadowOf(Looper.getMainLooper()).idle(); compose.mainClock.advanceTimeBy(100); Thread.sleep(60) }
        compose.onRoot().captureRoboImage("build/screens/$name.png")
    }

    private fun tap(text: String) = compose.onAllNodes(hasText(text) and hasClickAction()).onFirst()

    @Test fun `first start asks for the server, with fields a password manager understands`() {
        ActivityScenario.launch(MainActivity::class.java).use {
            waitFor("Connect your Drollery")
            picture("1-setup")
            it.onActivity { activity ->
                val fields = editTexts(activity.window.decorView)
                assertEquals(listOf(View.AUTOFILL_HINT_USERNAME, View.AUTOFILL_HINT_PASSWORD), fields.map { f -> f.autofillHints?.first() })      // Android adds "passwordAuto" itself
                val password = fields[1]
                assertEquals(InputType.TYPE_TEXT_VARIATION_PASSWORD, password.inputType and InputType.TYPE_MASK_VARIATION)
                assertTrue(fields.all { f -> f.id != View.NO_ID && f.importantForAutofill == View.IMPORTANT_FOR_AUTOFILL_YES })
            }
        }
    }

    private fun editTexts(view: View): List<EditText> = when (view) {
        is EditText -> listOf(view)
        is ViewGroup -> (0 until view.childCount).flatMap { editTexts(view.getChildAt(it)) }
        else -> emptyList()
    }

    @Test fun `every filter is on the screen without scrolling sideways`() {
        connect()
        ActivityScenario.launch(MainActivity::class.java).use {
            waitFor("Greatest Toots")
            val width = compose.onRoot().fetchSemanticsNode().size.width
            for (label in listOf("All", "Images", "GIFs", "Clips", "Sounds", "Albums", "Movies")) {
                val bounds = tap(label).fetchSemanticsNode().boundsInRoot
                assertTrue("$label is off the screen: $bounds", bounds.left >= 0 && bounds.right <= width && bounds.width > 0)
            }
        }
    }

    @Test fun `the appearance is chosen in the settings and remembered`() {
        connect()
        ActivityScenario.launch(MainActivity::class.java).use {
            waitFor("Greatest Toots")
            compose.onNodeWithContentDescription("Settings").performSemanticsAction(SemanticsActions.OnClick)
            waitFor("Appearance")
            picture("8-settings")
            for (choice in listOf("Dark", "Pixel", "Large")) tap(choice).performSemanticsAction(SemanticsActions.OnClick)
            compose.onNodeWithContentDescription("Teal").performSemanticsAction(SemanticsActions.OnClick)
            shadowOf(Looper.getMainLooper()).idle()
            picture("9-settings-pixel")
        }
        assertEquals(Look(Mode.DARK, Style.PIXEL, Accent.TEAL, CardSize.LARGE), LookStore(app).look)
    }

    private fun library(name: String, look: Look) {
        connect()
        app.looks.look = look
        ActivityScenario.launch(MainActivity::class.java).use {
            waitFor("Greatest Toots")
            picture(name)
        }
    }

    @Test fun `library, playful and dark`() = library("10-dark", Look(mode = Mode.DARK))
    @Test fun `library, pixel`() = library("11-pixel", Look(style = Style.PIXEL, accent = Accent.SKY))
    @Test fun `library, plain with small cards`() = library("12-plain-small", Look(style = Style.PLAIN, accent = Accent.GRAPE, cards = CardSize.SMALL))

    private fun described(text: String) = compose.onNodeWithContentDescription(text)
    private fun press(text: String) = described(text).performSemanticsAction(SemanticsActions.OnClick)
    private fun has(text: String) = compose.onAllNodesWithContentDescription(text).fetchSemanticsNodes().isNotEmpty()

    /** Open the library, narrow it to one kind, and wait for a card. */
    private fun onlyKind(filter: String, title: String) {
        waitFor("Greatest Toots")
        tap(filter).performSemanticsAction(SemanticsActions.OnClick)
        waitFor(title)
    }

    @Test fun `video controls are under the picture, and fullscreen turns a wide video sideways`() {
        connect()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            onlyKind("Clips", "Castle tour")
            tap("Castle tour").performSemanticsAction(SemanticsActions.OnClick)
            waitFor("Share link")
            val video = described("Video").fetchSemanticsNode().boundsInRoot
            for (control in listOf("Play", "Position", "Fullscreen")) {
                val bounds = described(control).fetchSemanticsNode().boundsInRoot
                assertTrue("$control covers the picture: $bounds over $video", bounds.top >= video.bottom - 1)
            }
            press("Fullscreen")
            eventually("fullscreen") { has("Leave fullscreen") }
            scenario.onActivity { assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE, it.requestedOrientation) }
            press("Leave fullscreen")
            eventually("back on the item") { has("Fullscreen") }
            scenario.onActivity { assertEquals(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, it.requestedOrientation) }
        }
    }

    @Test fun `a picture opens in fullscreen and closes again`() {
        connect()
        ActivityScenario.launch(MainActivity::class.java).use {
            waitFor("Greatest Toots")
            tap("The charge of Sir Snail").performSemanticsAction(SemanticsActions.OnClick)
            waitFor("Share link")
            press("Fullscreen")
            eventually("fullscreen") { has("Leave fullscreen") }
            picture("17-fullscreen-picture")
            assertTrue(compose.onAllNodesWithText("Share link").fetchSemanticsNodes().isEmpty())
            press("Leave fullscreen")
            waitFor("Share link")
        }
    }

    @Test fun `a sound plays and pauses from its card, without opening it`() {
        connect()
        val service = service!!
        ActivityScenario.launch(MainActivity::class.java).use {
            onlyKind("Sounds", "Victory fanfare")
            eventually("the library reached the service") {
                runCatching { press("Play Victory fanfare") }
                has("Pause Victory fanfare")
            }
            picture("18-sound-playing")
            val player = service.sessions.single().player
            assertTrue(player.playWhenReady)
            assertEquals("Victory fanfare", player.mediaMetadata.title.toString())
            assertTrue("still in the library", compose.onAllNodesWithText("Share link").fetchSemanticsNodes().isEmpty())
            press("Pause Victory fanfare")
            eventually("paused") { has("Play Victory fanfare") }
            assertFalse(player.playWhenReady)
        }
    }

    @Test fun `a soundboard is built, arranged by button and by dragging, and played`() {
        connect()
        val api = app.api!!
        api.boards()!!.filter { it.name == "Test board" }.forEach { api.deleteBoard(it.id) }
        val board = api.createBoard("Test board")
        val sounds = api.items(kind = "audio")
        val (first, second, third) = sounds.take(3)
        fun onServer() = api.board(board.id).sounds.map { it.title }
        try {
            ActivityScenario.launch(MainActivity::class.java).use {
                waitFor("Greatest Toots")
                press("More")                                      // the menu next to refresh holds the soundboards and the people
                waitFor("Soundboards")
                tap("Soundboards").performSemanticsAction(SemanticsActions.OnClick)
                waitFor("Test board")
                tap("Test board").performSemanticsAction(SemanticsActions.OnClick)
                waitFor("This soundboard is empty.")
                tap("Add sounds").performSemanticsAction(SemanticsActions.OnClick)
                for (sound in listOf(first, second, third)) {
                    eventually("${sound.title} is offered") { has("Add ${sound.title}") }
                    press("Add ${sound.title}")
                    eventually("${sound.title} is on the board") { has("Remove ${sound.title}") }
                }
                eventually("the server has all three") { onServer() == listOf(first.title, second.title, third.title) }

                press("Move ${first.title} down")
                eventually("moved by button") { onServer() == listOf(second.title, first.title, third.title) }

                // drag the last one to the top
                described("Drag ${third.title}").performTouchInput {
                    down(center)
                    repeat(20) { moveBy(Offset(0f, -height / 5f * 1f)) ; advanceEventTime(20) }
                    up()
                }
                eventually("moved by dragging") { onServer() == listOf(third.title, second.title, first.title) }
                picture("19-board-edit")

                press("Done")
                eventually("the pads are back") { has("Play ${second.title}") }
                press("Play ${second.title}")
                eventually("it sounds") { has("Stop ${second.title}") }
                picture("20-board")
                val player = service!!.sessions.single().player
                assertEquals(second.title, player.mediaMetadata.title.toString())
                press("Stop ${second.title}")
                eventually("it stopped") { has("Play ${second.title}") }
                assertFalse(player.playWhenReady)
            }
        } finally {
            api.deleteBoard(board.id)
        }
    }

    @Test fun `a sound's own page has the big button`() {
        connect()
        ActivityScenario.launch(MainActivity::class.java).use {
            onlyKind("Sounds", "Victory fanfare")
            tap("Victory fanfare").performSemanticsAction(SemanticsActions.OnClick)
            waitFor("Share link")
            eventually("the page reached the service") { runCatching { press("Play Victory fanfare") }; has("Pause Victory fanfare") }
            picture("21-sound-page")
            assertTrue(service!!.sessions.single().player.playWhenReady)
        }
    }

    @Test fun `a GIF's card loads the moving picture, not only the still one`() {
        connect()
        val asked = Collections.synchronizedList(mutableListOf<String>())
        val watching = app.api!!.http.newBuilder().addInterceptor { chain -> asked.add(chain.request().url.encodedPath); chain.proceed(chain.request()) }.build()
        Coil.setImageLoader(ImageLoader.Builder(app).okHttpClient(watching).respectCacheHeaders(false).allowHardware(false).build())
        ActivityScenario.launch(MainActivity::class.java).use {
            onlyKind("GIFs", "Full speed!")
            eventually("the GIF itself is fetched") { asked.any { it.startsWith("/media/") } }
        }
    }

    @Test fun `the library lists the items and opens one`() {
        connect()
        ActivityScenario.launch(MainActivity::class.java).use {
            waitFor("Greatest Toots")
            picture("2-library")
            tap("The charge of Sir Snail").performSemanticsAction(SemanticsActions.OnClick)
            waitFor("Share link")
            picture("3-item")
        }
    }

    private var service: PlaybackService? = null

    @After fun stopService() {
        service?.onDestroy()
        service = null
    }

    /** The playback service, started the way Android would when a screen binds to it. */
    private fun startPlaybackService(): PlaybackService {
        val service = Robolectric.buildService(PlaybackService::class.java).create().get()
        val name = ComponentName(app, PlaybackService::class.java)
        shadowOf(app).setComponentNameAndServiceForBindService(name, service.onBind(Intent(MediaSessionService.SERVICE_INTERFACE).setComponent(name)))
        return service
    }

    private fun eventually(what: String, check: () -> Boolean) {
        val end = System.currentTimeMillis() + 15_000
        while (System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idle()
            compose.mainClock.advanceTimeBy(500)
            if (check()) return
            Thread.sleep(50)
        }
        throw AssertionError("never happened: $what")
    }

    @Test fun `an album plays the tapped track, and goes on after the screen is gone`() {
        connect()
        val service = service!!
        val track = { compose.onNode(hasText("March of the Snails") and isSelectable()) }
        ActivityScenario.launch(MainActivity::class.java).use {
            waitFor("Greatest Toots")
            tap("Greatest Toots").performSemanticsAction(SemanticsActions.OnClick)
            waitFor("March of the Snails")
            waitFor("The Royal Kazoo Ensemble")
            eventually("the screen reached the service") { runCatching { track().assertIsEnabled() }.isSuccess }
            track().assertIsNotSelected()                          // opening an album starts nothing
            track().performSemanticsAction(SemanticsActions.OnClick)
            eventually("the track is marked") { runCatching { track().assertIsSelected() }.isSuccess }
            picture("7-album")
        }
        shadowOf(Looper.getMainLooper()).idle()
        val player = service.sessions.single().player            // the screen is closed now
        assertEquals(5, player.mediaItemCount)
        assertEquals(1, player.currentMediaItemIndex)
        assertTrue(player.playWhenReady)
        assertEquals("March of the Snails", player.mediaMetadata.title.toString())
        assertEquals("The Royal Kazoo Ensemble", player.mediaMetadata.artist.toString())
    }

    @Test fun `a shared text is saved to the library`() {
        connect()
        val passage = "Hear ye, hear ye: from today every Monday is cancelled. (app test)"
        val share = Intent(app, ShareActivity::class.java).setAction(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, passage)
        ActivityScenario.launch<ShareActivity>(share).use {
            waitFor("Text: saved as a card picture")
            waitFor("#snail")                      // the suggestions have arrived and the layout has settled
            picture("4-clip")
            tap("Save to Drollery").performSemanticsAction(SemanticsActions.OnClick)
            waitFor("Saved to Drollery")
            picture("5-saved")
        }
        val api = app.api!!
        val made = api.items("cancelled app test").single { it.description == passage }
        api.delete(made.id)
    }

    @Test fun `a shared link shows where it will go`() {
        connect()
        val share = Intent(app, ShareActivity::class.java).setAction(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, "https://youtu.be/dQw4w9WgXcQ").putExtra(Intent.EXTRA_SUBJECT, "A song worth keeping")
        ActivityScenario.launch<ShareActivity>(share).use {
            waitFor("Link: Drollery downloads it")
            picture("6-link")
        }
    }

    @Test fun `sharing before setup says what to do`() {
        val share = Intent(app, ShareActivity::class.java).setAction(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "hi")
        ActivityScenario.launch<ShareActivity>(share).use { waitFor("connect it to your server first") }
    }
}
