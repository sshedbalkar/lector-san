package app.lector.ui

import android.content.Intent
import android.net.Uri
import android.speech.tts.TextToSpeech
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.layout
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.lector.R
import app.lector.ReaderUiState
import app.lector.ReaderViewModel
import app.lector.Screen
import app.lector.core.ReadingClock
import app.lector.core.EmphasisSpan
import app.lector.core.Sentence
import app.lector.core.Timeline
import app.lector.data.LibraryEntry
import app.lector.data.LibrarySort
import app.lector.media.CoverArt
import app.lector.speech.EngineStatus
import app.lector.speech.VoiceOption
import java.util.Calendar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val SPEEDS = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
private val SLEEP_OPTIONS = listOf(0, 5, 15, 30, 60)

/** Title used for pasted or shared text (reader header, lock-screen player, cover colour). */
internal const val PASTED_TITLE = "Pasted text"

/** Time-skip buttons: seconds (negative = back), visible label, spoken description. */
internal val TIME_SKIPS = listOf(
    Triple(-60, "−1m", "Back 1 minute"),
    Triple(-10, "−10s", "Back 10 seconds"),
    Triple(-5, "−5s", "Back 5 seconds"),
    Triple(5, "+5s", "Forward 5 seconds"),
    Triple(10, "+10s", "Forward 10 seconds"),
    Triple(60, "+1m", "Forward 1 minute"),
)

@Composable
fun ReaderScreen(viewModel: ReaderViewModel) {
    val state by viewModel.uiState.collectAsState()
    var showVoices by remember { mutableStateOf(false) }
    var showSleep by remember { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }

    // Pages live in the ViewModel so the reading pane, the bottom controls and the
    // lock-screen controls all agree.
    val pages = state.pages
    var scrub by remember(state.document) { mutableStateOf<Float?>(null) }

    // Multi-select picker: tap one file to read it, or long-press to select several.
    val openFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        viewModel.openUris(uris)
    }
    val openFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let(viewModel::chooseFolder)
    }

    // The reader is washed in the document's cover colour; Home and Library in the accent.
    val reading = state.screen == Screen.READER
    val tint = if (reading) Color(CoverArt.accentColor(state.title ?: PASTED_TITLE)) else MaterialTheme.colorScheme.primary
    Backdrop(tint = tint, strength = if (reading) 0.55f else 0.18f) {
        Scaffold(
            // Landscape puts the camera cutout on a side edge; keep content (not the backdrop)
            // clear of it. Portrait has no horizontal cutout inset, so nothing changes there.
            modifier = Modifier.windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)),
            containerColor = Color.Transparent,
            // A transparent container has no content colour of its own; without this text is black.
            contentColor = MaterialTheme.colorScheme.onBackground,
            topBar = {
                when (state.screen) {
                    Screen.READER -> ReaderHeader(
                        title = state.title ?: PASTED_TITLE,
                        readingClock = state.readingClock,
                        onHome = viewModel::showHome,
                        onSettings = { showSettings = true },
                    )
                    Screen.LIBRARY -> ScreenHeader("Your Library", onBack = viewModel::showHome) {
                        IconButton(onClick = { openFolder.launch(null) }) {
                            Icon(Icons.Filled.Add, contentDescription = "Add folder")
                        }
                        SettingsButton { showSettings = true }
                    }
                    Screen.HOME -> ScreenHeader(stringResource(R.string.app_title), maxLines = 2) {
                        SettingsButton { showSettings = true }
                    }
                }
            },
            bottomBar = {
                if (reading) {
                    ReaderControls(
                        state = state,
                        viewModel = viewModel,
                        pages = pages,
                        scrub = scrub,
                        onScrub = { scrub = it },
                        onScrubCommit = { scrub?.let { v -> viewModel.seekTo(v.toInt()) }; scrub = null },
                        onSleep = { showSleep = true },
                    )
                }
            },
        ) { padding ->
            // consumeWindowInsets: the screens below add imePadding themselves without padding the
            // bars twice. Android 15+ draws apps edge to edge and no longer resizes them for the keyboard.
            val modifier = Modifier.padding(padding).consumeWindowInsets(padding)
            when (state.screen) {
                Screen.READER -> state.document?.let { doc ->
                    PagedReader(
                        document = doc,
                        state = state,
                        scrub = scrub,
                        pages = pages,
                        onPages = viewModel::setPages,
                        onSentenceTap = viewModel::seekTo,
                        modifier = modifier,
                    )
                }
                Screen.LIBRARY -> LibraryScreen(
                    state, { viewModel.openUri(Uri.parse(it.uri)) }, { openFolder.launch(null) },
                    viewModel::setLibrarySort, viewModel::setLibraryQuery,
                    onRemove = { viewModel.removeFromLibrary(it.uri) },
                    modifier = modifier,
                )
                Screen.HOME -> HomeScreen(
                    state = state,
                    draft = viewModel.pasteDraft,
                    onDraftChange = viewModel::setPasteDraft,
                    onListen = viewModel::setPastedText,
                    onOpenFile = { openFile.launch(arrayOf("*/*")) },
                    onOpenFolder = { openFolder.launch(null) },
                    onOpenLibrary = viewModel::showLibrary,
                    onOpenRecent = { viewModel.openUri(Uri.parse(it.uri)) },
                    onRemoveRecent = { viewModel.removeFromRecents(it.uri) },
                    modifier = modifier,
                )
            }
        }
    }

    if (showSettings) {
        SettingsScreen(
            state = state,
            onChange = viewModel::updateSettings,
            onVoice = { showVoices = true },
            presets = remember(viewModel) {
                VoicePresetActions(
                    current = viewModel::currentVoiceSettings,
                    save = viewModel::saveVoicePreset,
                    load = viewModel::loadVoicePreset,
                    delete = viewModel::deleteVoicePreset,
                )
            },
            onClose = { showSettings = false },
        )
    }
    // After the Settings layer so it shows on top of it (voices are picked from Settings).
    state.voiceNotice?.let { notice ->
        Box(
            Modifier.fillMaxSize().statusBarsPadding().padding(top = 64.dp, start = 24.dp, end = 24.dp),
            contentAlignment = Alignment.TopCenter,
        ) { VoiceNoticePill(notice) }
    }
    if (showVoices) {
        VoiceDialog(
            state.voices,
            state.selectedVoiceId,
            loading = state.engineStatus == EngineStatus.INITIALIZING,
            onSelect = { viewModel.selectVoice(it); showVoices = false },
        ) { showVoices = false }
    }
    if (showSleep) {
        SleepDialog(state.sleepMinutes, { viewModel.setSleepTimer(it); showSleep = false }) { showSleep = false }
    }
    state.loading?.let { LoadingDialog(it, viewModel::cancelLoading) }
    state.importError?.let { message ->
        AlertDialog(
            onDismissRequest = viewModel::dismissImportError,
            confirmButton = { TextButton(onClick = viewModel::dismissImportError) { Text("OK") } },
            title = { Text("Can’t open file") },
            text = { Text(message) },
        )
    }
}

