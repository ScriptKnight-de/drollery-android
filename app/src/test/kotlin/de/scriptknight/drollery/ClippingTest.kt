package de.scriptknight.drollery

import android.content.ComponentName
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Looper
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.media3.session.MediaSessionService
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import coil.Coil
import coil.ImageLoader
import com.github.takahirom.roborazzi.captureRoboImage
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.util.Collections

/** Clipping, against a stand-in for both a web page and a Drollery server, so it needs no network. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h851dp-420dpi")
class ClippingTest {
    @get:Rule val compose = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<DrolleryApp>()
    private val ingested: MutableList<JSONObject> = Collections.synchronizedList(mutableListOf())
    private val server = MockWebServer()

    private fun png(color: Int): Buffer {
        val bitmap = Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
        return Buffer().write(ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray())
    }

    @Before fun start() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                return when {
                    path.startsWith("/api/v1/ingest") -> {
                        ingested.add(JSONObject(request.body.readUtf8()))
                        MockResponse().setResponseCode(202).setBody("""{"job_id":1}""")
                    }
                    path.startsWith("/api/v1/") -> MockResponse().setBody("[]")
                    path == "/page" -> MockResponse().setHeader("Content-Type", "text/html").setBody(
                        """<title>Cats</title><img src="/red.png" alt="Red cat"><img src="/green.png" alt="Green cat">
                           <img src="/blue.png" alt="Blue cat"><video src="/nap.mp4"></video>""",
                    )
                    path.endsWith(".png") -> MockResponse().setHeader("Content-Type", "image/png").setBody(
                        png(if ("red" in path) Color.RED else if ("green" in path) Color.GREEN else Color.BLUE),
                    )
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }
        server.start()
        app.connect(server.url("/").toString().trimEnd('/'), "drl_test")
        Coil.setImageLoader(ImageLoader.Builder(app).allowHardware(false).build())
    }

    private var service: PlaybackService? = null

    @After fun stop() {
        service?.onDestroy()
        server.shutdown()
    }

    private fun eventually(what: String, check: () -> Boolean) {
        val end = System.currentTimeMillis() + 15_000
        while (System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idle()
            compose.mainClock.advanceTimeBy(500)
            if (check()) return
            Thread.sleep(50)
        }
        runCatching { compose.onRoot().captureRoboImage("build/screens/failed.png") }
        throw AssertionError("never happened: $what")
    }

    private fun waitFor(text: String) = eventually("\"$text\" appears") { compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
    private fun tap(text: String) = compose.onAllNodes(hasText(text) and hasClickAction()).onFirst()
    private fun picture(name: String) {
        repeat(30) { shadowOf(Looper.getMainLooper()).idle(); compose.mainClock.advanceTimeBy(100); Thread.sleep(60) }
        compose.onRoot().captureRoboImage("build/screens/$name.png")
    }
    private fun share(intent: Intent) = ActivityScenario.launch<ShareActivity>(intent.setClass(app, ShareActivity::class.java))

    @Test fun `a shared page offers its pictures, and only the picked ones are saved`() {
        val page = server.url("/page").toString()
        share(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, page)).use {
            waitFor("On this page")
            eventually("the assets are listed") { compose.onAllNodesWithContentDescription("Image: Red cat").fetchSemanticsNodes().isNotEmpty() }
            waitFor("Save link")                                          // nothing picked yet
            for (name in listOf("Image: Red cat", "Image: Blue cat")) compose.onNodeWithContentDescription(name).performSemanticsAction(SemanticsActions.OnClick)
            waitFor("Save 2 selected")
            picture("14-pick")
            tap("Save 2 selected").performSemanticsAction(SemanticsActions.OnClick)
            waitFor("2 sent")
        }
        assertEquals(listOf("red.png", "blue.png"), ingested.map { it.getString("url").substringAfterLast('/') })
        assertEquals(setOf(page), ingested.map { it.getString("referer") }.toSet())
    }

    @Test fun `with nothing picked the link itself is saved`() {
        val page = server.url("/page").toString()
        share(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, page)).use {
            eventually("the assets are listed") { compose.onAllNodesWithContentDescription("Image: Red cat").fetchSemanticsNodes().isNotEmpty() }
            tap("Save link").performSemanticsAction(SemanticsActions.OnClick)
            waitFor("Drollery is downloading it")
        }
        assertEquals(page, ingested.single().getString("url"))
    }

    private fun files(vararg names: String) = Intent(Intent.ACTION_SEND_MULTIPLE).setType("*/*")
        .putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(names.map { Uri.parse("content://other.app/files/$it") }))

    @Test fun `a file that does not fit is said so before saving`() {
        share(files("report.pdf")).use {
            waitFor("This cannot be added")
            waitFor("report.pdf")
            picture("15-unfit")
            tap("Save to Drollery").assertIsNotEnabled()
        }
    }

    @Test fun `among good files the unfit ones are named and left out`() {
        share(files("cat.jpg", "drawing.svg", "dog.png")).use {
            waitFor("These are left out")
            waitFor("drawing.svg")
            waitFor("2 files")
        }
    }

    @Test fun `the plus button opens the ways to clip`() {
        // the library connects to the playback service as soon as it is shown
        service = Robolectric.buildService(PlaybackService::class.java).create().get()
        val name = ComponentName(app, PlaybackService::class.java)
        shadowOf(app).setComponentNameAndServiceForBindService(name, service!!.onBind(Intent(MediaSessionService.SERVICE_INTERFACE).setComponent(name)))
        ActivityScenario.launch(MainActivity::class.java).use {
            eventually("the library is there") { compose.onAllNodesWithContentDescription("Clip something").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithContentDescription("Clip something").performSemanticsAction(SemanticsActions.OnClick)
            waitFor("Paste from clipboard")
            waitFor("Take a photo")
        }
    }
}
