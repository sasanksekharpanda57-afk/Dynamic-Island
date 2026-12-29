package com.harshit.dynamicisland.feature.media

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.session.MediaController
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.KeyEvent
import androidx.compose.runtime.Immutable
import com.harshit.dynamicisland.engine.ActivityContent
import com.harshit.dynamicisland.engine.ActivityKind
import com.harshit.dynamicisland.engine.IslandActivity
import com.harshit.dynamicisland.engine.IslandController
import com.harshit.dynamicisland.engine.MediaActionBridge
import com.harshit.dynamicisland.engine.MediaPayload
import com.harshit.dynamicisland.feature.common.AppLaunchHelper

/**
 * Modular extension that pins the last Brave Browser ([BRAVE_PACKAGE_NAME]) media card on the
 * island when Brave pauses or dismisses its media notification, until manually dismissed or
 * another media app takes over.
 */
object BraveMediaPinCache {
    private const val TAG = "BraveMediaPinCache"
    const val BRAVE_PACKAGE_NAME = "com.brave.browser"
    private const val BRAVE_DEFAULT_LABEL = "Brave"

    @Immutable
    data class CachedBraveMedia(
        val title: String,
        val artist: String,
        val album: String,
        val packageName: String = BRAVE_PACKAGE_NAME,
        val appName: String = BRAVE_DEFAULT_LABEL,
        val albumArt: Bitmap? = null,
        val ambientArt: Bitmap? = null,
        val appIcon: Bitmap? = null,
        val primaryAccent: Int? = null,
        val secondaryAccent: Int? = null,
        val durationMs: Long = 0L,
        val positionMs: Long = 0L,
        val launchIntent: PendingIntent? = null,
        val cachedAtElapsedMs: Long = 0L
    )

    @Volatile
    private var appContext: Context? = null

    @Volatile
    var cached: CachedBraveMedia? = null
        private set

    @Volatile
    var lastController: MediaController? = null
        private set

    @Volatile
    var isPinnedActive: Boolean = false

    private val mainHandler by lazy(LazyThreadSafetyMode.NONE) { Handler(Looper.getMainLooper()) }

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun hasCached(): Boolean = cached != null

    fun isPinnedCardDisplayed(packageName: String?): Boolean {
        return isPinnedActive &&
            MediaActionBridge.activeController == null &&
            packageName == BRAVE_PACKAGE_NAME
    }

    fun capture(
        controller: MediaController?,
        title: String,
        artist: String,
        album: String,
        appName: String,
        albumArt: Bitmap?,
        ambientArt: Bitmap?,
        appIcon: Bitmap?,
        primaryAccent: Int?,
        secondaryAccent: Int?,
        durationMs: Long,
        positionMs: Long,
        launchIntent: PendingIntent?
    ) {
        if (title.isBlank()) return
        lastController = controller
        cached = CachedBraveMedia(
            title = title,
            artist = artist,
            album = album,
            packageName = BRAVE_PACKAGE_NAME,
            appName = appName.ifBlank { BRAVE_DEFAULT_LABEL },
            albumArt = albumArt?.takeIf { !it.isRecycled },
            ambientArt = ambientArt?.takeIf { !it.isRecycled },
            appIcon = appIcon?.takeIf { !it.isRecycled },
            primaryAccent = primaryAccent,
            secondaryAccent = secondaryAccent,
            durationMs = durationMs.coerceAtLeast(0L),
            positionMs = positionMs.coerceAtLeast(0L),
            launchIntent = launchIntent,
            cachedAtElapsedMs = SystemClock.elapsedRealtime()
        )
        isPinnedActive = false
    }

    fun shouldPinOnClear(enabled: Boolean, activePkg: String?, hasCached: Boolean): Boolean {
        if (!enabled || !hasCached) return false
        return activePkg == null || activePkg == BRAVE_PACKAGE_NAME
    }

    fun shouldClearForNewPackage(newPkg: String?): Boolean {
        return !newPkg.isNullOrBlank() && newPkg != BRAVE_PACKAGE_NAME
    }

    fun onOtherMediaAppActive(newPkg: String?) {
        if (shouldClearForNewPackage(newPkg)) {
            clear()
        }
    }

    fun onFeatureDisabled() {
        val wasPinned = isPinnedActive
        clear()
        if (wasPinned && MediaActionBridge.activeController == null) {
            IslandController.getDefault().dismissActivity(MediaSessionTracker.MEDIA_ACTIVITY_ID)
        }
    }

    fun clear() {
        cached = null
        lastController = null
        isPinnedActive = false
    }