// ── Reader ────────────────────────────────────────────────────────────────────

private fun greeting(): String = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
    in 5..11 -> "Good morning"
    in 12..17 -> "Good afternoon"
    else -> "Good evening"
}

/** Now-playing header: down arrow back to Home, "Now reading" + title, reading time, Settings. */
@Composable
private fun ReaderHeader(title: String, readingClock: ReadingClock, onHome: () -> Unit, onSettings: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onHome) {
            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Home", modifier = Modifier.size(30.dp))
        }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("NOW READING", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        ReadingTimer(readingClock, Modifier.padding(start = 8.dp))
        SettingsButton(onSettings)
    }
}

@Composable
private fun PagedReader(
    document: app.lector.core.Document,
    state: ReaderUiState,
    scrub: Float?,
    pages: List<IntRange>,
    onPages: (List<IntRange>) -> Unit,
    onSentenceTap: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Pagination measures off the main thread, one measurer per worker (TextMeasurer's
    // cache is not thread-safe); the font resolver is.
    val fontResolver = LocalFontFamilyResolver.current
    val layoutDirection = LocalLayoutDirection.current
    val density = LocalDensity.current
    val newMeasurer = remember(fontResolver, density, layoutDirection) {
        { TextMeasurer(fontResolver, density, layoutDirection, cacheSize = 0) }
    }
    val size = state.settings.textSize
    val style = MaterialTheme.typography.bodyLarge.copy(fontSize = size.fontSp.sp, lineHeight = size.lineHeightSp.sp)
    val onSurface = MaterialTheme.colorScheme.onSurface
    val accent = MaterialTheme.colorScheme.primary

    BoxWithConstraints(modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 8.dp)) {
        val heightPx = with(density) { maxHeight.toPx() }.toInt()
        // Measurement must match how each sentence actually renders, or pages pack
        // too many and a line spills onto the next page. Each sentence Text has
        // horizontal=8dp, vertical=4dp inner padding inside its Surface. Only colour differs
        // between sentences (never size or weight), so one measuring style fits all; each
        // sentence is measured with its own emphasis (bold/italic), as it renders.
        val textWidthPx = with(density) { (maxWidth - 16.dp).toPx() }.toInt()
        val itemVPadPx = with(density) { 8.dp.toPx() } // 4dp top + 4dp bottom
        val paraGapPx = with(density) { 20.dp.toPx() }
        val gapPx = with(density) { 6.dp.toPx() }

        // Paginate in the background: a long book is tens of thousands of measurements
        // (seconds of work). On the main thread, yield() did not help: Compose's UI
        // dispatcher resumes the loop before input is handled, so big books froze the app
        // into an ANR.
        // Share of sentences measured so far, for the "Preparing pages" bar (written from
        // the measuring threads; Compose state may be written from any thread).
        var pageProgress by remember(document, textWidthPx, heightPx, style) { mutableFloatStateOf(0f) }
        LaunchedEffect(document, textWidthPx, heightPx, style) {
            if (textWidthPx <= 0 || heightPx <= 0) return@LaunchedEffect
            onPages(
                paginate(document, textWidthPx, heightPx, style, newMeasurer, itemVPadPx, paraGapPx, gapPx) {
                    pageProgress = it
                },
            )
        }

        val displaySentence = (scrub?.toInt() ?: state.currentSentence)
            .coerceIn(0, document.sentences.lastIndex)
        val pageIndex = pages.indexOfLast { it.first <= displaySentence }.coerceAtLeast(0)
        val range = pages.getOrNull(pageIndex)

        if (range == null) {
            // Non-modal: the header and controls stay usable (Listen works before pages exist).
            Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) {
                Text("Preparing pages…", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(12.dp))
                ProgressBar(pageProgress, Modifier.width(220.dp))
                Spacer(Modifier.height(6.dp))
                Subtle("${(pageProgress * 100).toInt()} %")
            }
        } else {
            // A page normally fits; verticalScroll is a safety net for a single
            // sentence taller than the screen.
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                for (i in range) {
                    val sentence = document.sentences[i]
                    val isCurrent = sentence.index == state.currentSentence
                    // Lyrics-style, three tones: already read faintest, still to come brighter,
                    // the sentence being read brightest on an accent wash.
                    Surface(
                        color = if (isCurrent) accent.copy(alpha = 0.18f) else Color.Transparent,
                        contentColor = when {
                            isCurrent -> onSurface
                            sentence.index < state.currentSentence -> onSurface.copy(alpha = READ_ALPHA)
                            else -> onSurface.copy(alpha = UPCOMING_ALPHA)
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().clickable { onSentenceTap(sentence.index) },
                    ) {
                        Text(
                            text = highlighted(sentence, document.emphasisOf(i), state, isCurrent, accent),
                            style = style,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                    Spacer(Modifier.height(if (sentence.endsParagraph) 20.dp else 6.dp))
                }
            }
        }
    }
}

/**
 * Greedily pack sentences into pages that fit [maxHeightPx]; each page is a
 * sentence-index range. [textWidthPx] is the actual text layout width (page width
 * minus the sentence's inner horizontal padding) and [itemVPadPx] the sentence's
 * inner vertical padding, so the measured height matches what renders — otherwise
 * pages overflow and a line spills onto the next page.
 */
private suspend fun paginate(
    document: app.lector.core.Document,
    textWidthPx: Int,
    maxHeightPx: Int,
    style: TextStyle,
    newMeasurer: () -> TextMeasurer,
    itemVPadPx: Float,
    paraGapPx: Float,
    gapPx: Float,
    onProgress: (Float) -> Unit,
): List<IntRange> = withContext(Dispatchers.Default) {
    val sentences = document.sentences
    if (sentences.isEmpty()) return@withContext emptyList()
    val measured = java.util.concurrent.atomic.AtomicInteger()

    // 1. Sentence heights are independent: measure them in parallel, a slice per worker.
    val heights = FloatArray(sentences.size)
    val workers = Runtime.getRuntime().availableProcessors().coerceIn(1, MAX_PAGINATION_WORKERS)
    val slice = (sentences.size + workers - 1) / workers
    coroutineScope {
        for (w in 0 until workers) {
            val from = w * slice
            val to = minOf(sentences.size, from + slice)
            if (from >= to) break
            launch {
                val measurer = newMeasurer()
                for (i in from until to) {
                    heights[i] = measurer.measure(
                        text = styledSentence(sentences[i].text, document.emphasisOf(i)),
                        style = style,
                        constraints = Constraints(maxWidth = textWidthPx),
                    ).size.height.toFloat()
                    if ((i - from) % PROGRESS_STEP == PROGRESS_STEP - 1) {
                        ensureActive() // stop promptly when the layout changes
                        onProgress(measured.addAndGet(PROGRESS_STEP) / sentences.size.toFloat())
                    }
                }
            }
        }
    }

    // 2. Pack them into pages in order.
    val pages = mutableListOf<IntRange>()
    var start = 0
    var height = 0f
    for (i in sentences.indices) {
        val gap = if (sentences[i].endsParagraph) paraGapPx else gapPx
        val itemHeight = heights[i] + itemVPadPx // full rendered height of this sentence
        if (height > 0f && height + itemHeight > maxHeightPx) {
            pages.add(start until i) // close the page before this sentence
            start = i
            height = 0f
        }
        height += itemHeight + gap
    }
    if (start < sentences.size) pages.add(start until sentences.size)
    pages
}

/** Pagination threads; leaves cores free for the UI and the speech engine. */
private const val MAX_PAGINATION_WORKERS = 4

/** Sentences measured between progress reports (and cancellation checks). */
private const val PROGRESS_STEP = 64

/**
 * Below this screen height (landscape phones) the reader controls use two rows instead of
 * four, so the page keeps room for more than a few lines.
 */
internal const val COMPACT_CONTROLS_HEIGHT_DP = 480

@Composable
private fun ReaderControls(
    state: ReaderUiState,
    viewModel: ReaderViewModel,
    pages: List<IntRange>,
    scrub: Float?,
    onScrub: (Float) -> Unit,
    onScrubCommit: () -> Unit,
    onSleep: () -> Unit,
) {
    val lastIndex = state.document?.sentences?.lastIndex ?: 0
    val displaySentence = (scrub?.toInt() ?: state.currentSentence).coerceIn(0, maxOf(0, lastIndex))
    val pageIndex = pages.indexOfLast { it.first <= displaySentence }.coerceAtLeast(0)
    val compact = LocalConfiguration.current.screenHeightDp < COMPACT_CONTROLS_HEIGHT_DP

    val pageLabel = if (pages.isNotEmpty()) "Page ${pageIndex + 1} of ${pages.size}" else " "
    val timeLeft = state.timeline?.let { formatTime(it.totalMs - it.startOf(displaySentence)) }
    val percent = progressPercent(state.timeline, displaySentence, sentenceCount = state.document?.sentences?.size ?: 0)
    // Go-to dialogs; each holds the value it opened on, so playback moving on doesn't change it.
    var goToPageFrom by remember { mutableStateOf<Int?>(null) }
    var goToPercentFrom by remember { mutableStateOf<Int?>(null) }
    // Time skips (estimated; land on sentence starts — see SpeechTimeline).
    val canGoBack = state.currentSentence > 0 || (state.isPlaying && state.wordStart > 0)
    val canGoForward = state.currentSentence < lastIndex

    // Book-length scrubber: drag to move through the whole book.
    val scrubber = @Composable { modifier: Modifier ->
        ThinSlider(
            value = (scrub ?: state.currentSentence.toFloat()).coerceIn(0f, maxOf(1f, lastIndex.toFloat())),
            onValueChange = onScrub,
            onValueChangeFinished = onScrubCommit,
            valueRange = 0f..maxOf(1f, lastIndex.toFloat()),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = modifier,
        )
    }
    // Tap the page label → go-to-page dialog (only once pages are measured).
    val pageLabelView = @Composable { modifier: Modifier ->
        Subtle(
            pageLabel,
            modifier
                .clip(RoundedCornerShape(4.dp))
                .clickable(enabled = pages.isNotEmpty(), onClickLabel = "Go to page") { goToPageFrom = pageIndex + 1 },
        )
    }
    val percentLabel = @Composable {
        percent?.let { p ->
            Subtle(
                "$p%",
                Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .clickable(onClickLabel = "Go to percentage") { goToPercentFrom = p }
                    .semantics { contentDescription = "$p percent read" },
            )
        }
    }
    val timeLeftLabel = @Composable {
        timeLeft?.let { Subtle("−$it", Modifier.semantics { contentDescription = "About $it left" }) }
    }
    // Page back · Listen/Pause · page next.
    val transport = @Composable {
        TransportIcon(R.drawable.ic_page_back, "Previous page", enabled = pageIndex > 0) {
            pages.getOrNull(pageIndex - 1)?.let { viewModel.seekTo(it.first) }
        }
        Spacer(Modifier.width(12.dp))
        PlayButton(state, viewModel::playPause)
        Spacer(Modifier.width(12.dp))
        TransportIcon(R.drawable.ic_page_next, "Next page", enabled = pageIndex < pages.lastIndex) {
            pages.getOrNull(pageIndex + 1)?.let { viewModel.seekTo(it.first) }
        }
    }
    val skip = @Composable { seconds: Int, label: String, description: String, modifier: Modifier ->
        SkipButton(label, description, enabled = if (seconds < 0) canGoBack else canGoForward, modifier) {
            viewModel.skipSeconds(seconds)
        }
    }

    Column(
        Modifier
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(top = 4.dp, bottom = 8.dp),
    ) {
        if (compact) {
            // Row 1: page · scrubber · time left.
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                pageLabelView(Modifier)
                scrubber(Modifier.weight(1f).padding(horizontal = 16.dp))
                percentLabel()
                Spacer(Modifier.width(8.dp))
                timeLeftLabel()
            }
            // Row 2: speed · back skips · transport · forward skips · sleep.
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                SpeedButton(state.speed, viewModel::setSpeed)
                Spacer(Modifier.width(12.dp))
                Row(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) {
                    TIME_SKIPS.filter { it.first < 0 }.forEach { (s, l, d) -> skip(s, l, d, Modifier.weight(1f)) }
                }
                Spacer(Modifier.width(12.dp))
                transport()
                Spacer(Modifier.width(12.dp))
                Row(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) {
                    TIME_SKIPS.filter { it.first > 0 }.forEach { (s, l, d) -> skip(s, l, d, Modifier.weight(1f)) }
                }
                Spacer(Modifier.width(12.dp))
                SleepButton(state.sleepMinutes, onSleep)
            }
        } else {
            scrubber(Modifier)
            // Page · percent read (centred) · time left. Pulled up into the empty lower half of
            // the scrubber's 48 dp touch area, so the row sits just under the track.
            Row(Modifier.fillMaxWidth().pullUp(SCRUBBER_ROW_PULL), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) { pageLabelView(Modifier) }
                percentLabel()
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { timeLeftLabel() }
            }
            // Transport: speed · page back · Listen/Pause · page next · sleep.
            Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    SpeedButton(state.speed, viewModel::setSpeed)
                }
                transport()
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                    SleepButton(state.sleepMinutes, onSleep)
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), Arrangement.spacedBy(6.dp)) {
                TIME_SKIPS.forEach { (s, l, d) -> skip(s, l, d, Modifier.weight(1f)) }
            }
        }
    }

    // Dismissing either dialog moves nothing: reading carries on where it is.
    goToPageFrom?.let { from ->
        GoToDialog(
            title = "Go to page",
            label = "Page",
            unit = "",
            current = from,
            range = 1..maxOf(1, pages.size),
            onGo = { page ->
                goToPageFrom = null
                pages.getOrNull(page - 1)?.let { viewModel.seekTo(it.first) }
            },
            onDismiss = { goToPageFrom = null },
        )
    }
    goToPercentFrom?.let { from ->
        GoToDialog(
            title = "Go to percentage",
            label = "Percent",
            unit = "%",
            current = from,
            range = 0..100,
            onGo = { p ->
                goToPercentFrom = null
                val count = state.document?.sentences?.size ?: 0
                sentenceForPercent(state.timeline, p, count)?.let(viewModel::seekTo)
            },
            onDismiss = { goToPercentFrom = null },
        )
    }
}

