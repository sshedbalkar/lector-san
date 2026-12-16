package app.lector

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.lector.core.Document
import app.lector.core.ReadingClock
import app.lector.core.Timeline
import app.lector.data.AppSettings
import app.lector.data.VoicePreset
import app.lector.data.LibraryEntry
import app.lector.data.LibrarySort
import app.lector.data.LibraryView
import app.lector.playback.ReadingSession
import app.lector.playback.SessionState
import app.lector.speech.EngineStatus
import app.lector.speech.VoiceOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

enum class Screen { HOME, LIBRARY, READER }

/**
 * A document being opened (D-036): drives the modal loading dialog. [progress] is 0–1, or
 * null when unknown (indeterminate).
 */
data class Loading(val title: String, val message: String, val progress: Float? = null)

/**
 * Feedback after picking a voice (D-037), shown as a status pill. [stage]: SWITCHING while
 * reading restarts in the new voice (the engine may take a moment to load it), NOW once
 * it is speaking, NEXT when nothing is playing (the voice is used from the next Listen).
 */
data class VoiceNotice(val label: String, val stage: Stage) {
    enum class Stage { SWITCHING, NOW, NEXT }
}

data class ReaderUiState(
    val screen: Screen = Screen.HOME,
    val document: Document? = null,
    val title: String? = null,
    val engineStatus: EngineStatus = EngineStatus.INITIALIZING,
    val isPlaying: Boolean = false,
    /** Time read aloud this session (since the app started); paused with playback (D-045). */
    val readingClock: ReadingClock = ReadingClock(),
    val currentSentence: Int = 0,
    val wordStart: Int = -1,
    val wordEnd: Int = -1,
    val speed: Float = 1.0f,
    val voices: List<VoiceOption> = emptyList(),
    val selectedVoiceId: String? = null,
    val library: List<LibraryEntry> = emptyList(),
    val recents: List<LibraryEntry> = emptyList(),
    val scanning: Boolean = false,
    val scanMessage: String? = null,
    /** Non-null while a document is being opened or prepared; the UI shows a modal dialog. */
    val loading: Loading? = null,
    val voiceNotice: VoiceNotice? = null,
    /** False until the saved library has been read, so lists don't flash "empty". */
    val libraryLoaded: Boolean = false,
    val importError: String? = null,
    val sleepMinutes: Int = 0, // 0 = off
    val librarySort: LibrarySort = LibrarySort.TITLE,
    val libraryQuery: String = "",
    /** Reader pages (sentence ranges), measured by the UI; empty until laid out. */
    val pages: List<IntRange> = emptyList(),
    /** Estimated sentence start times for the open document at the current speed. */
    val timeline: Timeline? = null,
    val settings: AppSettings = AppSettings(),
    val voicePresets: List<VoicePreset> = emptyList(),
) {
    val engineReady: Boolean get() = engineStatus == EngineStatus.READY

    /** Index of the page holding the current sentence (0 when pages are not known yet). */
    val pageIndex: Int get() = pages.indexOfLast { it.first <= currentSentence }.coerceAtLeast(0)

    /** The Library list as shown: searched, then sorted by the user's choice. */
    val shownLibrary: List<LibraryEntry> get() = LibraryView.arrange(library, librarySort, libraryQuery)
}

/** State only the screens need; everything about reading lives in [ReadingSession]. */
private data class ScreenState(
    val screen: Screen,
    val voiceNotice: VoiceNotice? = null,
    val scanning: Boolean = false,
    val scanMessage: String? = null,
    val librarySort: LibrarySort = LibrarySort.TITLE,
    val libraryQuery: String = "",
)

/**
 * The screens' view of the app: [ReadingSession] (process-wide, shared with the media
 * controls and Android Auto, D-042) plus screen-only state. Reading continues when this is
 * cleared; only the screen goes away.
 */
class ReaderViewModel(application: Application) : AndroidViewModel(application) {

    private val session = ReadingSession.get(application)
    private val library = session.library
    private val importer = session.importer
    private val prefs = application.getSharedPreferences("lector_prefs", android.content.Context.MODE_PRIVATE)

    private val screen = MutableStateFlow(
        ScreenState(
            // A document opened from the car before this screen existed is shown at once.
            screen = if (session.state.value.document != null) Screen.READER else Screen.HOME,
            librarySort = LibrarySort.fromSaved(prefs.getString(KEY_LIBRARY_SORT, null)),
        ),
    )

