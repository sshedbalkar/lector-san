package app.lector.media

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import app.lector.MainActivity
import app.lector.R

/** What the system media controls show; null = nothing open (controls removed). */
data class MediaSnapshot(
    val title: String,
    /** Seed for the generated cover (the title, or a neutral word in privacy mode). */
    val coverSeed: String,
    val isPlaying: Boolean,
    /** Paused by a call/alarm/prompt and resuming when it ends: shown paused, service kept. */
    val interrupted: Boolean = false,
    val positionMs: Long,
    val durationMs: Long,
    val canGoBack: Boolean,
    val canGoForward: Boolean,
    /** A document is being opened for a remote request (car): shown as buffering. */
    val buffering: Boolean = false,
    /** A remote request failed: shown as an error (car), no notification. */
    val error: String? = null,
) {
    companion object {
        /** Nothing open yet, but something to report (opening, or a failed request). */
        fun status(title: String, coverSeed: String, buffering: Boolean = false, error: String? = null) =
            MediaSnapshot(title, coverSeed, isPlaying = false, positionMs = 0, durationMs = 0,
                canGoBack = false, canGoForward = false, buffering = buffering, error = error)
    }
}

/** Commands from the lock screen, notification shade, headset, Bluetooth or Android Auto. */
interface MediaCommands {
    fun play()
    fun pause()
    fun skipSeconds(seconds: Int)
    fun pageBack()
    fun pageNext()
    fun seekToMs(ms: Long)
    /** Android Auto: an item from the browse list ([CarBrowseTree] id). */
    fun playFromMediaId(mediaId: String)
    /** Voice search; null/blank = play whatever makes sense (resume). */
    fun playFromSearch(query: String?)
}

/**
 * Lock-screen / notification-shade media controls through the platform [MediaSession] and a
 * MediaStyle notification — the same surface Spotify uses. Media-session notifications are
 * exempt from POST_NOTIFICATIONS. While playing, [PlaybackService] holds the notification as
 * a foreground service so the process is not frozen and killed in the background (D-033).
 *
 * Android 13+ builds the controls from the session: play/pause, previous/next (= page
 * Back/Next) and the first two custom actions (−10 s, +10 s). Older releases use the
 * notification's actions, delivered through [MediaActionReceiver].
 */
class MediaSessionController(context: Context, private val commands: MediaCommands) {

    private val app = context.applicationContext
    private val notifications = app.getSystemService(NotificationManager::class.java)
    private val label = app.applicationInfo.loadLabel(app.packageManager).toString()

    private val session = MediaSession(app, "Lector").apply {
        setCallback(object : MediaSession.Callback() {
            override fun onPlay() = commands.play()
            override fun onPause() = commands.pause()
            override fun onStop() = commands.pause()
            override fun onSkipToPrevious() = commands.pageBack()
            override fun onSkipToNext() = commands.pageNext()
            override fun onSeekTo(pos: Long) = commands.seekToMs(pos)
            override fun onPlayFromMediaId(mediaId: String?, extras: android.os.Bundle?) {
                if (mediaId != null) commands.playFromMediaId(mediaId)
            }
            override fun onPlayFromSearch(query: String?, extras: android.os.Bundle?) = commands.playFromSearch(query)
            override fun onCustomAction(action: String, extras: android.os.Bundle?) = dispatch(action)
        }, Handler(Looper.getMainLooper()))
    }

    private var coverTitle: String? = null
    private var cover: Bitmap? = null
    private var lastNotified: List<Any>? = null
    private var lastMetadata: Pair<String, Long>? = null
    private var notification: Notification? = null

    /** Whether the last snapshot was playing or interrupted, i.e. holds the service (read by [PlaybackService]). */
    var isPlaying = false
        private set

    /** For [LectorMediaService]: Android Auto controls playback through this session. */
    val token: MediaSession.Token get() = session.sessionToken

    init {
        active = this
        createChannel(app)
        session.setPlaybackState(idleState())
    }