/**
 * How far through the book [sentence] is, 0–100, like the scrubber: the first sentence is 0 %,
 * the last 100 %. Weighted by estimated speech time when [timeline] matches the document (long
 * sentences count for more), else by sentence count. Rounds down, but 0 % only at the first
 * sentence and 100 % only at the last. Null for an empty document.
 */
internal fun progressPercent(timeline: Timeline?, sentence: Int, sentenceCount: Int): Int? {
    if (sentenceCount <= 0) return null
    val last = sentenceCount - 1
    val s = sentence.coerceIn(0, last)
    if (s == 0) return 0
    if (s == last) return 100
    val (done, span) = if (timeline != null && timeline.sentenceCount == sentenceCount && timeline.startOf(last) > 0) {
        timeline.startOf(s) to timeline.startOf(last)
    } else {
        s.toLong() to last.toLong()
    }
    return (done * 100 / span).toInt().coerceIn(1, 99)
}

/**
 * The sentence to jump to for [percent] (0–100): the one whose [progressPercent] is nearest,
 * the earliest on a tie, so going to the % shown lands where it reads that % again. 0 → first
 * sentence, 100 → last. Null for an empty document.
 */
internal fun sentenceForPercent(timeline: Timeline?, percent: Int, sentenceCount: Int): Int? {
    if (sentenceCount <= 0) return null
    val p = percent.coerceIn(0, 100)
    fun pct(i: Int) = progressPercent(timeline, i, sentenceCount)!!
    // First sentence reading at least p % (percent never decreases along the book).
    var lo = 0
    var hi = sentenceCount - 1
    while (lo < hi) {
        val mid = (lo + hi) ushr 1
        if (pct(mid) >= p) hi = mid else lo = mid + 1
    }
    return if (lo > 0 && p - pct(lo - 1) <= pct(lo) - p) lo - 1 else lo
}

