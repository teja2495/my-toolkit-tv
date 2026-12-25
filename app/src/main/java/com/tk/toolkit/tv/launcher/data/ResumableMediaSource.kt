package com.tk.toolkit.tv.launcher.data

import android.content.ComponentName
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.Immutable
import com.tk.toolkit.tv.core.MediaAccessService
import com.tk.toolkit.tv.core.ToolkitAccessibilityService
import com.tk.toolkit.tv.launcher.data.AppActions.appLaunchIntent
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The media an app was last playing. */
@Immutable
data class ResumableMedia(
    val packageName: String,
    val title: String?,
)

/**
 * Remembers the last media played in any app. Most apps end their media session as soon as they
 * leave the screen, so it's kept after that, until the app is force stopped or Toolkit restarts.
 * One instance per process, so it outlives the home screen. Needs [MediaAccessService] enabled.
 */
class ResumableMediaSource private constructor(private val context: Context) {

    private val manager = context.getSystemService(MediaSessionManager::class.java)
    private val audio = context.getSystemService(AudioManager::class.java)
    private val listener = ComponentName(context, MediaAccessService::class.java)
    private val handler = Handler(Looper.getMainLooper())

    private val _media = MutableStateFlow<ResumableMedia?>(null)
    val media: StateFlow<ResumableMedia?> = _media.asStateFlow()

    private var controllers: List<MediaController> = emptyList()
    private var listening = false

    private val sessionsChanged = MediaSessionManager.OnActiveSessionsChangedListener { track(it.orEmpty()) }
    private val callback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) = publish()
        override fun onMetadataChanged(metadata: MediaMetadata?) = publish()
        override fun onSessionDestroyed() = refresh()
    }

    /** Re-reads the sessions, and starts following them once access has been granted. */
    fun refresh() {
        _media.value?.let { if (isStopped(it.packageName)) _media.value = null }
        try {
            if (!listening) {
                manager.addOnActiveSessionsChangedListener(sessionsChanged, listener, handler)
                listening = true
            }
            track(manager.getActiveSessions(listener))
        } catch (_: SecurityException) {
            track(emptyList())
        }
    }

    /**
     * Plays [packageName]'s media once the app is back in front. Apps recreate their session
     * and can ignore play while reopening, so this asks again until it's playing. Some, like
     * YouTube, reopen paused and have no session until they play, so those get a key press.
     */
    suspend fun playWhenOpen(packageName: String) {
        val isYouTube = packageName == YOUTUBE
        var pressesLeft = if (isYouTube) YOUTUBE_PRESSES else 1
        repeat(PLAY_ATTEMPTS) { attempt ->
            delay(PLAY_RETRY_MS)
            val controller = controllers.firstOrNull { it.packageName == packageName }
            if (controller != null) {
                if (controller.playbackState?.state == PlaybackState.STATE_PLAYING) return
                controller.transportControls.play()
                return@repeat
            }
            if (audio.isMusicActive) return
            // Leave time for the player to reload first, and for each press to take effect.
            if (pressesLeft > 0 && attempt >= FIRST_PRESS_ATTEMPT && attempt % 2 == 0) {
                val pressed = ToolkitAccessibilityService.instance?.pressPlay(packageName, useOk = isYouTube)
                if (pressed == true) pressesLeft--
            }
        }
    }

    private fun track(sessions: List<MediaController>) {
        controllers.forEach { it.unregisterCallback(callback) }
        controllers = sessions
        controllers.forEach { it.registerCallback(callback, handler) }
        publish()
    }

    /** Remembers the most recent media; sessions that end leave it in place. */
    private fun publish() {
        _media.value = controllers.firstNotNullOfOrNull(::resumable) ?: return
    }

    private fun resumable(controller: MediaController): ResumableMedia? {
        val packageName = controller.packageName
        val metadata = controller.metadata
        val title = TITLE_KEYS.firstNotNullOfOrNull { key ->
            metadata?.getText(key)?.toString()?.takeIf(String::isNotBlank)
        }
        val hasMedia = when (controller.playbackState?.state) {
            PlaybackState.STATE_PLAYING, PlaybackState.STATE_BUFFERING -> true
            // An untitled paused session can be an app's idle screen, such as MX Player's list.
            PlaybackState.STATE_PAUSED -> title != null
            else -> false
        }
        if (!hasMedia || context.appLaunchIntent(packageName) == null) return null
        // Apps can clear the title just before their session ends.
        val previous = _media.value?.takeIf { it.packageName == packageName && title == null }
        return ResumableMedia(packageName, title ?: previous?.title)
    }

    /** Whether the app was force stopped or uninstalled, leaving nothing to go back to. */
    private fun isStopped(packageName: String) = try {
        context.packageManager.getApplicationInfo(packageName, 0).flags and ApplicationInfo.FLAG_STOPPED != 0
    } catch (_: PackageManager.NameNotFoundException) {
        true
    }

    companion object {
        private var instance: ResumableMediaSource? = null

        /** Call from the main thread. */
        fun get(context: Context): ResumableMediaSource =
            instance ?: ResumableMediaSource(context.applicationContext).also { instance = it }

        private const val PLAY_ATTEMPTS = 12
        private const val PLAY_RETRY_MS = 700L
        private const val FIRST_PRESS_ATTEMPT = 2
        private const val YOUTUBE_PRESSES = 3
        private const val YOUTUBE = "com.google.android.youtube.tv"
        private val TITLE_KEYS = listOf(MediaMetadata.METADATA_KEY_DISPLAY_TITLE, MediaMetadata.METADATA_KEY_TITLE)
    }
}