    fun buildPinnedActivity(entry: CachedBraveMedia): IslandActivity {
        val safeAlbumArt = entry.albumArt?.takeIf { !it.isRecycled }
        val safeAmbientArt = entry.ambientArt?.takeIf { !it.isRecycled }
        val safeAppIcon = entry.appIcon?.takeIf { !it.isRecycled }
        val payload = MediaPayload(
            title = entry.title,
            artist = entry.artist,
            album = entry.album,
            packageName = entry.packageName,
            appName = entry.appName,
            albumArt = safeAlbumArt,
            ambientArt = safeAmbientArt,
            appIcon = safeAppIcon,
            accentColorArgb = entry.primaryAccent,
            secondaryAccentArgb = entry.secondaryAccent,
            isPlaying = false,
            positionMs = entry.positionMs,
            durationMs = entry.durationMs,
            playbackSpeed = 0f,
            lastUpdateElapsedMs = SystemClock.elapsedRealtime(),
            canSeek = false,
            canSkipNext = false,
            canSkipPrevious = false,
            sessionActivity = entry.launchIntent
        )
        return IslandActivity(
            id = MediaSessionTracker.MEDIA_ACTIVITY_ID,
            kind = ActivityKind.MEDIA,
            persistent = true,
            content = ActivityContent(
                title = entry.title,
                subtitle = entry.artist,
                isPlaying = false,
                appName = entry.appName,
                packageName = entry.packageName,
                contentIntent = entry.launchIntent,
                accentColorArgb = entry.primaryAccent,
                mediaPayload = payload
            )
        )
    }

    /**
     * Attempts to resume Brave playback in order:
     * 1. Stored [MediaController.getTransportControls]`.play()`.
     * 2. Targeted `KEYCODE_MEDIA_PLAY` broadcast scoped strictly to `com.brave.browser`.
     * 3. Smooth fallback launch of Brave so playback resumes even after the session was killed.
     */
    fun resumeBravePlayback(context: Context? = appContext): Boolean {
        val ctx = context ?: appContext
        val entry = cached
        val storedController = lastController
        var transportPlayAccepted = false

        if (storedController != null) {
            try {
                val state = storedController.playbackState?.state
                storedController.transportControls.play()
                transportPlayAccepted = state != null &&
                    state != PlaybackState.STATE_NONE &&
                    state != PlaybackState.STATE_ERROR
            } catch (t: Throwable) {
                Log.w(TAG, "Stored Brave MediaController play failed (session likely killed): ${t.message}")
            }
        }

        if (transportPlayAccepted) {
            // Confirm within 650ms that Brave actually revived its session; otherwise fall back smoothly.
            if (ctx != null) {
                mainHandler.postDelayed({
                    val active = MediaActionBridge.activeController
                    val playingNow = active?.packageName == BRAVE_PACKAGE_NAME &&
                        active.playbackState?.state == PlaybackState.STATE_PLAYING
                    if (!playingNow && isPinnedActive) {
                        dispatchTargetedMediaPlay(ctx)
                    }
                }, 650L)
            }
            return true
        }

        if (ctx != null) {
            val dispatched = dispatchTargetedMediaPlay(ctx)
            // If Brave's session was completely killed, also wake/open Brave cleanly so user isn't stuck.
            mainHandler.postDelayed({
                val active = MediaActionBridge.activeController
                val aliveNow = active?.packageName == BRAVE_PACKAGE_NAME &&
                    active.playbackState?.state == PlaybackState.STATE_PLAYING
                if (!aliveNow && isPinnedActive) {
                    AppLaunchHelper.launchApp(ctx, entry?.launchIntent, BRAVE_PACKAGE_NAME)
                }
            }, 450L)
            return dispatched
        }
        return false
    }

    fun dispatchTargetedMediaPlay(context: Context): Boolean {
        return try {
            val now = SystemClock.uptimeMillis()
            val downIntent = Intent(Intent.ACTION_MEDIA_BUTTON).apply {
                setPackage(BRAVE_PACKAGE_NAME)
                putExtra(
                    Intent.EXTRA_KEY_EVENT,
                    KeyEvent(now, now, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY, 0)
                )
            }
            val upIntent = Intent(Intent.ACTION_MEDIA_BUTTON).apply {
                setPackage(BRAVE_PACKAGE_NAME)
                putExtra(
                    Intent.EXTRA_KEY_EVENT,
                    KeyEvent(now, now, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PLAY, 0)
                )
            }
            context.sendOrderedBroadcast(downIntent, null)
            context.sendOrderedBroadcast(upIntent, null)
            true
        } catch (t: Throwable) {
            Log.w(TAG, "Targeted KEYCODE_MEDIA_PLAY broadcast failed: ${t.message}")
            false
        }
    }
}