/** [input] as a whole number in [range], or null (empty, not a number, out of range, too long). */
internal fun parseInRange(input: String, range: IntRange): Int? =
    input.trim().toIntOrNull()?.takeIf { it in range }

/**
 * Asks for a number in [range] ("Go to page" / "Go to percentage"), prefilled with [current]
 * and selected, so typing replaces it. Only digits can be typed; out-of-range input shows an
 * error and disables Go. Go (button or keyboard) calls [onGo]; Cancel, back or outside tap
 * calls [onDismiss].
 */
@Composable
private fun GoToDialog(
    title: String,
    label: String,
    unit: String,
    current: Int,
    range: IntRange,
    onGo: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val start = current.coerceIn(range).toString()
    var value by remember { mutableStateOf(TextFieldValue(start, TextRange(0, start.length))) }
    val number = parseInRange(value.text, range)
    val invalid = number == null && value.text.isNotEmpty()
    val bounds = "${range.first}$unit to ${range.last}$unit"
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { v -> value = v.copy(text = v.text.filter(Char::isDigit).take(MAX_GO_TO_DIGITS)) },
                singleLine = true,
                label = { Text("$label (${range.first}–${range.last})") },
                suffix = if (unit.isNotEmpty()) ({ Text(unit) }) else null,
                isError = invalid,
                supportingText = if (invalid) ({ Text("Enter a number from $bounds") }) else null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { number?.let(onGo) }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        },
        confirmButton = { TextButton(onClick = { number?.let(onGo) }, enabled = number != null) { Text("Go") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Digits a go-to field accepts; fits any page count and keeps `toIntOrNull` from overflowing. */
private const val MAX_GO_TO_DIGITS = 9

/** Lifts the content [by] and shortens its height to match, so what follows moves up too. */
private fun Modifier.pullUp(by: androidx.compose.ui.unit.Dp): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val pull = by.roundToPx().coerceAtMost(placeable.height)
    layout(placeable.width, placeable.height - pull) { placeable.place(0, -pull) }
}

/** How far the page · % · time row is pulled up under the scrubber track (portrait). */
private val SCRUBBER_ROW_PULL = 14.dp

/** Grey pill for a time skip ("−10s"); [description] is what screen readers say. */
@Composable
private fun SkipButton(label: String, description: String, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            contentColor = onSurface,
            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            disabledContentColor = onSurface.copy(alpha = 0.35f),
        ),
        contentPadding = PaddingValues(0.dp),
        modifier = modifier.height(38.dp).semantics { contentDescription = description },
    ) { Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1) }
}

