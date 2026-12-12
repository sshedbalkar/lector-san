package app.lector.ui

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import app.lector.Loading
import app.lector.R
import app.lector.VoiceNotice
import app.lector.core.ReadingClock
import app.lector.media.CoverArt
import kotlinx.coroutines.delay

/** True when the current scheme is the dark one. */
@Composable
internal fun isDarkScheme(): Boolean = MaterialTheme.colorScheme.background.luminance() < 0.5f

/**
 * Screen backdrop: [tint] fades into the background over the top of the screen, the way a
 * music player washes its now-playing screen in the album's colour. [strength] is the tint's
 * opacity at the very top in the dark scheme; the light scheme uses half.
 */
@Composable
internal fun Backdrop(tint: Color, strength: Float, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val bg = MaterialTheme.colorScheme.background
    val alpha = if (isDarkScheme()) strength else strength / 2
    val top = tint.copy(alpha = alpha).compositeOver(bg)
    Box(
        modifier.fillMaxSize().background(Brush.verticalGradient(0f to top, 0.5f to bg, 1f to bg)),
        content = content,
    )
}

/**
 * Generated cover for a document, drawn in Compose: the same colours and initials as the
 * lock-screen and media-session cover ([CoverArt]), without its brand line (too small here).
 */
@Composable
internal fun CoverThumb(title: String, size: Dp, modifier: Modifier = Modifier) {
    val colors = remember(title) { Color(CoverArt.accentColor(title)) to Color(CoverArt.shadeColor(title)) }
    val initials = remember(title) { CoverArt.initials(title) }
    val fontSize = with(LocalDensity.current) { (size * 0.36f).toSp() }
    Box(
        modifier
            .size(size)
            .background(Brush.linearGradient(listOf(colors.first, colors.second)), RoundedCornerShape(size / 12)),
        contentAlignment = Alignment.Center,
    ) {
        Text(initials, color = Color.White, fontSize = fontSize, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif, maxLines = 1)
    }
}

/** Header for Home, Library and Settings: optional back arrow, big bold title, actions. */
@Composable
internal fun ScreenHeader(
    title: String,
    onBack: (() -> Unit)? = null,
    maxLines: Int = 1,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = if (onBack == null) 20.dp else 4.dp, end = 8.dp, top = 12.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        onBack?.let {
            IconButton(onClick = it) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
        }
        Text(
            title,
            style = MaterialTheme.typography.headlineSmall,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        actions()
    }
}

/** Main action: accent-filled pill. */
@Composable
internal fun PrimaryPill(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, icon: Painter? = null) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
        ),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
        modifier = modifier,
    ) { PillContent(text, icon) }
}

/** Secondary action: grey pill. */
@Composable
internal fun TonalPill(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, icon: Painter? = null) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        modifier = modifier,
    ) { PillContent(text, icon) }
}

@Composable
private fun RowScope.PillContent(text: String, icon: Painter?) {
    icon?.let {
        Icon(it, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
    }
    Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1)
}

/**
 * One option of a choice (sort order, text size, theme…). Selected = accent fill plus a check
 * mark: the selection is never shown by colour alone.
 */
