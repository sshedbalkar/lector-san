package app.lector.media

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder

/**
 * Foreground "media playback" service, held only while reading aloud (D-033). Without it
 * Android counts Lector as an idle cached app as soon as the reader is not on screen (another
 * app, screen off): the freezer suspends the process, the TTS engine's per-word callbacks
 * fill its binder buffer and the system kills it (FREEZER BINDER ASYNC FULL). It shows the
 * media notification [MediaSessionController] already posts; it owns no playback logic.
 *
 * Started and stopped by [MediaSessionController] on play/pause transitions. Pausing
 * detaches the notification (the paused controls stay) and stops the service.
 */
class PlaybackService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val controller = MediaSessionController.active
        // startForegroundService() obliges startForeground(), even if playback already
        // paused before this ran; otherwise the system crashes the app.
        val posted = controller?.currentNotification()
        val notification = posted ?: MediaSessionController.placeholder(this)
        val started = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(MediaSessionController.NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            } else {
                startForeground(MediaSessionController.NOTIFICATION_ID, notification)
            }
        }.isSuccess
        if (started && controller?.isPlaying == true) {
            current = this
        } else {
            leave(keepNotification = posted != null) // a placeholder never lingers
        }
        return START_NOT_STICKY
    }

    private fun leave(keepNotification: Boolean) {
        stopForeground(if (keepNotification) STOP_FOREGROUND_DETACH else STOP_FOREGROUND_REMOVE)
        stopSelf()
        if (current === this) current = null
    }

    override fun onDestroy() {
        if (current === this) current = null
        super.onDestroy()
    }

    companion object {
        private var current: PlaybackService? = null

        /** Leave the foreground and stop; [keepNotification] leaves the controls posted. */
        fun stop(keepNotification: Boolean) {
            current?.leave(keepNotification)
        }
    }
}
