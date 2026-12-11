package de.scriptknight.drollery

import android.content.Intent
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import de.scriptknight.drollery.ui.Draft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SharedIntentTest {
    private val context = ApplicationProvider.getApplicationContext<DrolleryApp>()
    private fun send() = Intent(Intent.ACTION_SEND).setType("text/plain")

    @Test fun `a shared link and its subject`() {
        val draft = draftFrom(context, send().putExtra(Intent.EXTRA_TEXT, "https://youtu.be/dQw4w9WgXcQ?si=x").putExtra(Intent.EXTRA_SUBJECT, "A song"))
        assertEquals(Draft.Link("https://www.youtube.com/watch?v=dQw4w9WgXcQ", "A song"), draft)
    }

    @Test fun `selected text`() {
        val draft = draftFrom(context, Intent(Intent.ACTION_PROCESS_TEXT).putExtra(Intent.EXTRA_PROCESS_TEXT, "Hear ye"))
        assertEquals(Draft.Text("Hear ye"), draft)
    }

    @Test fun `a file from another app`() {
        val draft = draftFrom(context, send().setType("image/png").putExtra(Intent.EXTRA_STREAM, Uri.parse("content://other.app/pictures/cat.png")))
        assertTrue(draft is Draft.Files && draft.files.single().name == "cat.png")
    }

    @Test fun `a file address that could reach this app's own files is refused`() {
        val sneaky = Uri.parse("file:///data/data/de.scriptknight.drollery/shared_prefs/settings.xml")
        assertNull(draftFrom(context, send().putExtra(Intent.EXTRA_STREAM, sneaky)))
    }

    @Test fun `nothing to save`() {
        assertNull(draftFrom(context, send()))
        assertNull(draftFrom(context, Intent(Intent.ACTION_VIEW)))
    }
}
