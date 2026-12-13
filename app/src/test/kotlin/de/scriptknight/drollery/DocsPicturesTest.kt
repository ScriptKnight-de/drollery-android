package de.scriptknight.drollery

import android.content.ComponentName
import android.content.Intent
import android.os.Looper
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.media3.session.MediaSessionService
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import coil.Coil
import coil.ImageLoader
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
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
 * The pictures for the README, written to app/build/screens/docs-*.png. Runs only with DROLLERY_DOCS_PICTURES set, against
 * the demo library (it opens items by their made-up titles). The soundboards it makes are removed again.
 * A page with a video on it is not among them: the JVM cannot draw the video surface.
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h851dp-420dpi")
class DocsPicturesTest {
    @get:Rule val compose = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<DrolleryApp>()
    private val url = System.getenv("DROLLERY_TEST_URL").orEmpty()
    private val key = System.getenv("DROLLERY_TEST_KEY").orEmpty()
    private var service: PlaybackService? = null

    private fun connect() {
        assumeTrue("pictures not asked for", System.getenv("DROLLERY_DOCS_PICTURES") != null && url.isNotEmpty() && key.isNotEmpty())
        app.connect(url, key)
        service = Robolectric.buildService(PlaybackService::class.java).create().get()
        val name = ComponentName(app, PlaybackService::class.java)
        shadowOf(app).setComponentNameAndServiceForBindService(name, service!!.onBind(Intent(MediaSessionService.SERVICE_INTERFACE).setComponent(name)))
        Coil.setImageLoader(ImageLoader.Builder(app).okHttpClient(app.api!!.http).respectCacheHeaders(false).allowHardware(false).build())
    }

    @After fun stop() {
        service?.onDestroy()
        service = null
    }

    private fun settle(times: Int) = repeat(times) { shadowOf(Looper.getMainLooper()).idle(); compose.mainClock.advanceTimeBy(100); Thread.sleep(60) }

    /** The whole screen, so that menus, dialogs and sheets are on it. */
    private fun picture(name: String) {
        settle(30)
        captureScreenRoboImage("build/screens/docs-$name.png")
    }

    private fun eventually(what: String, check: () -> Boolean) {
        val end = System.currentTimeMillis() + 15_000
        while (System.currentTimeMillis() < end) {
            settle(1)
            compose.mainClock.advanceTimeBy(400)
            if (check()) return
        }
        captureScreenRoboImage("build/screens/failed.png")
        throw AssertionError("never happened: $what")
    }