    fun update(snapshot: MediaSnapshot?) {
        if (snapshot == null || snapshot.error != null) {
            setPlaying(false, keepNotification = false)
            notification = null
            notifications.cancel(NOTIFICATION_ID)
            lastNotified = null
            lastMetadata = null
            // Still accepts play requests (car browse list, voice search, Play to resume).
            session.setPlaybackState(idleState(snapshot?.error))
            session.isActive = snapshot != null
            return
        }
        val coverChanged = coverTitle != snapshot.coverSeed
        if (coverChanged) {
            coverTitle = snapshot.coverSeed
            cover = CoverArt.render(snapshot.coverSeed, brand = label)
        }
        if (coverChanged || lastMetadata != snapshot.title to snapshot.durationMs) {
            lastMetadata = snapshot.title to snapshot.durationMs
            session.setMetadata(
                MediaMetadata.Builder()
                    .putString(MediaMetadata.METADATA_KEY_TITLE, snapshot.title)
                    .putString(MediaMetadata.METADATA_KEY_ARTIST, label)
                    .putLong(MediaMetadata.METADATA_KEY_DURATION, snapshot.durationMs)
                    .putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, cover)
                    .build(),
            )
        }
        session.setPlaybackState(playbackState(snapshot))
        session.isActive = true

        // Rebuild the notification only when what it shows changes, not on every sentence.
        val key = listOf(snapshot.title, snapshot.coverSeed, snapshot.isPlaying, snapshot.interrupted, snapshot.canGoBack, snapshot.canGoForward)
        if (key != lastNotified) {
            lastNotified = key
            notification = notification(snapshot).also { notifications.notify(NOTIFICATION_ID, it) }
        }
        // An interruption keeps the service: resuming from the background could not restart it.
        setPlaying(snapshot.isPlaying || snapshot.interrupted, keepNotification = true)
    }

    /** The notification last posted, for [PlaybackService]'s startForeground(). */
    fun currentNotification(): Notification? = notification

    /** Holds the foreground service exactly while playing; acts on transitions only. */
    private fun setPlaying(playing: Boolean, keepNotification: Boolean) {
        if (playing == isPlaying) return
        isPlaying = playing
        if (playing) {
            // Allowed: playback starts from the visible app, or from a media button / session
            // callback, which grants a short foreground-service start exemption. If refused
            // anyway, reading still works while the app stays on screen.
            runCatching { app.startForegroundService(Intent(app, PlaybackService::class.java)) }
        } else {
            PlaybackService.stop(keepNotification)
        }
    }

    fun release() {
        update(null)
        session.release()
        if (active === this) active = null
    }

    /** Nothing open: no transport, but Play / browse / voice search still work. */
    private fun idleState(error: String? = null): PlaybackState =
        PlaybackState.Builder()
            .setActions(REMOTE_ACTIONS or PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PLAY_PAUSE)
            .setState(if (error != null) PlaybackState.STATE_ERROR else PlaybackState.STATE_NONE, 0, 0f, SystemClock.elapsedRealtime())
            .apply { if (error != null) setErrorMessage(error) }
            .build()

    private fun playbackState(s: MediaSnapshot): PlaybackState {
        var actions = REMOTE_ACTIONS or PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or
            PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_STOP or PlaybackState.ACTION_SEEK_TO
        if (s.canGoBack) actions = actions or PlaybackState.ACTION_SKIP_TO_PREVIOUS
        if (s.canGoForward) actions = actions or PlaybackState.ACTION_SKIP_TO_NEXT
        val state = when {
            s.buffering -> PlaybackState.STATE_BUFFERING
            s.isPlaying -> PlaybackState.STATE_PLAYING
            else -> PlaybackState.STATE_PAUSED
        }
        return PlaybackState.Builder()
            .setActions(actions)
            // Speed 1.0 while playing: the system advances the bar itself between updates
            // (the estimates already account for the reading rate).
            .setState(state, s.positionMs, if (s.isPlaying) 1f else 0f, SystemClock.elapsedRealtime())
            .addCustomAction(PlaybackState.CustomAction.Builder(ACTION_BACK_10, "Back 10 seconds", R.drawable.ic_rewind).build())
            .addCustomAction(PlaybackState.CustomAction.Builder(ACTION_FORWARD_10, "Forward 10 seconds", R.drawable.ic_fast_forward).build())
            .build()
    }

    private fun notification(s: MediaSnapshot): Notification {
        val open = PendingIntent.getActivity(
            app, 0,
            Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val builder = Notification.Builder(app, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setLargeIcon(cover)
            .setContentTitle(s.title)
            .setContentText(label)
            .setContentIntent(open)
            .setVisibility(Notification.VISIBILITY_PUBLIC) // show controls on the lock screen
            .setCategory(Notification.CATEGORY_TRANSPORT)
            .setOngoing(s.isPlaying || s.interrupted)
            .setShowWhen(false)
            .setOnlyAlertOnce(true)
            .addAction(action(R.drawable.ic_page_back, "Back", ACTION_PAGE_BACK))
            .addAction(action(R.drawable.ic_rewind, "Back 10 seconds", ACTION_BACK_10))
            .addAction(
                if (s.isPlaying) action(R.drawable.ic_pause, "Pause", ACTION_PAUSE)
                else action(R.drawable.ic_play, "Play", ACTION_PLAY),
            )
            .addAction(action(R.drawable.ic_fast_forward, "Forward 10 seconds", ACTION_FORWARD_10))
            .addAction(action(R.drawable.ic_page_next, "Next", ACTION_PAGE_NEXT))
            .setStyle(
                Notification.MediaStyle()
                    .setMediaSession(session.sessionToken)
                    .setShowActionsInCompactView(1, 2, 3),
            )
        return builder.build()
    }

    private fun action(icon: Int, title: String, command: String): Notification.Action {
        val intent = Intent(app, MediaActionReceiver::class.java).setAction(command)
        val pending = PendingIntent.getBroadcast(app, command.hashCode(), intent, PendingIntent.FLAG_IMMUTABLE)
        return Notification.Action.Builder(Icon.createWithResource(app, icon), title, pending).build()
    }

    /** Runs a command by name (custom session actions and notification buttons). */
    fun dispatch(command: String) {
        when (command) {
            ACTION_PLAY -> commands.play()
            ACTION_PAUSE -> commands.pause()
            ACTION_PAGE_BACK -> commands.pageBack()
            ACTION_PAGE_NEXT -> commands.pageNext()
            ACTION_BACK_10 -> commands.skipSeconds(-10)
            ACTION_FORWARD_10 -> commands.skipSeconds(10)
        }
    }

    companion object {
        private const val CHANNEL = "playback"
        /** Requests a car or voice assistant can make even with nothing open. */
        private const val REMOTE_ACTIONS = PlaybackState.ACTION_PLAY_FROM_MEDIA_ID or PlaybackState.ACTION_PLAY_FROM_SEARCH
        const val NOTIFICATION_ID = 1

        private fun createChannel(context: Context) {
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL, "Playback", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Reading controls on the lock screen and in the notification shade"
                    setShowBadge(false)
                },
            )
        }

        /** Minimal notification for a service start that outlived its controller. */
        fun placeholder(context: Context): Notification {
            createChannel(context)
            return Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(context.applicationInfo.loadLabel(context.packageManager))
                .build()
        }
        const val ACTION_PLAY = "app.lector.media.PLAY"
        const val ACTION_PAUSE = "app.lector.media.PAUSE"
        const val ACTION_PAGE_BACK = "app.lector.media.PAGE_BACK"
        const val ACTION_PAGE_NEXT = "app.lector.media.PAGE_NEXT"
        const val ACTION_BACK_10 = "app.lector.media.BACK_10"
        const val ACTION_FORWARD_10 = "app.lector.media.FORWARD_10"

        /** The live controller, for [MediaActionReceiver] and [PlaybackService]. */
        @Volatile
        var active: MediaSessionController? = null
            private set
    }
}
