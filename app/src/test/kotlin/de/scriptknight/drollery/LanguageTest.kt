package de.scriptknight.drollery

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

/** The app's language can be chosen apart from the phone's, and the choice is kept. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class LanguageTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test fun `without a choice the phone's language is used`() {
        Language.choose(context, Language.SYSTEM)
        assertSame(context, Language.wrap(context))
        assertEquals("Cancel", Language.wrap(context).getString(R.string.cancel))
    }

    @Test fun `a chosen language changes the texts, and is remembered`() {
        Language.choose(context, Language.GERMAN)
        assertEquals(Language.GERMAN, Language.chosen(context))
        assertEquals("Abbrechen", Language.wrap(context).getString(R.string.cancel))
        Language.choose(context, Language.ENGLISH)
        assertEquals("Cancel", Language.wrap(context).getString(R.string.cancel))
        Language.choose(context, Language.SYSTEM)
        Locale.setDefault(Locale.ENGLISH)
    }

    @Test fun `an unknown saved value means the phone's language`() {
        assertEquals(Language.SYSTEM, Language.of("klingon"))
        assertEquals(Language.GERMAN, Language.of("de"))
    }
}
