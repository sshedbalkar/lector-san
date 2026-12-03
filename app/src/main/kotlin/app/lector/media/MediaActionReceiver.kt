package app.lector.media

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Notification button taps (Android 12 and older; newer releases call the media session
 * directly). Not exported: only Lector's own PendingIntents reach it. If the reader is gone
 * (process restarted), there is nothing to control and the tap is ignored.
 */
class MediaActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val command = intent.action ?: return
        MediaSessionController.active?.dispatch(command)
    }
}
