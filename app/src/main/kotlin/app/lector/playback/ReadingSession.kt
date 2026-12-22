package app.lector.playback

import android.app.Application
import android.content.Context
import android.net.Uri
import android.os.SystemClock
import app.lector.Loading
import app.lector.R
import app.lector.core.Document
import app.lector.core.EmphasisSpan
import app.lector.core.ReadingCadence
import app.lector.core.ReadingClock
import app.lector.core.ResumeRemap
import app.lector.core.Segmenter
import app.lector.core.SpeechTimeline
import app.lector.core.TextExtractor
import app.lector.core.Timeline
import app.lector.data.AppSettings
import app.lector.data.LibraryEntry
import app.lector.data.LibrarySort
import app.lector.data.LibraryStore
import app.lector.data.LibraryView
import app.lector.data.PrivacyMode
import app.lector.data.RESUME_FORMAT
import app.lector.data.SettingsStore
import app.lector.data.VoicePreset
import app.lector.data.VoicePresets
import app.lector.io.DocumentImporter
import app.lector.io.ImportResult
import app.lector.io.ImportedDoc
import app.lector.media.CarBrowseTree
import app.lector.media.MediaCommands
import app.lector.media.MediaSessionController
import app.lector.media.MediaSnapshot
import app.lector.speech.EngineStatus
import app.lector.speech.SpeechEngine
import app.lector.speech.SpeechPosition
import app.lector.speech.SystemTtsEngine
import app.lector.speech.VoiceOption
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Everything about reading aloud that outlives a screen (D-042). */
data class SessionState(
    val document: Document? = null,
    val title: String? = null,
    /** Library key of the open document; null for pasted/shared text. */
    val uri: String? = null,
    /** Bumped each time a (non-empty) document is loaded, so the UI can switch to it. */
    val docVersion: Int = 0,
    val engineStatus: EngineStatus = EngineStatus.INITIALIZING,
    val isPlaying: Boolean = false,
    /** Paused by a call, alarm, timer or navigation prompt; reading resumes when it ends. */
    val interrupted: Boolean = false,
    /** Time read aloud since the process started; runs only while [isPlaying] (D-045). */
    val readingClock: ReadingClock = ReadingClock(),
    val currentSentence: Int = 0,
    val wordStart: Int = -1,
    val wordEnd: Int = -1,
    val speed: Float = 1.0f,
    val voices: List<VoiceOption> = emptyList(),
    val selectedVoiceId: String? = null,
    val library: List<LibraryEntry> = emptyList(),
    val recents: List<LibraryEntry> = emptyList(),
    val libraryLoaded: Boolean = false,
    /** Non-null while a document is being opened (from the phone or the car). */
    val loading: Loading? = null,
    /** Last failed open started on the phone (shown as a dialog). */
    val importError: String? = null,
    /** Last failed request from the car / media controls (shown there, not on the phone). */
    val remoteError: String? = null,
    val sleepMinutes: Int = 0,
    /** Reader pages (sentence ranges), measured by the reader screen; empty until laid out. */
    val pages: List<IntRange> = emptyList(),
    /** Estimated sentence start times for the open document at the current speed. */
    val timeline: Timeline? = null,
    val settings: AppSettings = AppSettings(),
    /** Saved voice settings, by name. */
    val voicePresets: List<VoicePreset> = emptyList(),
) {
    /** Index of the page holding the current sentence (0 when pages are not known yet). */
    val pageIndex: Int get() = pages.indexOfLast { it.first <= currentSentence }.coerceAtLeast(0)
}

/**
 * The one reader of the process: speech engine, open document, library, settings and the
 * media session (lock screen, notification, headset, Android Auto). It lives as long as the
 * process, so playback no longer depends on an activity: Android Auto can browse the library
 * and start a book with the phone app closed (D-042). The reader screen's [app.lector.ReaderViewModel]
 * is a thin layer over it that adds screen-only state.
 *
 * Main thread only (UI, media session callbacks and the browser service all run there).
 */