    val uiState: StateFlow<ReaderUiState> =
        combine(session.state, screen, ::merge).stateIn(viewModelScope, SharingStarted.Eagerly, merge(session.state.value, screen.value))

    private var voiceNoticeJob: Job? = null

    init {
        // Any newly opened document (phone or car) shows the reader.
        viewModelScope.launch {
            session.state.map { it.docVersion }.distinctUntilChanged().drop(1).collect {
                if (session.state.value.document != null) screen.update { it.copy(screen = Screen.READER) }
            }
        }
    }

    private fun merge(s: SessionState, u: ScreenState) = ReaderUiState(
        screen = u.screen,
        document = s.document,
        title = s.title,
        engineStatus = s.engineStatus,
        isPlaying = s.isPlaying,
        readingClock = s.readingClock,
        currentSentence = s.currentSentence,
        wordStart = s.wordStart,
        wordEnd = s.wordEnd,
        speed = s.speed,
        voices = s.voices,
        selectedVoiceId = s.selectedVoiceId,
        library = s.library,
        recents = s.recents,
        scanning = u.scanning,
        scanMessage = u.scanMessage,
        loading = s.loading,
        voiceNotice = u.voiceNotice,
        libraryLoaded = s.libraryLoaded,
        importError = s.importError,
        sleepMinutes = s.sleepMinutes,
        librarySort = u.librarySort,
        libraryQuery = u.libraryQuery,
        pages = s.pages,
        timeline = s.timeline,
        settings = s.settings,
        voicePresets = s.voicePresets,
    )

    // ── Text / documents ──────────────────────────────────────────────────────

    fun setPastedText(text: String) = session.openText(text)

    /** The paste box's text, as last typed or pasted (process lifetime, memory only). */
    val pasteDraft: String get() = session.pasteDraft.value

    fun setPasteDraft(text: String) = session.setPasteDraft(text)

    fun openUri(uri: Uri) = session.openUri(uri)

    fun cancelLoading() = session.cancelLoading()

    fun dismissImportError() = session.dismissImportError()

    /**
     * Picker returned one or more files. One → open and read it. Several → add them all to
     * the library and show it, like a folder scan.
     */
    fun openUris(uris: List<Uri>) {
        when (uris.size) {
            0 -> Unit
            1 -> openUri(uris[0])
            else -> viewModelScope.launch {
                screen.update { it.copy(scanning = true, scanMessage = "Adding ${uris.size} files…", screen = Screen.LIBRARY) }
                session.close()
                val items = withContext(Dispatchers.IO) {
                    uris.mapNotNull { uri ->
                        val name = importer.nameOf(uri)
                        if (!importer.isSupported(name)) return@mapNotNull null
                        importer.rememberFile(uri) // survive reboot, like single-file opens
                        Triple(uri.toString(), name, name.substringAfterLast('.', ""))
                    }
                }
                library.addDiscovered(items, System.currentTimeMillis())
                val skipped = uris.size - items.size
                screen.update {
                    it.copy(
                        scanning = false,
                        scanMessage = "Added ${items.size} document(s) to your library." +
                            if (skipped > 0) " Skipped $skipped unsupported file(s)." else "",
                    )
                }
            }
        }
    }

    fun chooseFolder(treeUri: Uri) {
        importer.rememberFolder(treeUri)
        viewModelScope.launch {
            screen.update { it.copy(scanning = true, scanMessage = "Scanning folder…", screen = Screen.LIBRARY) }
            val items = importer.scanFolderRecursive(treeUri) { n ->
                screen.update { it.copy(scanMessage = "Scanning folder… ${if (n == 1) "1 document" else "$n documents"} found so far") }
            }
            library.addDiscovered(
                items.map { Triple(it.uri.toString(), it.name, it.name.substringAfterLast('.', "")) },
                System.currentTimeMillis(),
            )
            screen.update { it.copy(scanning = false, scanMessage = "Added ${items.size} document(s) to your library.") }
        }
    }

    fun showLibrary() = leaveReader(Screen.LIBRARY)
    fun showHome() = leaveReader(Screen.HOME)