/** Big round Listen/Pause button: inverted colours (white on dark, black on light). */
@Composable
private fun PlayButton(state: ReaderUiState, onClick: () -> Unit) {
    val description = when (state.engineStatus) {
        EngineStatus.INITIALIZING -> "Preparing voice"
        EngineStatus.FAILED -> "No speech engine"
        EngineStatus.READY -> if (state.isPlaying) "Pause" else "Listen"
    }
    val onSurface = MaterialTheme.colorScheme.onSurface
    Surface(
        onClick = onClick,
        enabled = state.engineReady,
        shape = CircleShape,
        color = if (state.engineReady) onSurface else onSurface.copy(alpha = 0.3f),
        contentColor = MaterialTheme.colorScheme.background,
        modifier = Modifier.size(64.dp).semantics { contentDescription = description },
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (state.engineStatus == EngineStatus.INITIALIZING) {
                CircularProgressIndicator(Modifier.size(26.dp), color = MaterialTheme.colorScheme.background, strokeWidth = 2.5.dp)
            } else {
                Icon(
                    painterResource(if (state.isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
                    contentDescription = null,
                    modifier = Modifier.size(34.dp),
                )
            }
        }
    }
}

@Composable
private fun TransportIcon(icon: Int, description: String, enabled: Boolean, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        colors = IconButtonDefaults.iconButtonColors(
            contentColor = MaterialTheme.colorScheme.onSurface,
            disabledContentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
        ),
        modifier = Modifier.size(52.dp),
    ) {
        Icon(painterResource(icon), contentDescription = description, modifier = Modifier.size(34.dp))
    }
}

