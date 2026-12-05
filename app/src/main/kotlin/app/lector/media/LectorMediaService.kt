package app.lector.media

import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.media.MediaDescription
import android.media.browse.MediaBrowser
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.service.media.MediaBrowserService
import android.util.Log
import app.lector.playback.ReadingSession
import java.security.MessageDigest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * The media browser Android Auto connects to (D-042): lists Recent and Library (or one
 * "Continue reading" item in privacy mode) and hands over the [ReadingSession]'s media
 * session, through which the car plays, pauses, skips and seeks. Platform API only, no
 * library. Playback runs in [ReadingSession], so it works with the phone app closed.
 *
 * Exported (Android Auto must bind it), so [onGetRoot] admits only trusted callers
 * ([CarCallers]); anyone else gets nothing.
 */
class LectorMediaService : MediaBrowserService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var reading: ReadingSession

    override fun onCreate() {
        super.onCreate()
        reading = ReadingSession.get(this)
        sessionToken = reading.media.token
        // Lists change when documents are added or opened, or privacy mode is switched.
        scope.launch {
            reading.state
                .map { Triple(it.recents, it.library, it.settings.privacyMode) }
                .distinctUntilChanged()
                .drop(1)
                .collect {
                    notifyChildrenChanged(CarBrowseTree.ROOT)
                    notifyChildrenChanged(CarBrowseTree.RECENT)
                    notifyChildrenChanged(CarBrowseTree.LIBRARY)
                }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        reading.persistResumeNow(flush = true)
        super.onDestroy()
    }

    override fun onGetRoot(clientPackageName: String, clientUid: Int, rootHints: Bundle?): BrowserRoot? {
        if (!isTrusted(clientPackageName, clientUid)) {
            Log.i(TAG, "refused media browser connection from $clientPackageName")
            return null
        }
        // No playback resumption cards after reboot: they would show titles in the shade.
        if (rootHints?.getBoolean(BrowserRoot.EXTRA_RECENT) == true) return null
        val extras = Bundle().apply {
            putBoolean(CONTENT_STYLE_SUPPORTED, true)
            putInt(CONTENT_STYLE_PLAYABLE_HINT, CONTENT_STYLE_LIST)
            putInt(CONTENT_STYLE_BROWSABLE_HINT, CONTENT_STYLE_LIST)
        }
        return BrowserRoot(CarBrowseTree.ROOT, extras)
    }

    override fun onLoadChildren(parentId: String, result: Result<MutableList<MediaBrowser.MediaItem>>) {
        result.detach()
        scope.launch {
            reading.library.awaitReady()
            val s = reading.state.value
            val items = CarBrowseTree.children(parentId, s.recents, reading.library.all(), s.settings.privacyMode)
            result.sendResult(items?.map(::toMediaItem)?.toMutableList())
        }
    }

    private fun toMediaItem(item: CarItem): MediaBrowser.MediaItem {
        val description = MediaDescription.Builder()
            .setMediaId(item.id)
            .setTitle(item.title)
            .setSubtitle(item.subtitle)
            .build()
        val flags = if (item.playable) MediaBrowser.MediaItem.FLAG_PLAYABLE else MediaBrowser.MediaItem.FLAG_BROWSABLE
        return MediaBrowser.MediaItem(description, flags)
    }

    private fun isTrusted(packageName: String, uid: Int): Boolean {
        val pm = packageManager
        // The platform already checked that packageName belongs to uid.
        val systemApp = runCatching {
            pm.getApplicationInfo(packageName, 0).flags and
                (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
        }.getOrDefault(false)
        val certs = if (packageName == CarCallers.ANDROID_AUTO) certDigests(pm, packageName) else emptySet()
        return CarCallers.allowed(uid, Process.myUid(), packageName, systemApp, certs)
    }

    @Suppress("DEPRECATION")
    private fun certDigests(pm: PackageManager, packageName: String): Set<String> = runCatching {
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = pm.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo
            if (info == null || info.hasMultipleSigners()) info?.apkContentsSigners else info.signingCertificateHistory
        } else {
            pm.getPackageInfo(packageName, PackageManager.GET_SIGNATURES).signatures
        }
        signatures.orEmpty().map { sig ->
            MessageDigest.getInstance("SHA-256").digest(sig.toByteArray()).joinToString("") { "%02x".format(it) }
        }.toSet()
    }.getOrDefault(emptySet())

    private companion object {
        const val TAG = "LectorMediaService"
        // Android Auto content-style hints (plain keys; no library needed).
        const val CONTENT_STYLE_SUPPORTED = "android.media.browse.CONTENT_STYLE_SUPPORTED"
        const val CONTENT_STYLE_PLAYABLE_HINT = "android.media.browse.CONTENT_STYLE_PLAYABLE_HINT"
        const val CONTENT_STYLE_BROWSABLE_HINT = "android.media.browse.CONTENT_STYLE_BROWSABLE_HINT"
        const val CONTENT_STYLE_LIST = 1
    }
}