@Composable
internal fun SelectPill(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.heightIn(min = 36.dp).semantics {
            this.selected = selected
            role = Role.RadioButton
        },
    ) {
        Box(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
            Text(if (selected) "✓  $label" else label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}

/** Shortcut tile on Home: icon over a bold label on a grey card. */
@Composable
internal fun ShortcutTile(label: String, icon: Painter, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier,
    ) {
        Column(
            Modifier.fillMaxWidth().heightIn(min = 76.dp).padding(horizontal = 8.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(26.dp))
            Spacer(Modifier.size(6.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center, maxLines = 2)
        }
    }
}

/**
 * Progress scrubber drawn as a thin line with a small round thumb in [color] (the stock
 * Material slider's thick track and bar thumb overpower the player). Same touch target.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ThinSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Slider(
        value = value,
        onValueChange = onValueChange,
        onValueChangeFinished = onValueChangeFinished,
        valueRange = valueRange,
        modifier = modifier,
        thumb = { Box(Modifier.size(14.dp).background(color, CircleShape)) },
        track = { state ->
            val span = state.valueRange.endInclusive - state.valueRange.start
            val fraction = if (span > 0f) ((state.value - state.valueRange.start) / span).coerceIn(0f, 1f) else 0f
            Canvas(Modifier.fillMaxWidth().height(4.dp)) {
                val y = size.height / 2
                drawLine(color.copy(alpha = 0.25f), Offset(0f, y), Offset(size.width, y), size.height, StrokeCap.Round)
                drawLine(color, Offset(0f, y), Offset(size.width * fraction, y), size.height, StrokeCap.Round)
            }
        },
    )
}

/** A row's dimmed second line ("EPUB · Resume"). */
@Composable
internal fun Subtle(text: String, modifier: Modifier = Modifier, maxLines: Int = 1) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

/**
 * Delay before a loading indicator appears: quick loads finish without a flash, and anything
 * slower than a second is never left without feedback.
 */
internal const val LOADING_INDICATOR_DELAY_MS = 300L

/**
 * Modal "opening a document" dialog (D-036): title, what is happening, a progress bar
 * (determinate with a percentage when known) and Cancel. Back also cancels; tapping outside
 * does not. Appears after [LOADING_INDICATOR_DELAY_MS].
 */
@Composable
internal fun LoadingDialog(loading: Loading, onCancel: () -> Unit) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(LOADING_INDICATOR_DELAY_MS)
        visible = true
    }
    if (!visible) return
    AlertDialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(dismissOnClickOutside = false),
        confirmButton = {},
        dismissButton = { TextButton(onClick = onCancel) { Text("Cancel") } },
        title = { Text(loading.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(Modifier.fillMaxWidth()) {
                Text(
                    loading.message,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
                Spacer(Modifier.height(16.dp))
                ProgressBar(loading.progress)
                loading.progress?.let {
                    Spacer(Modifier.height(6.dp))
                    Subtle("${(it * 100).toInt()} %")
                }
            }
        },
    )
}

/** Thin accent progress bar; indeterminate when [progress] is null. */
@Composable
internal fun ProgressBar(progress: Float?, modifier: Modifier = Modifier.fillMaxWidth()) {
    val color = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    if (progress == null) {
        LinearProgressIndicator(modifier, color = color, trackColor = track)
    } else {
        LinearProgressIndicator(progress = { progress.coerceIn(0f, 1f) }, modifier = modifier, color = color, trackColor = track)
    }
}

/** Small inline spinner + dimmed text, for non-modal waits inside a screen. */
@Composable
internal fun InlineLoading(text: String, modifier: Modifier = Modifier) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(LOADING_INDICATOR_DELAY_MS)
        visible = true
    }
    if (!visible) return
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.material3.CircularProgressIndicator(
            Modifier.size(16.dp),
            strokeWidth = 2.dp,
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.width(10.dp))
        Subtle(text)
    }
}

/**
 * Status pill after a voice change (D-037): spinner while the new voice loads and the
 * current sentence restarts in it, then a check; or, when nothing is playing, when it will
 * be heard. Read out by screen readers.
 */
@Composable
internal fun VoiceNoticePill(notice: VoiceNotice, modifier: Modifier = Modifier) {
    val text = when (notice.stage) {
        VoiceNotice.Stage.SWITCHING -> "Switching to ${notice.label}…"
        VoiceNotice.Stage.NOW -> "Now reading in ${notice.label}"
        VoiceNotice.Stage.NEXT -> "Voice set to ${notice.label}. You’ll hear it when reading starts."
    }
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 6.dp,
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (notice.stage == VoiceNotice.Stage.SWITCHING) {
                androidx.compose.material3.CircularProgressIndicator(
                    Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary,
                )
            } else {
                Text("✓", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
            }
            Spacer(Modifier.width(10.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/**
 * Time read aloud this session (D-045): timer icon + `00:00`, growing to `1:00:00` and
 * `1d 00:00:00`. Ticks once a second, on the second, only while [clock] runs; holds still
 * while paused. Tabular digits, so the width doesn't jitter as it counts.
 */
@Composable
internal fun ReadingTimer(
    clock: ReadingClock,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    style: TextStyle = MaterialTheme.typography.labelLarge,
) {
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(clock) {
        now = SystemClock.elapsedRealtime()
        while (clock.isRunning) {
            delay(1000 - clock.elapsedAt(now) % 1000)
            now = SystemClock.elapsedRealtime()
        }
    }
    val elapsed = clock.elapsedAt(now)
    Row(
        modifier.semantics(mergeDescendants = true) {
            contentDescription = "Reading time this session: ${ReadingClock.describe(elapsed)}"
        },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.ic_timer), contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text(ReadingClock.format(elapsed), style = style.copy(fontFeatureSettings = "tnum"), color = color, maxLines = 1)
    }
}