class ReadingSession private constructor(private val app: Application) : MediaCommands {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val segmenter = Segmenter()
    /** Sentence numbering before format 4 (D-054), to carry saved positions over. */
    private val oldSegmenter by lazy { Segmenter(oldRules = true) }
    private var speechTimeline = SpeechTimeline()
    private val engine: SpeechEngine = SystemTtsEngine(app)
    val importer = DocumentImporter(app)
    val library = LibraryStore(app)

    // Same private prefs file the voice choice already lives in.
    private val prefs = app.getSharedPreferences("lector_prefs", Context.MODE_PRIVATE)
    private val settingsStore = SettingsStore(prefs)
    private val appName = app.getString(R.string.app_name)

    private val _state = MutableStateFlow(
        SessionState(
            speed = prefs.getFloat(KEY_SPEED, 1.0f).coerceIn(MIN_SPEED, MAX_SPEED),
            settings = settingsStore.load(),
            voicePresets = VoicePresets.decode(runCatching { prefs.getString(VoicePresets.KEY, null) }.getOrNull()),
        ),
    )
    val state: StateFlow<SessionState> = _state.asStateFlow()

    /** Word/sentence callbacks from the engine (the voice-switch notice waits on these). */
    val speechPosition: StateFlow<SpeechPosition?> get() = engine.position

    private var lastSavedSentence = 0
    /** Base speech rate (preset's or Android's), re-read when reading starts and when the app comes back. */
    private var baseRate = 1f
    /** Time estimates use the rate actually heard: the app's speed × the base rate. */
    private fun heardRate(speed: Float) = speed * baseRate
    private var sleepJob: Job? = null
    /** The document being opened; replaced by the next open, cancelled by [cancelLoading]. */
    private var loadJob: Job? = null

    private val _pasteDraft = MutableStateFlow("")
    /**
     * The Home paste box's text. Kept here (memory only, never written to disk) so it survives
     * leaving Home and activity re-creation for as long as the process lives.
     */
    val pasteDraft: StateFlow<String> = _pasteDraft.asStateFlow()

    fun setPasteDraft(text: String) { _pasteDraft.value = text }

    val media = MediaSessionController(app, this)

    init {
        applyPauses(_state.value.settings)
        engine.setTuning(_state.value.settings.speechRate, _state.value.settings.pitch)
        baseRate = engine.baseRate()
        scope.launch { _state.map(::mediaSnapshot).distinctUntilChanged().collect(media::update) }
        scope.launch { engine.status.collect { s -> _state.update { it.copy(engineStatus = s) } } }
        scope.launch {
            engine.speaking.collect { p ->
                _state.update { it.copy(isPlaying = p, readingClock = it.readingClock.runningIf(p, SystemClock.elapsedRealtime())) }
            }
        }
        scope.launch {
            engine.interrupted.collect { i ->
                _state.update { it.copy(interrupted = i) }
                if (i) persistResumeNow(_state.value.currentSentence)
            }
        }
        engine.onInterruptionEnded = ::resumeAfterInterruption
        scope.launch { engine.voices.collect { v -> _state.update { it.copy(voices = v) } } }
        scope.launch { engine.selectedVoiceId.collect { id -> _state.update { it.copy(selectedVoiceId = id) } } }
        scope.launch {
            engine.position.collect { pos ->
                if (pos != null) {
                    _state.update { it.copy(currentSentence = pos.sentenceIndex, wordStart = pos.wordStart, wordEnd = pos.wordEnd) }
                    maybePersistResume(pos.sentenceIndex)
                } else {
                    _state.update { it.copy(wordStart = -1, wordEnd = -1) }
                }
            }
        }
        scope.launch {
            engine.finished.collect { finished ->
                if (finished) {
                    _state.value.uri?.let { uri -> library.saveResume(uri, 0) }
                    _state.update { it.copy(currentSentence = 0, wordStart = -1, wordEnd = -1) }
                }
            }
        }
        scope.launch {
            library.entries.collect {
                _state.update { s -> s.copy(library = library.all(), recents = library.recents()) }
            }
        }
        scope.launch {
            library.load()
            _state.update { it.copy(libraryLoaded = true) }
        }
    }