/** Speed pill; opens a menu of [SPEEDS]. */
@Composable
private fun SpeedButton(speed: Float, onSpeed: (Float) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Surface(
            onClick = { open = true },
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            modifier = Modifier.semantics { contentDescription = "Reading speed ${formatSpeed(speed)}" },
        ) {
            Text(
                formatSpeed(speed),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            SPEEDS.forEach { s ->
                DropdownMenuItem(
                    text = { Text(formatSpeed(s)) },
                    onClick = { onSpeed(s); open = false },
                    trailingIcon = if (s == speed) ({ Icon(Icons.Filled.Check, contentDescription = "Selected") }) else null,
                )
            }
        }
    }
}

/** Moon icon; shows the minutes and turns accent while a sleep timer is set. */
@Composable
private fun SleepButton(minutes: Int, onClick: () -> Unit) {
    val active = minutes > 0
    TextButton(
        onClick = onClick,
        colors = ButtonDefaults.textButtonColors(
            contentColor = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        ),
        contentPadding = PaddingValues(horizontal = 10.dp),
        modifier = Modifier.semantics { contentDescription = if (active) "Sleep timer, $minutes minutes" else "Sleep timer" },
    ) {
        Icon(painterResource(R.drawable.ic_bedtime), contentDescription = null, modifier = Modifier.size(22.dp))
        if (active) {
            Spacer(Modifier.width(4.dp))
            Text("${minutes}m", style = MaterialTheme.typography.labelLarge)
        }
    }
}

// ── Home / Library ────────────────────────────────────────────────────────────

@Composable
private fun HomeScreen(
    state: ReaderUiState,
    /** Paste box text kept for the whole session (survives leaving Home). */
    draft: String,
    onDraftChange: (String) -> Unit,
    onListen: (String) -> Unit,
    onOpenFile: () -> Unit,
    onOpenFolder: () -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenRecent: (LibraryEntry) -> Unit,
    onRemoveRecent: (LibraryEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Typed into locally (no lag from a round trip) and written through, so the text is still
    // here after the reader or library has been open; rememberSaveable alone lost it.
    var input by remember { mutableStateOf(draft) }
    fun change(text: String) {
        input = text
        onDraftChange(text)
    }
    val clipboard = LocalClipboardManager.current

    // Layout: header on top, the paste box anchored to the bottom, and Recent filling all the
    // height in between. Recent's size depends on the screen, not on how many entries it has;
    // its list scrolls inside. Short windows (landscape phones) cannot split the height, so
    // the page scrolls there and Recent gets a fixed height instead.
    BoxWithConstraints(modifier.fillMaxSize()) {
        val compact = maxHeight < COMPACT_HOME_HEIGHT
        // compact is decided on the full height (BoxWithConstraints is outside imePadding), so
        // opening the keyboard does not flip the layout; the keyboard just shrinks Recent.
        Column(
            Modifier
                .fillMaxSize()
                .imePadding()
                .then(if (compact) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                .padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            if (state.engineStatus == EngineStatus.FAILED) {
                NoEngineNotice()
                Spacer(Modifier.height(16.dp))
            }
            // Greeting, with the session's reading time on the same line (D-045).
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    remember { greeting() },
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                ReadingTimer(state.readingClock, Modifier.padding(start = 12.dp))
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "What shall I read to you?",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            // Shortcut tiles: one row, equal widths.
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ShortcutTile("Open file", painterResource(R.drawable.ic_file), onOpenFile, Modifier.weight(1f))
                ShortcutTile("Open folder", painterResource(R.drawable.ic_folder), onOpenFolder, Modifier.weight(1f))
                if (state.library.isNotEmpty()) {
                    ShortcutTile("Library", painterResource(R.drawable.ic_library), onOpenLibrary, Modifier.weight(1f))
                }
            }
            Spacer(Modifier.height(8.dp))
            Subtle("TXT, Markdown, EPUB, PDF and more: one file or a whole folder.", maxLines = 2)
            Spacer(Modifier.height(20.dp))

            Text("Continue reading", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(8.dp))
            RecentList(
                recents = state.recents,
                loaded = state.libraryLoaded,
                onOpen = onOpenRecent,
                onRemoveRecent = onRemoveRecent,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (compact) Modifier.height(COMPACT_RECENT_HEIGHT) else Modifier.weight(1f)),
            )
            Spacer(Modifier.height(12.dp))

            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 12.dp)) {
                    TextField(
                        value = input,
                        onValueChange = ::change,
                        modifier = Modifier.fillMaxWidth().height(116.dp),
                        placeholder = { Text("Paste or type text to listen to…") },
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                        ),
                    )
                    Row(Modifier.fillMaxWidth().padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        TonalPill("Paste", { clipboard.getText()?.text?.let(::change) }, icon = painterResource(R.drawable.ic_paste))
                        Spacer(Modifier.weight(1f))
                        PrimaryPill("Listen", { onListen(input) }, enabled = input.isNotBlank(), icon = painterResource(R.drawable.ic_play))
                    }
                }
            }
        }
    }
}

