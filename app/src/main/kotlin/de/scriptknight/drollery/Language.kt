package de.scriptknight.drollery

import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import java.util.Locale

/** The language of the app: the phone's own, or one chosen here. The choice outlives disconnecting from a server. */
enum class Language(val tag: String) {
    SYSTEM(""), ENGLISH("en"), GERMAN("de");

    companion object {
        private const val FILE = "language"

        fun of(tag: String): Language = entries.firstOrNull { it.tag == tag } ?: SYSTEM

        fun chosen(context: Context): Language =
            of(context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString("tag", "").orEmpty())

        fun choose(context: Context, language: Language) {
            context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString("tag", language.tag).apply()
        }

        /** [base] with the chosen language's texts, dates and numbers; untouched when the phone's own language is chosen. */
        fun wrap(base: Context): Context {
            val language = chosen(base)
            if (language == SYSTEM) return base
            val locale = Locale.forLanguageTag(language.tag)
            Locale.setDefault(locale)
            val config = Configuration(base.resources.configuration).apply { setLocale(locale) }
            return base.createConfigurationContext(config)
        }
    }
}

/** The activity a composable lives in, however many wrappers the context has. */
fun Context.activity(): android.app.Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is android.app.Activity) return current
        current = current.baseContext
    }
    return null
}
