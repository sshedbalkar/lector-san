package app.lector.ui

import android.os.SystemClock
import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.lector.R
import app.lector.ReaderViewModel
import app.lector.data.PrivacyMode
import app.lector.media.CoverArt
import kotlinx.coroutines.delay

private val SpotifyBlack = Color(0xFF121212)
private val Dim = Color.White.copy(alpha = 0.7f)

/** Lines of the current sentence shown before it is cut with "…"; the cover shrinks to make room. */
private const val SENTENCE_MAX_LINES = 6

/**
 * Full player shown over the lock screen while the app is reading (Spotify-style): generated
 * cover, title, page · % read and reading time, the sentence being read, an estimated progress bar, Back / Play-Pause /
 * Next and the six time skips. Only this screen is reachable while locked; [onUnlock] asks
 * the system to unlock before the rest of the app appears. On a short screen (a phone on its
 * side) the cover goes and the skips flank Back / Play / Next in one row, as in the reader.
 */
@Composable
fun LockScreenPlayer(viewModel: ReaderViewModel, onUnlock: () -> Unit) {
    val state by viewModel.uiState.collectAsState()
    val doc = state.document
    val timeline = state.timeline
    // Privacy mode: nothing on this screen reveals what is being read.
    val hide = state.settings.privacyMode
    val title = if (hide) PrivacyMode.TITLE else state.title ?: PASTED_TITLE
    val appName = stringResource(R.string.app_name)
    val coverSeed = if (hide) appName else state.title ?: PASTED_TITLE
    val accent = Color(CoverArt.accentColor(coverSeed))
    val cover = remember(coverSeed, appName) { CoverArt.render(coverSeed, brand = appName).asImageBitmap() }
    val last = doc?.sentences?.lastIndex ?: 0

    // Estimated position: the current sentence's start, advanced in real time while playing.
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    val sentenceStartedAt = remember(state.currentSentence, state.isPlaying) { SystemClock.elapsedRealtime() }
    LaunchedEffect(state.isPlaying) {
        while (state.isPlaying) {
            now = SystemClock.elapsedRealtime()
            delay(250)
        }
    }
    val total = timeline?.totalMs ?: 0L
    val position = timeline?.let {
        val into = if (state.isPlaying) (now - sentenceStartedAt).coerceIn(0, it.durationOf(state.currentSentence)) else 0
        it.startOf(state.currentSentence) + into
    } ?: 0L
    var dragging by remember { mutableStateOf<Float?>(null) }
    val compact = LocalConfiguration.current.screenHeightDp < COMPACT_CONTROLS_HEIGHT_DP

    @Composable
    fun skip(seconds: Int, label: String, description: String, modifier: Modifier) {
        OutlinedButton(
            onClick = { viewModel.skipSeconds(seconds) },
            enabled = if (seconds < 0) state.currentSentence > 0 else state.currentSentence < last,
            contentPadding = PaddingValues(horizontal = 0.dp, vertical = 8.dp),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = Color.White,
                disabledContentColor = Color.White.copy(alpha = 0.3f),
            ),
            modifier = modifier.semantics { contentDescription = description },
        ) { Text(label, maxLines = 1, style = MaterialTheme.typography.labelLarge) }
    }

    @Composable
    fun transport() {
        RoundIcon(R.drawable.ic_page_back, "Back", enabled = state.currentSentence > 0, onClick = viewModel::pageBack)
        IconButton(
            onClick = viewModel::playPause,
            enabled = state.engineReady,
            colors = IconButtonDefaults.iconButtonColors(containerColor = Color.White, contentColor = Color.Black),
            modifier = Modifier.size(if (compact) 64.dp else 72.dp).clip(CircleShape),
        ) {
            Icon(
                painterResource(if (state.isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
                contentDescription = if (state.isPlaying) "Pause" else "Play",
                modifier = Modifier.size(36.dp),
            )
        }
        RoundIcon(R.drawable.ic_page_next, "Next", enabled = state.currentSentence < last, onClick = viewModel::pageNext)
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(accent, accent.copy(alpha = 0.55f).compositeOver(SpotifyBlack), SpotifyBlack))),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                .padding(horizontal = 24.dp, vertical = 12.dp)
                // Fallback for screens shorter still: scroll rather than clip the controls.
                .then(if (compact) Modifier.verticalScroll(rememberScrollState()) else Modifier),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "NOW READING",
                    color = Dim, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onUnlock) { Text("Unlock", color = Color.White, fontWeight = FontWeight.Bold) }
            }

            // Cover: square, as large as both the width and the remaining height allow.
            if (!compact) {
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                    Image(
                        bitmap = cover,
                        contentDescription = null,
                        modifier = Modifier
                            .size(minOf(maxWidth, maxHeight))
                            .shadow(16.dp, RoundedCornerShape(8.dp))
                            .clip(RoundedCornerShape(8.dp)),
                    )
                }
            }

            Column(Modifier.fillMaxWidth()) {
                Text(
                    title, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                // Page · % read (same rule as the reader, D-040), and the session's reading time (D-045).
                val page = if (state.pages.isNotEmpty()) "Page ${state.pageIndex + 1} of ${state.pages.size}" else appName
                val percent = progressPercent(timeline, state.currentSentence, sentenceCount = doc?.sentences?.size ?: 0)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (percent != null) "$page · $percent% read" else page,
                        color = Dim, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    ReadingTimer(
                        state.readingClock,
                        Modifier.padding(start = 12.dp),
                        color = Dim,
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp),
                    )
                }
            }

            // The sentence being read — Lector's equivalent of Spotify's lyrics card.
            doc?.sentences?.getOrNull(state.currentSentence)?.takeUnless { hide }?.let { sentence ->
                // Medium, so the document's bold (and italic, underline, strikethrough) still shows.
                Text(
                    styledSentence(sentence.text, doc.emphasisOf(sentence.index)),
                    color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Medium, lineHeight = 24.sp,
                    maxLines = if (compact) 2 else SENTENCE_MAX_LINES, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 14.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.Black.copy(alpha = 0.25f))
                        .padding(14.dp),
                )
            }

            ThinSlider(
                value = (dragging ?: position.toFloat()).coerceIn(0f, maxOf(1f, total.toFloat())),
                onValueChange = { dragging = it },
                onValueChangeFinished = { dragging?.let { viewModel.seekToMs(it.toLong()) }; dragging = null },
                valueRange = 0f..maxOf(1f, total.toFloat()),
                color = Color.White,
                modifier = Modifier.padding(top = 8.dp),
            )
            Row(Modifier.fillMaxWidth()) {
                val shown = dragging?.toLong() ?: position
                Text(formatTime(shown), color = Dim, fontSize = 12.sp, modifier = Modifier.weight(1f))
                Text("-" + formatTime(total - shown), color = Dim, fontSize = 12.sp)
            }

            if (compact) {
                // −1m −10s −5s · Back Play Next · +5s +10s +1m
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) {
                        TIME_SKIPS.filter { it.first < 0 }.forEach { (s, l, d) -> skip(s, l, d, Modifier.weight(1f)) }
                    }
                    Spacer(Modifier.width(12.dp))
                    transport()
                    Spacer(Modifier.width(12.dp))
                    Row(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) {
                        TIME_SKIPS.filter { it.first > 0 }.forEach { (s, l, d) -> skip(s, l, d, Modifier.weight(1f)) }
                    }
                }
            } else {
                Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) { transport() }
                Row(Modifier.fillMaxWidth().padding(top = 12.dp), Arrangement.spacedBy(6.dp)) {
                    TIME_SKIPS.forEach { (s, l, d) -> skip(s, l, d, Modifier.weight(1f)) }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun RoundIcon(@DrawableRes icon: Int, description: String, enabled: Boolean, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        colors = IconButtonDefaults.iconButtonColors(contentColor = Color.White, disabledContentColor = Color.White.copy(alpha = 0.3f)),
        modifier = Modifier.size(56.dp),
    ) {
        Icon(painterResource(icon), contentDescription = description, modifier = Modifier.size(36.dp))
    }
}

/** m:ss, or h:mm:ss for long documents. */
internal fun formatTime(ms: Long): String {
    val s = (ms.coerceAtLeast(0) / 1000)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}
