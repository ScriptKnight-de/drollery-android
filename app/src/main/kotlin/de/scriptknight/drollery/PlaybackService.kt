package de.scriptknight.drollery

import android.os.Build
import android.os.Process
import android.app.PendingIntent
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSourceBitmapLoader
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.CacheBitmapLoader
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import okhttp3.Call
import okhttp3.OkHttpClient
import java.util.concurrent.Executors

/**
 * What may be played: only what this app asks for, and only from the connected server. The result carries the address
 * again, which is dropped on the way from a screen to the service. Null means refused.
 */
fun playable(items: List<MediaItem>, server: String, fromThisApp: Boolean): List<MediaItem>? {
    if (!fromThisApp || server.isEmpty() || items.any { !it.mediaId.startsWith("$server/") }) return null
    return items.map { it.buildUpon().setUri(it.mediaId).build() }
}

/** The name Android before 9 gives a caller it cannot identify (MediaSessionManager.RemoteUserInfo.LEGACY_CONTROLLER). */
private const val UNKNOWN_CALLER = "android.media.session.MediaController"

/**
 * Who may connect to the player, and so see what plays and control it: this app, what Android itself trusts with media
 * (lock screen, headset, watch) and the media notification. Before Android 9 the system cannot always say who is calling.
 */
fun admitted(own: Boolean, trusted: Boolean, notification: Boolean, caller: String, sdk: Int): Boolean =
    own || trusted || notification || (sdk < 28 && caller == UNKNOWN_CALLER)

/**
 * Plays albums, audiobooks and sounds independently of any screen, so they go on when the app is left or the phone is
 * locked. Android shows the controls (notification, lock screen, headset buttons) from the media session.
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null
    private val pictures = Executors.newSingleThreadExecutor()

    override fun onCreate() {
        super.onCreate()
        // asked for at every request, so a changed server or key applies without restarting anything
        val calls = Call.Factory { request -> (drollery.api?.http ?: OkHttpClient()).newCall(request) }
        val data = OkHttpDataSource.Factory(calls)
        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(data))
            // pauses for a phone call or another player, and when the headphones are pulled out
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        session = MediaSession.Builder(this, player)
            .setSessionActivity(open)
            .setBitmapLoader(CacheBitmapLoader(DataSourceBitmapLoader(MoreExecutors.listeningDecorator(pictures), data)))      // the cover, fetched with the key
            .setCallback(object : MediaSession.Callback {
                override fun onConnect(mediaSession: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult =
                    if (admitted(
                            controller.uid == Process.myUid(), controller.isTrusted, mediaSession.isMediaNotificationController(controller),
                            controller.packageName, Build.VERSION.SDK_INT,
                        )
                    ) super.onConnect(mediaSession, controller) else MediaSession.ConnectionResult.reject()

                override fun onAddMediaItems(
                    mediaSession: MediaSession,
                    controller: MediaSession.ControllerInfo,
                    mediaItems: MutableList<MediaItem>,
                ): ListenableFuture<MutableList<MediaItem>> {
                    val allowed = playable(mediaItems, drollery.settings.server, controller.packageName == packageName)
                    return if (allowed != null) Futures.immediateFuture(allowed.toMutableList())
                    else Futures.immediateFailedFuture(UnsupportedOperationException())
                }
            })
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    /** Swiping the app away stops a paused player; one that is playing goes on. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = session?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        session?.run {
            player.release()
            release()
        }
        session = null
        pictures.shutdown()
        super.onDestroy()
    }
}
