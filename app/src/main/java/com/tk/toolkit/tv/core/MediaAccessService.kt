package com.tk.toolkit.tv.core

import android.service.notification.NotificationListenerService
import com.tk.toolkit.tv.launcher.data.ResumableMediaSource

/**
 * Android only lets apps with an enabled notification listener see other apps' media sessions.
 * The manifest opts this one out of receiving any notifications.
 */
class MediaAccessService : NotificationListenerService() {

    /** Starts following media right away, even if the home screen hasn't been opened yet. */
    override fun onListenerConnected() = ResumableMediaSource.get(this).refresh()
}