/**
 * Below this height the home screen scrolls instead of splitting the height (D-031): the header
 * and paste box take ~400 dp, so shorter windows would leave Recent too little room.
 */
private val COMPACT_HOME_HEIGHT = 600.dp
private val COMPACT_RECENT_HEIGHT = 200.dp

/** Recent documents, scrolling inside whatever height the home screen gives it. */
@Composable
private fun RecentList(
    recents: List<LibraryEntry>,
    loaded: Boolean,
    onOpen: (LibraryEntry) -> Unit,
    onRemoveRecent: (LibraryEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!loaded) {
        Box(modifier, contentAlignment = Alignment.Center) { InlineLoading("Loading your library…") }
        return
    }
    if (recents.isEmpty()) {
        Box(modifier, contentAlignment = Alignment.Center) {
            Text(
                "Documents you open will appear here.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }
    LazyColumn(modifier) {
        items(recents, key = { "recent:" + it.uri }) { entry ->
            // Off Recents at once: nothing is lost (it stays in the Library with its place).
            EntryRow(entry, onDelete = { onRemoveRecent(entry) }, deleteLabel = "Remove ${entry.title} from Recents") {
                onOpen(entry)
            }
        }
    }
}

@Composable
private fun LibraryScreen(
    state: ReaderUiState,
    onOpen: (LibraryEntry) -> Unit,
    onAddFolder: () -> Unit,
    onSort: (LibrarySort) -> Unit,
    onQuery: (String) -> Unit,
    onRemove: (LibraryEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    val shown = state.shownLibrary
    var removing by remember { mutableStateOf<LibraryEntry?>(null) }
    removing?.let { entry -> RemoveEntryDialog(entry, { onRemove(entry); removing = null }) { removing = null } }
    Column(modifier = modifier.fillMaxSize().imePadding().padding(horizontal = 20.dp, vertical = 8.dp)) {
        val count = when {
            state.libraryQuery.isBlank() -> plural(state.library.size, "book")
            else -> "${shown.size} of ${plural(state.library.size, "book")}"
        }
        Subtle(count)
        state.scanMessage?.let {
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (state.scanning) {
                    CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                }
                Subtle(it)
            }
        }
        if (state.library.size > 1) {
            Spacer(Modifier.height(10.dp))
            TextField(
                value = state.libraryQuery,
                onValueChange = onQuery,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = RoundedCornerShape(8.dp),
                placeholder = { Text("Search titles or type (epub, pdf…)") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (state.libraryQuery.isNotEmpty()) {
                        IconButton(onClick = { onQuery("") }) { Icon(Icons.Filled.Clear, contentDescription = "Clear search") }
                    }
                },
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
            )
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LibrarySort.entries.forEach { sort ->
                    SelectPill(sort.label, state.librarySort == sort) { onSort(sort) }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        if (state.library.isNotEmpty() && shown.isEmpty()) {
            Text(
                "No books match “${state.libraryQuery.trim()}”.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else if (!state.libraryLoaded) {
            InlineLoading("Loading your library…", Modifier.padding(vertical = 12.dp))
        } else if (state.library.isEmpty() && !state.scanning) {
            Text(
                "Your library is empty. Add a folder of books; " +
                    "${stringResource(R.string.app_name)} remembers everything it finds.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))
            PrimaryPill("Add folder", onAddFolder, icon = painterResource(R.drawable.ic_folder))
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                items(shown, key = { it.uri }) { entry ->
                    EntryRow(entry, onDelete = { removing = entry }, deleteLabel = "Remove ${entry.title} from the library") {
                        onOpen(entry)
                    }
                }
            }
        }
    }
}

private fun plural(n: Int, noun: String) = if (n == 1) "1 $noun" else "$n ${noun}s"

/**
 * Asks before removing [entry] from the library: its reading position is forgotten. The file
 * itself is never deleted.
 */
@Composable
private fun RemoveEntryDialog(entry: LibraryEntry, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Remove “${entry.title}” from your library?") },
        text = {
            Text(
                "It leaves Recents and the Library, and its reading position is forgotten. The file itself " +
                    "is not deleted; open it again, or scan its folder, to add it back.",
            )
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Remove") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Library/Recent row: cover, title, "FORMAT · Resume"; a bin button when [onDelete] is given. */
@Composable
private fun EntryRow(entry: LibraryEntry, onDelete: (() -> Unit)? = null, deleteLabel: String = "", onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverThumb(entry.title, 52.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                entry.title,
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val hint = buildString {
                if (entry.format.isNotBlank()) append(entry.format.uppercase())
                if (entry.sentenceIndex > 0) { if (isNotEmpty()) append(" · "); append("Resume") }
            }
            if (hint.isNotBlank()) Subtle(hint)
        }
        if (onDelete != null) {
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.Delete, contentDescription = deleteLabel, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

// ── Dialogs & shared bits ─────────────────────────────────────────────────────

@Composable
internal fun VoiceDialog(voices: List<VoiceOption>, selectedId: String?, loading: Boolean, onSelect: (String?) -> Unit, onDismiss: () -> Unit) {
    val options = remember(voices) { voices.distinctBy { it.id } }
    // Row of the current choice: 0 is "Default (system)"; voices follow it (and the
    // "Loading voices…" row while the engine starts).
    val selectedRow = options.indexOfFirst { it.id == selectedId }
        .let { if (it < 0) 0 else it + 1 + (if (loading) 1 else 0) }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = selectedRow)
    // Open with the current voice in the middle of the list where possible. The list is kept
    // invisible until then, so it does not flash at the wrong place.
    var centred by remember { mutableStateOf(selectedRow == 0) }
    LaunchedEffect(Unit) {
        if (centred) return@LaunchedEffect
        // The dialog is its own window: wait until the list has been laid out.
        snapshotFlow { listState.layoutInfo.visibleItemsInfo }.first { it.isNotEmpty() }
        val info = listState.layoutInfo
        val item = info.visibleItemsInfo.firstOrNull { it.index == selectedRow }
        if (item != null) {
            val viewport = info.viewportEndOffset - info.viewportStartOffset
            listState.scrollBy(-(viewport - item.size) / 2f) // the list clamps at its ends
        }
        centred = true
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        title = { Text("Voice") },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp).alpha(if (centred) 1f else 0f), state = listState) {
                item(key = "default-system") {
                    ChoiceRow("Default (system)", selectedId == null) { onSelect(null) }
                }
                // The engine lists its voices once it has started; say so instead of
                // showing only "Default" as if that were all.
                if (loading) {
                    item(key = "loading") { InlineLoading("Loading voices…", Modifier.padding(vertical = 12.dp)) }
                }
                // distinctBy + key: Android Voice.name is not unique (e.g. multiple
                // "zh" voices) — duplicate keys crash Compose ("Key zh was already used").
                // SystemTtsEngine already mints unique ids; this is defense in depth.
                items(options, key = { it.id }) { v ->
                    ChoiceRow(v.label, selectedId == v.id) { onSelect(v.id) }
                }
            }
        },
    )
}

@Composable
private fun SleepDialog(current: Int, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        title = { Text("Sleep timer") },
        text = {
            // Scrolls when the dialog is shorter than the list (landscape); otherwise "60 minutes" was squeezed out.
            Column(Modifier.verticalScroll(rememberScrollState())) {
                SLEEP_OPTIONS.forEach { m -> ChoiceRow(if (m == 0) "Off" else "$m minutes", current == m) { onPick(m) } }
            }
        },
    )
}

@Composable
private fun ChoiceRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().selectable(selected = selected, onClick = onClick).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun NoEngineNotice() {
    val context = LocalContext.current
    val appName = stringResource(R.string.app_name)
    Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text("No speech engine found", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
            Spacer(Modifier.height(6.dp))
            Text(
                "$appName needs a text-to-speech engine to read aloud. Install one " +
                    "(for example SherpaTTS or your device’s TTS), then reopen $appName.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Spacer(Modifier.height(12.dp))
            PrimaryPill("Install voice data", {
                runCatching {
                    context.startActivity(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            })
        }
    }
}

/** Text tone of sentences already read and still to come (the current one is full strength). */
private const val READ_ALPHA = 0.40f
private const val UPCOMING_ALPHA = 0.72f

/**
 * The sentence with its emphasis ([styledSentence]) and the spoken word marked. The word gets
 * colour and a background tint only, never weight or size: a bolder word is wider and would
 * shift every word after it on each step.
 */
private fun highlighted(
    sentence: Sentence,
    emphasis: List<EmphasisSpan>,
    state: ReaderUiState,
    isCurrent: Boolean,
    accent: Color,
): AnnotatedString {
    val text = sentence.text
    val styled = styledSentence(text, emphasis)
    if (!isCurrent || state.wordStart < 0 || state.wordStart >= text.length) return styled
    val end = state.wordEnd.coerceIn(state.wordStart + 1, text.length)
    return buildAnnotatedString {
        append(styled)
        addStyle(SpanStyle(color = accent, background = accent.copy(alpha = 0.08f)), state.wordStart, end)
    }
}

private fun formatSpeed(speed: Float): String =
    if (speed == speed.toInt().toFloat()) "${speed.toInt()}×" else "${speed}×"
