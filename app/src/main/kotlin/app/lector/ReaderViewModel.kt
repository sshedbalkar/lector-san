package app.lector

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import app.lector.core.Document
import app.lector.core.ReadingCadence
import app.lector.core.Segmenter
import app.lector.core.SpeechTimeline
import app.lector.core.Timeline
import app.lector.data.LibraryEntry
import app.lector.data.LibraryStore
import app.lector.data.LibrarySort
import app.lector.data.LibraryView
import app.lector.data.AppSettings
import app.lector.data.PrivacyMode
import app.lector.data.SettingsStore
import app.lector.core.TextExtractor
import app.lector.io.DocumentImporter
import app.lector.io.ImportResult
import app.lector.media.MediaCommands
import app.lector.media.MediaSessionController
import app.lector.media.MediaSnapshot
import app.lector.speech.EngineStatus
import app.lector.speech.SpeechEngine
import app.lector.speech.SpeechPosition
import app.lector.speech.SystemTtsEngine
import app.lector.speech.VoiceOption
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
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
) {
    val engineReady: Boolean get() = engineStatus == EngineStatus.READY

    /** Index of the page holding the current sentence (0 when pages are not known yet). */
    val pageIndex: Int get() = pages.indexOfLast { it.first <= currentSentence }.coerceAtLeast(0)

    /** The Library list as shown: searched, then sorted by the user's choice. */
    val shownLibrary: List<LibraryEntry> get() = LibraryView.arrange(library, librarySort, libraryQuery)
}

