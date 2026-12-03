package app.lector

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import app.lector.ui.LectorTheme
import app.lector.ui.LockScreenPlayer
import app.lector.ui.ReaderScreen
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val viewModel: ReaderViewModel by viewModels()
    private val keyguard by lazy { getSystemService(KeyguardManager::class.java) }

    /** True while the activity is shown over a locked keyguard: only the player is visible. */
    private var lockedPlayer by mutableStateOf(false)
    private var showingOverLock = false

    // Unlocking (fingerprint, PIN…) while the player is on top hands back the full app.
    private val userPresent = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_USER_PRESENT) showLockedPlayer(false)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Only ingest the launch intent on a FRESH start. On a configuration
        // change (rotation) the ViewModel — and its reading position — survive,
        // so re-processing getIntent() here would wrongly reset to sentence 0.
        if (savedInstanceState == null) {
            handleIncomingText(intent)
        }
        // System broadcast: needs no permission and no export flag.
        registerReceiver(userPresent, IntentFilter(Intent.ACTION_USER_PRESENT))
        lifecycleScope.launch { viewModel.uiState.collect { updateShowOverLock() } }
        setContent {
            LectorTheme {
                if (lockedPlayer) LockScreenPlayer(viewModel, onUnlock = ::requestUnlock) else ReaderScreen(viewModel)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        showLockedPlayer(showingOverLock && keyguard.isKeyguardLocked)
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(userPresent) }
        super.onDestroy()
    }

    // launchMode=singleTask: shares arrive here while the app is already open.
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent) // keep getIntent() current, per the Activity contract
        handleIncomingText(intent)
    }

    private fun showLockedPlayer(value: Boolean) {
        lockedPlayer = value
        updateShowOverLock()
    }

    /**
     * Show over the lock screen while reading aloud (and keep doing so while the lock-screen
     * player is up, so pausing there doesn't make it vanish). Otherwise the normal keyguard.
     * A window flag: no permission (D-001).
     */
    private fun updateShowOverLock() {
        val state = viewModel.uiState.value
        val want = state.screen == Screen.READER && state.document != null && (state.isPlaying || lockedPlayer)
        if (want == showingOverLock) return
        showingOverLock = want
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(want)
        } else {
            @Suppress("DEPRECATION")
            if (want) window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
            else window.clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
        }
    }

    /** Ask the system to unlock (PIN, pattern, biometrics); the full app returns on success. */
    private fun requestUnlock() {
        keyguard.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
            override fun onDismissSucceeded() = showLockedPlayer(false)
        })
    }

    /**
     * Accept text from the share sheet (SEND) or the selection toolbar
     * (PROCESS_TEXT). EXTRA_TEXT may be a styled CharSequence, so read it with
     * getCharSequenceExtra — getStringExtra returns null for styled text.
     */
    private fun handleIncomingText(intent: Intent?) {
        val text = when (intent?.action) {
            Intent.ACTION_SEND ->
                intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
            Intent.ACTION_PROCESS_TEXT ->
                intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()
            else -> null
        }
        if (!text.isNullOrBlank()) {
            viewModel.setPastedText(text)
        }
    }
}
