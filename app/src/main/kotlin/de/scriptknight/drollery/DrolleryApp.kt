package de.scriptknight.drollery

import android.app.Application
import android.content.Context
import android.os.Build
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import de.scriptknight.drollery.core.Drollery

/** The server address and key, kept in the app's private storage (which is excluded from backups). */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    val server: String get() = prefs.getString("server", "").orEmpty()
    val key: String get() = prefs.getString("key", "").orEmpty()
    val configured: Boolean get() = server.isNotEmpty() && key.isNotEmpty()
    fun save(server: String, key: String) = prefs.edit().putString("server", server).putString("key", key).apply()
    fun clear() = prefs.edit().clear().apply()
}

class DrolleryApp : Application(), ImageLoaderFactory {
    lateinit var settings: Settings
        private set
    lateinit var looks: LookStore
        private set
    private var cached: Drollery? = null

    override fun attachBaseContext(base: Context) = super.attachBaseContext(Language.wrap(base))

    override fun onCreate() {
        super.onCreate()
        settings = Settings(this)
        looks = LookStore(this)
    }

    /** The connection to the configured server, or null before setup. */
    val api: Drollery?
        get() {
            if (!settings.configured) return null
            return cached ?: Drollery(settings.server, settings.key).also { cached = it }
        }

    fun connect(server: String, key: String) {
        settings.save(server, key)
        cached = null
        coil.Coil.setImageLoader(newImageLoader())
    }

    fun disconnect() {
        stopService(android.content.Intent(this, PlaybackService::class.java))      // nothing keeps playing from a server we left
        coil.Coil.imageLoader(this).memoryCache?.clear()
        settings.clear()
        cached = null
        cacheDir.deleteRecursively()
    }

    /** Pictures are loaded with the same client as everything else, so the key goes along (to our server only). */
    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .apply { api?.let { okHttpClient(it.http) } }
        .components { add(if (Build.VERSION.SDK_INT >= 28) ImageDecoderDecoder.Factory() else GifDecoder.Factory()) }
        .respectCacheHeaders(false)
        .crossfade(true)
        .build()
}

val Context.drollery: DrolleryApp get() = applicationContext as DrolleryApp
