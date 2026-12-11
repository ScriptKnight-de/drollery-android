package de.scriptknight.drollery

import android.content.ComponentName
import android.content.Intent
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

    @Test fun `first start asks for the server`() {
        ActivityScenario.launch(MainActivity::class.java).use {
            waitFor("Connect your Drollery")
            picture("1-setup")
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
        val service = startPlaybackService()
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
        service.onDestroy()
    }

    @Test fun `a shared text is saved to the library`() {
        connect()
        val passage = "Hear ye, hear ye: from today every Monday is cancelled. (app test)"
        val share = Intent(app, ShareActivity::class.java).setAction(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, passage)
        ActivityScenario.launch<ShareActivity>(share).use {
            waitFor("Text: saved as a card picture")
            waitFor("People")                      // the suggestions have arrived and the layout has settled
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