    private fun leaveReader(to: Screen) {
        screen.update { it.copy(screen = to) } // first, so the reader never shows without a document
        session.close()
    }

    // ── Playback ──────────────────────────────────────────────────────────────

    /**
     * Change the voice. While reading, the current sentence restarts in the new voice at
     * once; "Switching…" shows until it speaks (D-037).
     */
    fun selectVoice(id: String?) {
        val state = session.state.value
        if (id == state.selectedVoiceId) return
        val label = id?.let { v -> state.voices.firstOrNull { it.id == v }?.label } ?: "Default (system)"
        val restarted = session.selectVoice(id)
        voiceNoticeJob?.cancel()
        screen.update {
            it.copy(voiceNotice = VoiceNotice(label, if (restarted) VoiceNotice.Stage.SWITCHING else VoiceNotice.Stage.NEXT))
        }
        voiceNoticeJob = viewModelScope.launch {
            if (restarted) {
                // The first word callback after the restart means the new voice is speaking.
                withTimeoutOrNull(VOICE_SWITCH_TIMEOUT_MS) { session.speechPosition.drop(1).first { it != null } }
                screen.update { it.copy(voiceNotice = VoiceNotice(label, VoiceNotice.Stage.NOW)) }
            }
            delay(VOICE_NOTICE_MS)
            screen.update { it.copy(voiceNotice = null) }
        }
    }

    fun playPause() = session.playPause()
    fun seekTo(sentenceIndex: Int) = session.seekTo(sentenceIndex)
    fun skip(delta: Int) = session.skip(delta)
    fun skipSeconds(seconds: Int) = session.skipSeconds(seconds)
    fun setSpeed(speed: Float) = session.setSpeed(speed)
    fun refreshSpeechRate() = session.refreshSpeechRate()
    fun setSleepTimer(minutes: Int) = session.setSleepTimer(minutes)
    fun setPages(pages: List<IntRange>) = session.setPages(pages)
    fun pageBack() = session.pageBack()
    fun pageNext() = session.pageNext()
    fun play() = session.play()
    fun pause() = session.pause()
    fun seekToMs(ms: Long) = session.seekToMs(ms)
    fun updateSettings(change: (AppSettings) -> AppSettings) = session.updateSettings(change)

    // ── Voice presets ─────────────────────────────────────────────────────────

    fun currentVoiceSettings(): VoicePreset = session.currentVoiceSettings()
    fun saveVoicePreset(name: String): VoicePreset? = session.saveVoicePreset(name)
    fun deleteVoicePreset(name: String) = session.deleteVoicePreset(name)

    /**
     * Load [preset]: pauses, rate and pitch, then its voice (with the voice notice if it
     * changes; a voice that is no longer installed falls back to the default). Returns notes
     * on anything that could not be restored as saved.
     */
    fun loadVoicePreset(preset: VoicePreset): List<String> {
        val notes = session.applyVoicePreset(preset)
        val voice = preset.voiceId?.takeUnless(session::voiceMissing)
        selectVoice(voice)
        return notes
    }

    /** Library sort is remembered across launches; the search text is not (it is a quick filter). */
    fun setLibrarySort(sort: LibrarySort) {
        screen.update { it.copy(librarySort = sort) }
        prefs.edit().putString(KEY_LIBRARY_SORT, sort.name).apply()
    }

    /** Remove from the library; if it was open, the reader closes and Home shows. */
    fun removeFromLibrary(uri: String) {
        val wasOpen = session.state.value.uri == uri
        session.removeFromLibrary(uri)
        if (wasOpen && screen.value.screen == Screen.READER) screen.update { it.copy(screen = Screen.HOME) }
    }

    fun removeFromRecents(uri: String) = session.removeFromRecents(uri)

    fun setLibraryQuery(query: String) = screen.update { it.copy(libraryQuery = query) }

    override fun onCleared() {
        // The screen is gone; reading (if on) carries on in the session. Save the place now.
        session.persistResumeNow(flush = true)
    }

    private companion object {
        const val KEY_LIBRARY_SORT = "lector.librarySort"
        /** Longest wait for the new voice to start before saying it is on anyway. */
        const val VOICE_SWITCH_TIMEOUT_MS = 10_000L
        /** How long the voice status pill stays once settled. */
        const val VOICE_NOTICE_MS = 3_000L
    }
}