    private fun waitFor(text: String) = eventually("\"$text\" appears") { compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
    private fun waitForIcon(text: String) = eventually("\"$text\" appears") { compose.onAllNodesWithContentDescription(text).fetchSemanticsNodes().isNotEmpty() }
    private fun node(text: String) = compose.onAllNodes(hasText(text) and hasClickAction()).onFirst()
    private fun click(text: String) { node(text).performSemanticsAction(SemanticsActions.OnClick); settle(2) }
    private fun press(text: String) { compose.onNodeWithContentDescription(text).performSemanticsAction(SemanticsActions.OnClick); settle(2) }
    private fun scrollTo(text: String) { compose.onAllNodesWithText(text).onFirst().performScrollTo(); settle(2) }
    private fun type(label: String, text: String) = compose.onAllNodes(hasText(label) and hasSetTextAction()).onFirst().performTextInput(text)

    private fun library(run: () -> Unit) {
        connect()
        ActivityScenario.launch(MainActivity::class.java).use {
            waitFor("Greatest Toots")
            run()
        }
    }

    private fun open(filter: String, title: String) {
        click(filter)
        waitFor(title)
        click(title)
        waitFor("Share link")
    }

    @Test fun `the plus button`() = library {
        press("Clip something")
        waitFor("Take a photo")
        picture("add")
    }

    @Test fun `several cards picked`() = library {
        node("The charge of Sir Snail").performSemanticsAction(SemanticsActions.OnLongClick)
        waitFor("1 selected")
        for (title in listOf("My savings account", "Full speed!")) click(title)
        waitFor("3 selected")
        picture("select")
    }

    @Test fun `people and their form`() = library {
        press("More")
        waitFor("Soundboards")
        picture("menu")
        click("People")
        waitFor("Merlina the Wise")
        click("Sir Snail")
        waitFor("Shellington")
        picture("people")
    }

    @Test fun `soundboards`() = library {
        val api = app.api!!
        val sounds = api.items(kind = "audio").associateBy { it.title }
        fun board(name: String, vararg titles: String) = api.createBoard(name).also { api.changeBoard(it.id, sounds = titles.map { t -> sounds.getValue(t).id }) }
        val made = listOf(
            board("Office party", "Victory fanfare", "Sad trombone", "Drum roll", "Boing", "Coin pickup", "Laser pew"),
            board("Game night", "Coin pickup", "Laser pew", "Victory fanfare"),
        )
        try {
            press("More")
            waitFor("Soundboards")
            click("Soundboards")
            waitFor("Game night")
            picture("boards")
            click("Office party")
            waitForIcon("Play Drum roll")
            press("Play Drum roll")
            waitForIcon("Stop Drum roll")
            picture("board")
        } finally {
            made.forEach { api.deleteBoard(it.id) }
        }
    }

    @Test fun `open links and a new one`() = library {
        val api = app.api!!
        val item = api.items("The charge of Sir Snail").first { it.title == "The charge of Sir Snail" }
        val before = api.shares(item.id).map { it.id }.toSet()
        api.share(item.id, 7 * 86400)                // a second link beside the demo's own, taken away again below
        try {
            open("Images", item.title)
            waitFor("Open links")
            scrollTo("Details")                      // the heading under the list, so the whole list is in view
            picture("links")
            scrollTo("Share link")
            click("Share link")
            waitFor("How long should the link work?")
            picture("share")
        } finally {
            api.shares(item.id).filter { it.id !in before }.forEach { api.revoke(it.id) }
        }
    }

    @Test fun `tags, people and tasks of an item`() = library {
        open("Images", "Wizard on a Monday")
        waitFor("Merlina the Wise")
        scrollTo("Tasks")
        picture("tags")
    }

    @Test fun `cutting a sound`() = library {
        open("Sounds", "Sad trombone")
        click("More")
        click("Cut")
        waitFor("Start here")
        picture("cut")
    }

    @Test fun `choosing the card image`() = library {
        open("Images", "Best signal in the kingdom")
        click("More")
        click("Card image")
        waitFor("Use my own picture")
        settle(20)
        picture("card")
    }

    @Test fun `saving a text with its details`() {
        connect()
        val share = Intent(app, ShareActivity::class.java).setAction(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, "Hear ye, hear ye: from today every Monday is cancelled.")
        ActivityScenario.launch<ShareActivity>(share).use {
            waitFor("#snail")
            type("Title", "Royal decree")
            type("Tags (separated by spaces)", "royal monday ")
            click("Add description and people")
            waitFor("Merlina the Wise")
            type("Description", "To be read aloud in the office.")
            click("The Royal Court")
            picture("details")
        }
    }

    @Test fun `picking from a shared page`() {
        connect()
        // a stand-in web page showing pictures of the demo library
        val api = app.api!!
        val pictures = api.items(kind = "image").take(6).mapNotNull { item ->
            item.cardUrl?.let { card -> item.title to api.http.newCall(okhttp3.Request.Builder().url(api.absolute(card)).build()).execute().use { it.body!!.bytes() } }
        }
        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                if (path == "/gallery") return MockResponse().setHeader("Content-Type", "text/html")
                    .setBody("<title>Doodles of the week</title>" + pictures.indices.joinToString("") { "<img src=\"/$it.jpg\" alt=\"${pictures[it].first}\">" })
                val index = path.removePrefix("/").removeSuffix(".jpg").toIntOrNull() ?: return MockResponse().setResponseCode(404)
                return MockResponse().setHeader("Content-Type", "image/jpeg").setBody(Buffer().write(pictures[index].second))
            }
        }
        server.start()
        try {
            val share = Intent(app, ShareActivity::class.java).setAction(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, server.url("/gallery").toString())
            ActivityScenario.launch<ShareActivity>(share).use {
                waitForIcon("Image: ${pictures[0].first}")
                for (i in listOf(0, 2)) press("Image: ${pictures[i].first}")
                waitFor("Save 2 selected")
                // moves the stand-in page's local address out of the picture
                compose.onNode(hasScrollAction()).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 300f) }
                picture("pick")
            }
        } finally {
            server.shutdown()
        }
    }
}