class ReaderViewModel(
    application: Application,
    private val savedState: SavedStateHandle,
) : AndroidViewModel(application), MediaCommands {

    private val segmenter = Segmenter()
    private var speechTimeline = SpeechTimeline()
    private val engine: SpeechEngine = SystemTtsEngine(application)
    private val importer = DocumentImporter(application)
    private val library = LibraryStore(application)

    // Same private prefs file the voice choice already lives in. Speed used to exist only
    // in UI state, so it reset to 1.0x whenever the process died.
    private val prefs = application.getSharedPreferences("lector_prefs", Context.MODE_PRIVATE)
    private val settingsStore = SettingsStore(prefs)
    private val appName = application.getString(R.string.app_name)

    private val _uiState = MutableStateFlow(
        ReaderUiState(
            currentSentence = savedState[KEY_SENTENCE] ?: 0,
            speed = prefs.getFloat(KEY_SPEED, 1.0f).coerceIn(MIN_SPEED, MAX_SPEED),
            librarySort = LibrarySort.fromSaved(prefs.getString(KEY_LIBRARY_SORT, null)),
            settings = settingsStore.load(),
        ),
    )
    val uiState: StateFlow<ReaderUiState> = _uiState.asStateFlow()

    private var currentUri: String? = null
    private var lastSavedSentence = 0
    private var sleepJob: kotlinx.coroutines.Job? = null
    private var voiceNoticeJob: Job? = null
    /** The document being opened; cancelled by the loading dialog or by opening another. */
    private var loadJob: Job? = null

    // Lock-screen / notification-shade controls while a document is open in the reader.
    private val media = MediaSessionController(application, this)

    init {
        applyPauses(_uiState.value.settings)
        viewModelScope.launch {
            _uiState.map(::mediaSnapshot).distinctUntilChanged().collect(media::update)
        }
        viewModelScope.launch {
            engine.status.collect { s -> _uiState.update { it.copy(engineStatus = s) } }
        }
        viewModelScope.launch {
            engine.speaking.collect { p -> _uiState.update { it.copy(isPlaying = p) } }
        }
        viewModelScope.launch {
            engine.voices.collect { v -> _uiState.update { it.copy(voices = v) } }
        }
        viewModelScope.launch {
            engine.selectedVoiceId.collect { id -> _uiState.update { it.copy(selectedVoiceId = id) } }
        }
        viewModelScope.launch {
            engine.position.collect { pos: SpeechPosition? ->
                if (pos != null) {
                    savedState[KEY_SENTENCE] = pos.sentenceIndex
                    _uiState.update {
                        it.copy(currentSentence = pos.sentenceIndex, wordStart = pos.wordStart, wordEnd = pos.wordEnd)
                    }
                    maybePersistResume(pos.sentenceIndex)
                } else {
                    _uiState.update { it.copy(wordStart = -1, wordEnd = -1) }
                }
            }
        }
        viewModelScope.launch {
            engine.finished.collect { finished ->
                if (finished) {
                    savedState[KEY_SENTENCE] = 0
                    currentUri?.let { uri -> library.saveResume(uri, 0) }
                    _uiState.update { it.copy(currentSentence = 0, wordStart = -1, wordEnd = -1) }
                }
            }
        }
        viewModelScope.launch {
            library.entries.collect {
                _uiState.update { s -> s.copy(library = library.all(), recents = library.recents()) }
            }
        }
        viewModelScope.launch {
            library.load()
            _uiState.update { it.copy(libraryLoaded = true) }
        }
    }

    // ── Text / documents ──────────────────────────────────────────────────────

    /**
     * Split [text] into sentences and show it in the reader. Runs inside the caller's load
     * job, so the loading dialog stays up (and Cancel works) until the reader is ready.
     */
    private suspend fun loadText(text: String, title: String?, startSentence: Int) {
        setLoadingMessage("Preparing the text…", null)
        val speed = _uiState.value.speed
        val (doc, times) = withContext(Dispatchers.Default) {
            val d = segmenter.segment(TextExtractor.normalizeSpaces(text))
            d to speechTimeline.timeline(d, speed)
        }
        val start = if (doc.isEmpty) 0 else startSentence.coerceIn(0, doc.sentences.lastIndex)
        lastSavedSentence = start
        savedState[KEY_SENTENCE] = start
        _uiState.update {
            it.copy(
                document = if (doc.isEmpty) null else doc,
                title = title,
                screen = if (doc.isEmpty) it.screen else Screen.READER,
                currentSentence = start,
                wordStart = -1, wordEnd = -1,
                pages = emptyList(),
                timeline = if (doc.isEmpty) null else times,
            )
        }
    }

    /** Pasted/shared text has no backing file, so it isn't a library entry. */
    fun setPastedText(text: String) {
        startLoading(Loading("Pasted text", "Preparing the text…")) {
            currentUri = null
            loadText(text, title = null, startSentence = 0)
        }
    }

    /** Open a document from the file picker or library; resumes its saved position. */
    fun openUri(uri: Uri) {
        startLoading(Loading("Opening…", "Opening the file…")) {
            val name = withContext(Dispatchers.IO) { importer.nameOf(uri) }
            _uiState.update { s -> s.copy(loading = s.loading?.copy(title = name.substringBeforeLast('.'))) }
            var lastPercent = -1
            val result = importer.import(uri) { p ->
                // PDFs report every page; only redraw when the shown percentage changes.
                val percent = p.fraction?.let { (it * 100).toInt() } ?: -1
                if (p.fraction == null || percent != lastPercent) {
                    lastPercent = percent
                    setLoadingMessage(p.message, p.fraction)
                }
            }
            when (result) {
                is ImportResult.Failed -> _uiState.update { it.copy(importError = result.message) }
                is ImportResult.Ok -> {
                    val doc = result.doc
                    val key = uri.toString()
                    currentUri = key
                    importer.rememberFile(uri) // survive reboot in Recents
                    library.markOpened(key, doc.title, doc.format, System.currentTimeMillis())
                    loadText(doc.text, doc.title, startSentence = library.resumeFor(key))
                }
            }
        }
    }

    /**
     * Run [block] as the one load in progress: replaces (cancels) any earlier load, shows the
     * loading dialog, and always clears it at the end, including on Cancel or failure.
     */
    private fun startLoading(initial: Loading, block: suspend () -> Unit) {
        engine.stop()
        loadJob?.cancel()
        _uiState.update { it.copy(loading = initial, importError = null) }
        // Lazy start: loadJob is set before the body runs, so the finally block can tell
        // whether it is still the current load.
        val job = viewModelScope.launch(start = CoroutineStart.LAZY) {
            try {
                block()
            } finally {
                if (loadJob === coroutineContext[Job]) _uiState.update { it.copy(loading = null) }
            }
        }
        loadJob = job
        job.start()
    }

    private fun setLoadingMessage(message: String, progress: Float?) =
        _uiState.update { s -> s.copy(loading = s.loading?.copy(message = message, progress = progress)) }

    /** Cancel button / back on the loading dialog: stop opening, stay where we were. */
    fun cancelLoading() {
        loadJob?.cancel()
        loadJob = null
        _uiState.update { it.copy(loading = null) }
    }

    /**
     * Picker returned one or more files. One → open and read it (unchanged behaviour).
     * Several → add them all to the library and show it, like a folder scan.
     */
    fun openUris(uris: List<Uri>) {
        when (uris.size) {
            0 -> Unit
            1 -> openUri(uris[0])
            else -> viewModelScope.launch {
                engine.stop()
                _uiState.update {
                    it.copy(scanning = true, scanMessage = "Adding ${uris.size} files…", screen = Screen.LIBRARY, document = null)
                }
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
                _uiState.update {
                    it.copy(
                        scanning = false,
                        scanMessage = "Added ${items.size} document(s) to your library." +
                            if (skipped > 0) " Skipped $skipped unsupported file(s)." else "",
                    )
                }
            }
        }
    }

    // ── Folder library ────────────────────────────────────────────────────────

    fun chooseFolder(treeUri: Uri) {
        importer.rememberFolder(treeUri)
        viewModelScope.launch {
            _uiState.update { it.copy(scanning = true, scanMessage = "Scanning folder…", screen = Screen.LIBRARY) }
            val items = importer.scanFolderRecursive(treeUri) { n ->
                _uiState.update { it.copy(scanMessage = "Scanning folder… ${if (n == 1) "1 document" else "$n documents"} found so far") }
            }
            library.addDiscovered(
                items.map { Triple(it.uri.toString(), it.name, it.name.substringAfterLast('.', "")) },
                System.currentTimeMillis(),
            )
            _uiState.update {
                it.copy(scanning = false, scanMessage = "Added ${items.size} document(s) to your library.")
            }
        }
    }

    fun showLibrary() = leaveReader(Screen.LIBRARY)
    fun showHome() = leaveReader(Screen.HOME)

    private fun leaveReader(screen: Screen) {
        engine.stop()
        _uiState.update { it.copy(screen = screen, document = null, pages = emptyList(), timeline = null) }
    }
    fun dismissImportError() = _uiState.update { it.copy(importError = null) }

    // ── Playback ──────────────────────────────────────────────────────────────

    /**
     * Change the voice. While reading, restart the current sentence in the new voice at once
     * (sentences already queued would otherwise finish in the old one, which took half a
     * minute or more) and show "Switching…" until it speaks.
     */
    fun selectVoice(id: String?) {
        val state = _uiState.value
        if (id == state.selectedVoiceId) return
        engine.selectVoice(id)
        val label = id?.let { v -> state.voices.firstOrNull { it.id == v }?.label } ?: "Default (system)"
        voiceNoticeJob?.cancel()
        val doc = state.document
        val playing = state.isPlaying && doc != null
        _uiState.update {
            it.copy(voiceNotice = VoiceNotice(label, if (playing) VoiceNotice.Stage.SWITCHING else VoiceNotice.Stage.NEXT))
        }
        if (playing) engine.speak(doc!!, state.currentSentence, state.speed)
        voiceNoticeJob = viewModelScope.launch {
            if (playing) {
                // The first word callback after the restart means the new voice is speaking.
                withTimeoutOrNull(VOICE_SWITCH_TIMEOUT_MS) { engine.position.drop(1).first { it != null } }
                _uiState.update { it.copy(voiceNotice = VoiceNotice(label, VoiceNotice.Stage.NOW)) }
            }
            delay(VOICE_NOTICE_MS)
            _uiState.update { it.copy(voiceNotice = null) }
        }
    }

    fun playPause() {
        val state = _uiState.value
        val doc = state.document ?: return
        if (state.isPlaying) {
            engine.stop()
            persistResumeNow(state.currentSentence)
        } else {
            engine.speak(doc, state.currentSentence, state.speed)
        }
    }

    fun seekTo(sentenceIndex: Int) {
        val state = _uiState.value
        val doc = state.document ?: return
        if (doc.isEmpty) return
        val index = sentenceIndex.coerceIn(0, doc.sentences.lastIndex)
        if (state.isPlaying) engine.speak(doc, index, state.speed)
        savedState[KEY_SENTENCE] = index
        _uiState.update { it.copy(currentSentence = index, wordStart = -1, wordEnd = -1) }
        persistResumeNow(index)
    }

    fun skip(delta: Int) = seekTo(_uiState.value.currentSentence + delta)

    /** Skip by estimated listening time ([seconds] < 0 = back); lands on a sentence start. */
    override fun skipSeconds(seconds: Int) {
        val state = _uiState.value
        val doc = state.document ?: return
        val offset = if (state.isPlaying) state.wordStart.coerceAtLeast(0) else 0
        seekTo(speechTimeline.skip(doc, state.currentSentence, offset, seconds, state.speed))
    }

    /** Library sort is remembered across launches; the search text is not (it is a quick filter). */
    fun setLibrarySort(sort: LibrarySort) {
        _uiState.update { it.copy(librarySort = sort) }
        prefs.edit().putString(KEY_LIBRARY_SORT, sort.name).apply()
    }

    fun setLibraryQuery(query: String) {
        _uiState.update { it.copy(libraryQuery = query) }
    }

    fun setSpeed(speed: Float) {
        val state = _uiState.value
        _uiState.update { s -> s.copy(speed = speed, timeline = s.document?.let { speechTimeline.timeline(it, speed) }) }
        prefs.edit().putFloat(KEY_SPEED, speed).apply()
        if (state.isPlaying && state.document != null) engine.speak(state.document, state.currentSentence, speed)
    }

    // ── Sleep timer ───────────────────────────────────────────────────────────

    fun setSleepTimer(minutes: Int) {
        sleepJob?.cancel()
        _uiState.update { it.copy(sleepMinutes = minutes) }
        if (minutes <= 0) return
        sleepJob = viewModelScope.launch {
            kotlinx.coroutines.delay(minutes * 60_000L)
            engine.stop()
            persistResumeNow(_uiState.value.currentSentence)
            _uiState.update { it.copy(sleepMinutes = 0) }
        }
    }

    // ── Resume persistence ────────────────────────────────────────────────────

    private fun maybePersistResume(sentence: Int) {
        // Throttle disk writes: save at most every RESUME_STEP sentences during playback.
        if (kotlin.math.abs(sentence - lastSavedSentence) >= RESUME_STEP) persistResumeNow(sentence)
    }

    private fun persistResumeNow(sentence: Int, flush: Boolean = false) {
        lastSavedSentence = sentence
        val uri = currentUri ?: return
        library.saveResume(uri, sentence, flush) // per-key, synchronous — no coroutine needed
    }

    // ── Pages & media controls (also used by the lock screen) ─────────────────

    /** The reader reports its measured pages so Back/Next work from any surface. */
    fun setPages(pages: List<IntRange>) = _uiState.update { it.copy(pages = pages) }

    /** Previous page (or previous sentence before pages are measured). */
    override fun pageBack() {
        val state = _uiState.value
        val target = state.pages.getOrNull(state.pageIndex - 1)?.first
        if (target != null) seekTo(target) else if (state.pages.isEmpty()) skip(-1)
    }

    /** Next page (or next sentence before pages are measured). */
    override fun pageNext() {
        val state = _uiState.value
        val target = state.pages.getOrNull(state.pageIndex + 1)?.first
        if (target != null) seekTo(target) else if (state.pages.isEmpty()) skip(1)
    }

    override fun play() { if (!_uiState.value.isPlaying) playPause() }
    override fun pause() { if (_uiState.value.isPlaying) playPause() }

    /** Seek to an estimated time (lock-screen / system progress bar). */
    override fun seekToMs(ms: Long) {
        val timeline = _uiState.value.timeline ?: return
        seekTo(timeline.sentenceAt(ms))
    }

    private fun mediaSnapshot(state: ReaderUiState): MediaSnapshot? {
        val doc = state.document ?: return null
        val timeline = state.timeline ?: return null
        if (state.screen != Screen.READER) return null
        val hide = state.settings.privacyMode
        return MediaSnapshot(
            title = if (hide) PrivacyMode.TITLE else state.title ?: "Pasted text",
            coverSeed = if (hide) appName else state.title ?: "Pasted text",
            isPlaying = state.isPlaying,
            positionMs = timeline.startOf(state.currentSentence),
            durationMs = timeline.totalMs,
            canGoBack = state.currentSentence > 0,
            canGoForward = state.currentSentence < doc.sentences.lastIndex,
        )
    }

    // ── Settings ──────────────────────────────────────────────────────────────

    /** Change and persist settings; applies pause length to speech and the time estimates. */
    fun updateSettings(change: (AppSettings) -> AppSettings) {
        val old = _uiState.value.settings
        val new = change(old)
        if (new == old) return
        settingsStore.save(new)
        if (new.pauses != old.pauses) applyPauses(new)
        _uiState.update { s ->
            s.copy(settings = new, timeline = s.document?.let { speechTimeline.timeline(it, s.speed) })
        }
    }

    private fun applyPauses(settings: AppSettings) {
        val cadence = ReadingCadence().scaled(settings.pauses.factor)
        engine.setCadence(cadence)
        speechTimeline = SpeechTimeline(cadence)
    }

    override fun onCleared() {
        // flush=true (commit) because viewModelScope is already cancelled here.
        persistResumeNow(_uiState.value.currentSentence, flush = true)
        media.release()
        engine.shutdown()
    }

    private companion object {
        const val KEY_SENTENCE = "lector.currentSentence"
        const val RESUME_STEP = 10
        const val KEY_SPEED = "lector.speed"
        const val KEY_LIBRARY_SORT = "lector.librarySort"
        // Clamp a stored value so a corrupt/edited pref can't produce silent or absurd speech.
        const val MIN_SPEED = 0.5f
        const val MAX_SPEED = 3.0f
        /** Longest wait for the new voice to start before saying it is on anyway. */
        const val VOICE_SWITCH_TIMEOUT_MS = 10_000L
        /** How long the voice status pill stays once settled. */
        const val VOICE_NOTICE_MS = 3_000L
    }
}