    // ── Opening documents ─────────────────────────────────────────────────────

    /** Pasted/shared text has no backing file, so it isn't a library entry. */
    fun openText(text: String) {
        startLoading(Loading("Pasted text", "Preparing the text…"), fromCar = false) {
            loadText(text, title = null, uri = null, startSentence = 0)
        }
    }

    /** Open a document and resume its saved position; [play] starts reading when ready. */
    fun openUri(uri: Uri, play: Boolean = false, fromCar: Boolean = false) {
        startLoading(Loading("Opening…", "Opening the file…"), fromCar) {
            val name = withContext(Dispatchers.IO) { importer.nameOf(uri) }
            _state.update { s -> s.copy(loading = s.loading?.copy(title = name.substringBeforeLast('.'))) }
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
                is ImportResult.Failed -> _state.update {
                    if (fromCar) it.copy(remoteError = result.message) else it.copy(importError = result.message)
                }
                is ImportResult.Ok -> {
                    val doc = result.doc
                    val key = uri.toString()
                    importer.rememberFile(uri) // survive reboot in Recents
                    library.markOpened(key, doc.title, doc.format, System.currentTimeMillis())
                    loadText(doc.text, doc.title, key, startSentence = resumeSentence(uri, key, doc), emphasis = doc.emphasis)
                    if (play) playWhenReady()
                }
            }
        }
    }

    /**
     * Where to start [doc]. A saved position counts the sentences of the extraction that saved
     * it; the first open after extraction changed finds the same sentence in the current text,
     * once. Before 1.0.0, EPUB/HTML page `<title>`s were sentences (D-047); up to 1.1.1,
     * wrapped lines and source line breaks split sentences (D-053); before format 4, Romance
     * abbreviations ("Sr.", "Mme.") ended sentences (D-054), so old texts are segmented as then.
     */
    private suspend fun resumeSentence(uri: Uri, key: String, doc: ImportedDoc): Int {
        val saved = library.resumeFor(key)
        val from = library.resumeFormat(key)
        if (from >= RESUME_FORMAT) return saved
        val file = "file.${doc.format}"
        val titles = from < 2 && TextExtractor.readsHtml(file)
        val lineBreaks = from < 3 && TextExtractor.cleansLineBreaks(file)
        if (saved > 0 && (titles || lineBreaks)) {
            setLoadingMessage("Finding your place…", null)
            // Unreadable: keep the index and try again next open.
            val lines = doc.oldLineBreaksText ?: importer.legacyText(uri, keepPageTitle = false) ?: return saved
            val withTitles = if (titles) importer.legacyText(uri, keepPageTitle = true) ?: return saved else null
            val moved = withContext(Dispatchers.Default) {
                fun seg(t: String) = oldSegmenter.segment(TextExtractor.normalizeSpaces(t))
                val old = seg(lines)
                val index = if (withTitles != null) ResumeRemap.remap(seg(withTitles), old, saved) else saved
                ResumeRemap.remapByText(old, segmenter.segment(TextExtractor.normalizeSpaces(doc.text)), index)
            }
            library.saveResume(key, moved)
            library.markResumeCurrent(key)
            return moved
        }
        if (saved > 0) { // same text, sentences now joined after Romance abbreviations
            setLoadingMessage("Finding your place…", null)
            val moved = withContext(Dispatchers.Default) {
                val text = TextExtractor.normalizeSpaces(doc.text)
                ResumeRemap.remapByText(oldSegmenter.segment(text), segmenter.segment(text), saved)
            }
            library.saveResume(key, moved)
            library.markResumeCurrent(key)
            return moved
        }
        library.markResumeCurrent(key)
        return saved
    }

    /** Split [text] into sentences and make it the open document; [emphasis] is shown, not spoken. */
    private suspend fun loadText(
        text: String,
        title: String?,
        uri: String?,
        startSentence: Int,
        emphasis: List<EmphasisSpan> = emptyList(),
    ) {
        setLoadingMessage("Preparing the text…", null)
        val speed = _state.value.speed
        val (doc, times) = withContext(Dispatchers.Default) {
            // normalizeSpaces is one char for one, so emphasis offsets still fit.
            val d = segmenter.segment(TextExtractor.normalizeSpaces(text)).copy(emphasis = emphasis)
            d to speechTimeline.timeline(d, heardRate(speed))
        }
        if (doc.isEmpty) {
            _state.update { it.copy(document = null, title = title, uri = null, pages = emptyList(), timeline = null) }
            return
        }
        val start = startSentence.coerceIn(0, doc.sentences.lastIndex)
        lastSavedSentence = start
        _state.update {
            it.copy(
                document = doc,
                title = title,
                uri = uri,
                docVersion = it.docVersion + 1,
                currentSentence = start,
                wordStart = -1, wordEnd = -1,
                pages = emptyList(),
                timeline = times,
            )
        }
    }

    /**
     * Run [block] as the one open in progress: replaces (cancels) any earlier one, stops
     * speech, shows progress, and always clears it at the end (Cancel and failure included).
     */
    private fun startLoading(initial: Loading, fromCar: Boolean, block: suspend () -> Unit) {
        engine.stop()
        persistResumeNow(_state.value.currentSentence)
        loadJob?.cancel()
        _state.update { it.copy(loading = initial, importError = null, remoteError = null) }
        // Lazy start: loadJob is set before the body runs, so finally can tell whether it is current.
        val job = scope.launch(start = CoroutineStart.LAZY) {
            try {
                block()
            } finally {
                if (loadJob === coroutineContext[Job]) _state.update { it.copy(loading = null) }
            }
        }
        loadJob = job
        job.start()
    }

    private fun setLoadingMessage(message: String, progress: Float?) =
        _state.update { s -> s.copy(loading = s.loading?.copy(message = message, progress = progress)) }

    /** Cancel on the loading dialog: stop opening, stay where we were. */
    fun cancelLoading() {
        loadJob?.cancel()
        loadJob = null
        _state.update { it.copy(loading = null) }
    }

    /** Leave the reader: stop and close the document (the media controls go away). */
    fun close() {
        engine.stop()
        persistResumeNow(_state.value.currentSentence)
        _state.update { it.copy(document = null, uri = null, pages = emptyList(), timeline = null) }
    }

    /**
     * Remove a document from the library (Library and Recents, Android Auto too): its entry,
     * saved position, cached text and file grant. The file stays. If it is open, it is closed.
     */
    fun removeFromLibrary(uri: String) {
        if (_state.value.uri == uri) close()
        scope.launch {
            library.remove(uri)
            withContext(Dispatchers.IO) { importer.forget(Uri.parse(uri)) }
        }
    }

    /** Take a document off Recents; it stays in the library with its position. */
    fun removeFromRecents(uri: String) {
        scope.launch { library.removeFromRecents(uri) }
    }

    fun dismissImportError() = _state.update { it.copy(importError = null) }

    // ── Playback ──────────────────────────────────────────────────────────────

    /** Start speaking once the engine is ready (a cold start from the car may still be binding it). */
    private suspend fun playWhenReady() {
        val status = withTimeoutOrNull(ENGINE_READY_TIMEOUT_MS) { engine.status.first { it != EngineStatus.INITIALIZING } }
        if (status == EngineStatus.READY) play()
        else _state.update { it.copy(remoteError = "No speech engine available") }
    }

    fun playPause() {
        val s = _state.value
        val doc = s.document ?: return
        if (s.isPlaying) {
            engine.stop()
            persistResumeNow(s.currentSentence)
        } else {
            refreshSpeechRate()
            engine.speak(doc, s.currentSentence, s.speed)
        }
    }

    /**
     * Re-read the base speech rate (Android's may have changed in its settings): new time
     * estimates, and the current sentence restarts at the new rate if reading.
     */
    fun refreshSpeechRate() {
        val rate = engine.baseRate()
        if (rate == baseRate) return
        baseRate = rate
        val s = _state.value
        _state.update { it.copy(timeline = it.document?.let { d -> speechTimeline.timeline(d, heardRate(it.speed)) }) }
        if (s.isPlaying && s.document != null) engine.speak(s.document, s.currentSentence, s.speed)
    }

    fun seekTo(sentenceIndex: Int) {
        val s = _state.value
        val doc = s.document ?: return
        val index = sentenceIndex.coerceIn(0, doc.sentences.lastIndex)
        if (s.isPlaying) engine.speak(doc, index, s.speed)
        _state.update { it.copy(currentSentence = index, wordStart = -1, wordEnd = -1) }
        persistResumeNow(index)
    }

    fun skip(delta: Int) = seekTo(_state.value.currentSentence + delta)

    /** Skip by estimated listening time ([seconds] < 0 = back); lands on a sentence start. */
    override fun skipSeconds(seconds: Int) {
        val s = _state.value
        val doc = s.document ?: return
        val offset = if (s.isPlaying) s.wordStart.coerceAtLeast(0) else 0
        seekTo(speechTimeline.skip(doc, s.currentSentence, offset, seconds, heardRate(s.speed)))
    }

    fun setSpeed(speed: Float) {
        val s = _state.value
        _state.update { it.copy(speed = speed, timeline = it.document?.let { d -> speechTimeline.timeline(d, heardRate(speed)) }) }
        prefs.edit().putFloat(KEY_SPEED, speed).apply()
        if (s.isPlaying && s.document != null) engine.speak(s.document, s.currentSentence, speed)
    }

    /**
     * Change the voice. Returns true when it restarted the current sentence in the new voice
     * (reading was on), so the caller can say "Switching…" until it speaks.
     */
    fun selectVoice(id: String?): Boolean {
        engine.selectVoice(id)
        val s = _state.value
        val doc = s.document
        if (!s.isPlaying || doc == null) return false
        engine.speak(doc, s.currentSentence, s.speed)
        return true
    }

    fun setSleepTimer(minutes: Int) {
        sleepJob?.cancel()
        _state.update { it.copy(sleepMinutes = minutes) }
        if (minutes <= 0) return
        sleepJob = scope.launch {
            delay(minutes * 60_000L)
            engine.stop()
            persistResumeNow(_state.value.currentSentence)
            _state.update { it.copy(sleepMinutes = 0) }
        }
    }

    /** The reader reports its measured pages so Back/Next work from any surface. */
    fun setPages(pages: List<IntRange>) = _state.update { it.copy(pages = pages) }

    /** Previous page (or previous sentence before pages are measured). */
    override fun pageBack() {
        val s = _state.value
        val target = s.pages.getOrNull(s.pageIndex - 1)?.first
        if (target != null) seekTo(target) else if (s.pages.isEmpty()) skip(-1)
    }

    /** Next page (or next sentence before pages are measured). */
    override fun pageNext() {
        val s = _state.value
        val target = s.pages.getOrNull(s.pageIndex + 1)?.first
        if (target != null) seekTo(target) else if (s.pages.isEmpty()) skip(1)
    }

    /** Play; with nothing open (e.g. Play in the car), resume the most recent document. */
    override fun play() {
        val s = _state.value
        when {
            s.isPlaying -> Unit
            s.document != null -> playPause()
            s.loading == null -> scope.launch { resumeMostRecent() }
        }
    }

    /** Pause; during an interruption, cancels the pending resume. */
    override fun pause() {
        val s = _state.value
        when {
            s.isPlaying -> playPause()
            s.interrupted -> {
                engine.stop()
                persistResumeNow(s.currentSentence)
            }
        }
    }

    /** The call/alarm/prompt is over: carry on from where reading is now, at today's speed. */
    private fun resumeAfterInterruption() {
        val s = _state.value
        val doc = s.document ?: return
        if (!s.isPlaying) engine.speak(doc, s.currentSentence, s.speed)
    }

    /** Seek to an estimated time (lock-screen / system / car progress bar). */
    override fun seekToMs(ms: Long) {
        val timeline = _state.value.timeline ?: return
        seekTo(timeline.sentenceAt(ms))
    }

    /** A document picked in the car's browse list ([CarBrowseTree] ids). */
    override fun playFromMediaId(mediaId: String) {
        if (mediaId == CarBrowseTree.CONTINUE) {
            play()
            return
        }
        val uri = CarBrowseTree.uriOf(mediaId) ?: return
        if (uri == _state.value.uri && _state.value.document != null) {
            play()
            return
        }
        openUri(Uri.parse(uri), play = true, fromCar = true)
    }

    /** Voice search ("read Moby Dick on …"): best title match; empty query = resume. */
    override fun playFromSearch(query: String?) {
        if (query.isNullOrBlank()) {
            play()
            return
        }
        scope.launch {
            library.awaitReady()
            val match = LibraryView.arrange(library.all(), LibrarySort.RECENT, query).firstOrNull()
            if (match == null) _state.update { it.copy(remoteError = "Nothing in your library matches “$query”") }
            else playFromMediaId(CarBrowseTree.DOC_PREFIX + match.uri)
        }
    }

    private suspend fun resumeMostRecent() {
        library.awaitReady()
        val recent = library.recents(limit = 1).firstOrNull()
        if (recent == null) _state.update { it.copy(remoteError = "Open a document on your phone first") }
        else openUri(Uri.parse(recent.uri), play = true, fromCar = true)
    }

    // ── Settings ──────────────────────────────────────────────────────────────

    /** Change and persist settings; applies pause length to speech and the time estimates. */
    fun updateSettings(change: (AppSettings) -> AppSettings) {
        val old = _state.value.settings
        val new = change(old)
        if (new == old) return
        settingsStore.save(new)
        if (new.pauses != old.pauses) applyPauses(new)
        val tuningChanged = new.speechRate != old.speechRate || new.pitch != old.pitch
        if (tuningChanged) {
            engine.setTuning(new.speechRate, new.pitch)
            baseRate = engine.baseRate()
        }
        _state.update { s -> s.copy(settings = new, timeline = s.document?.let { speechTimeline.timeline(it, heardRate(s.speed)) }) }
        val s = _state.value
        // Heard at once, like a speed change (pauses apply from the next queued sentence).
        if (tuningChanged && s.isPlaying && s.document != null) engine.speak(s.document, s.currentSentence, s.speed)
    }

    // ── Voice presets ─────────────────────────────────────────────────────────

    /**
     * The voice settings in use now, as a preset named [name]: voice, pauses, and the rate and
     * pitch actually applied (a loaded preset's, else Android's), with Android's engine.
     */
    fun currentVoiceSettings(name: String = ""): VoicePreset {
        val s = _state.value
        val system = engine.systemSettings()
        val voiceLabel = s.selectedVoiceId?.let { id -> s.voices.firstOrNull { it.id == id }?.label } ?: DEFAULT_VOICE_LABEL
        return VoicePreset(
            name = VoicePresets.cleanName(name),
            voiceId = s.selectedVoiceId,
            voiceLabel = voiceLabel,
            pauses = s.settings.pauses,
            speechRate = VoicePresets.clampTuning(s.settings.speechRate ?: system.rate),
            pitch = VoicePresets.clampTuning(s.settings.pitch ?: system.pitch),
            engine = system.engine,
            engineLabel = system.engineLabel,
        )
    }

    /** Save the current voice settings as [name], replacing a preset of the same name. */
    fun saveVoicePreset(name: String): VoicePreset? {
        val preset = currentVoiceSettings(name).takeIf { it.name.isNotEmpty() } ?: return null
        val list = VoicePresets.upsert(_state.value.voicePresets, preset)
        if (list.size > VoicePresets.MAX_PRESETS) return null
        persistPresets(list)
        return preset
    }

    fun deleteVoicePreset(name: String) = persistPresets(VoicePresets.remove(_state.value.voicePresets, name))

    /**
     * Apply [preset]'s pauses, rate and pitch (the caller selects its voice, for the voice
     * notice). Returns what could not be restored as saved, for the user.
     */
    fun applyVoicePreset(preset: VoicePreset): List<String> {
        updateSettings { it.copy(pauses = preset.pauses, speechRate = preset.speechRate, pitch = preset.pitch) }
        val notes = ArrayList<String>()
        val system = engine.systemSettings()
        if (preset.engine != null && system.engine != null && preset.engine != system.engine) {
            val saved = preset.engineLabel ?: preset.engine
            val now = system.engineLabel ?: system.engine
            notes += "This preset was saved with the $saved speech engine; Android now uses $now. " +
                "To hear the same voice, choose $saved in Android's text-to-speech settings."
        }
        if (preset.voiceId != null && voiceMissing(preset.voiceId)) {
            notes += "The voice “${preset.voiceLabel}” isn't installed, so the default voice is used."
        }
        return notes
    }

    /** True when the voice list is known and [id] is not in it. */
    fun voiceMissing(id: String): Boolean {
        val voices = _state.value.voices
        return engine.status.value == EngineStatus.READY && voices.isNotEmpty() && voices.none { it.id == id }
    }

    private fun persistPresets(list: List<VoicePreset>) {
        prefs.edit().putString(VoicePresets.KEY, VoicePresets.encode(list)).apply()
        _state.update { it.copy(voicePresets = list) }
    }

    private fun applyPauses(settings: AppSettings) {
        val cadence = ReadingCadence().scaled(settings.pauses.factor)
        engine.setCadence(cadence)
        speechTimeline = SpeechTimeline(cadence)
    }

    // ── Resume persistence ────────────────────────────────────────────────────

    private fun maybePersistResume(sentence: Int) {
        // Throttle disk writes: save at most every RESUME_STEP sentences during playback.
        if (kotlin.math.abs(sentence - lastSavedSentence) >= RESUME_STEP) persistResumeNow(sentence)
    }

    /** Save the position now; [flush] writes synchronously (on the way out). */
    fun persistResumeNow(sentence: Int = _state.value.currentSentence, flush: Boolean = false) {
        lastSavedSentence = sentence
        val uri = _state.value.uri ?: return
        library.saveResume(uri, sentence, flush)
    }

    // ── Media controls ────────────────────────────────────────────────────────

    private fun mediaSnapshot(s: SessionState): MediaSnapshot? {
        val hide = s.settings.privacyMode
        fun shown(title: String) = if (hide) PrivacyMode.TITLE else title
        val doc = s.document
        val timeline = s.timeline
        if (doc == null || timeline == null) {
            // Nothing open: tell the car (or other controller) what is happening, if anything.
            return when {
                s.loading != null -> MediaSnapshot.status(shown(s.loading.title), coverSeed = if (hide) appName else s.loading.title, buffering = true)
                s.remoteError != null -> MediaSnapshot.status(s.remoteError, coverSeed = appName, error = s.remoteError)
                else -> null
            }
        }
        val title = s.title ?: "Pasted text"
        return MediaSnapshot(
            title = shown(title),
            coverSeed = if (hide) appName else title,
            isPlaying = s.isPlaying,
            interrupted = s.interrupted,
            positionMs = timeline.startOf(s.currentSentence),
            durationMs = timeline.totalMs,
            canGoBack = s.currentSentence > 0,
            canGoForward = s.currentSentence < doc.sentences.lastIndex,
        )
    }

    companion object {
        private const val RESUME_STEP = 10
        const val DEFAULT_VOICE_LABEL = "Default (system)"
        private const val KEY_SPEED = "lector.speed"
        // Clamp a stored value so a corrupt/edited pref can't produce silent or absurd speech.
        private const val MIN_SPEED = 0.5f
        private const val MAX_SPEED = 3.0f
        /** Longest wait for the TTS engine to bind before a car request gives up. */
        private const val ENGINE_READY_TIMEOUT_MS = 15_000L

        @Volatile private var instance: ReadingSession? = null

        /** The process-wide session, created on first use (activity, or Android Auto binding). */
        fun get(context: Context): ReadingSession =
            instance ?: synchronized(this) {
                instance ?: ReadingSession(context.applicationContext as Application).also { instance = it }
            }
    }
}
