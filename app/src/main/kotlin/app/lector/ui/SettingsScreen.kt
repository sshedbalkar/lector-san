package app.lector.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.lector.R
import app.lector.ReaderUiState
import app.lector.data.AppSettings
import app.lector.data.PauseLength
import app.lector.data.TextSize
import app.lector.data.ThemeMode

/** Credits shown in Settings. Opening the link is the user's choice; the app itself never connects. */
private object Credits {
    const val ORIGINAL_AUTHOR = "QuantEmber"
    const val ORIGINAL_URL = "https://github.com/QuantEmber/lector"
    const val ORIGINAL_URL_LABEL = "github.com/QuantEmber/lector"
    const val FORK_URL = "https://github.com/sshedbalkar/lector-san"
    const val FORK_URL_LABEL = "github.com/sshedbalkar/lector-san"
    val COMPONENTS = listOf(
        "PdfBox-Android (Apache-2.0)" to "PDF text extraction",
        "AndroidX & Jetpack Compose (Apache-2.0)" to "app framework and UI",
        "Material icons (Apache-2.0)" to "settings and navigation icons",
    )
}

/** Opens [url] in the user's browser (their choice; Lector - San itself never connects). */
private fun openUrl(context: Context, url: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** Gear icon that opens Settings. */
@Composable
internal fun SettingsButton(onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(Icons.Filled.Settings, contentDescription = "Settings", tint = MaterialTheme.colorScheme.primary)
    }
}

/**
 * Full-screen settings, shown over whatever is open so reading continues underneath.
 * Every change is saved immediately ([onChange] → ViewModel → SharedPreferences).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsScreen(
    state: ReaderUiState,
    onChange: ((AppSettings) -> AppSettings) -> Unit,
    onVoice: () -> Unit,
    onClose: () -> Unit,
) {
    val settings = state.settings
    val context = LocalContext.current
    val appName = stringResource(R.string.app_name)
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Settings") },
                    navigationIcon = {
                        IconButton(onClick = onClose) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                )
            },
        ) { padding ->
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
            ) {
                Section("Reading")
                val voice = state.voices.firstOrNull { it.id == state.selectedVoiceId }?.label ?: "Default (system)"
                LinkRow(
                    title = "Voice",
                    summary = if (state.voices.isEmpty()) "No offline voices found" else voice,
                    enabled = state.voices.isNotEmpty(),
                    onClick = onVoice,
                )
                ChoiceRow("Text size", TextSize.entries, settings.textSize, { it.label }) { v -> onChange { it.copy(textSize = v) } }
                ChoiceRow("Pauses between sentences", PauseLength.entries, settings.pauses, { it.label }) { v ->
                    onChange { it.copy(pauses = v) }
                }
                LinkRow(
                    title = "Speech engine & voice downloads",
                    summary = "Android text-to-speech settings",
                    onClick = {
                        runCatching {
                            context.startActivity(Intent("com.android.settings.TTS_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                    },
                )

                Section("Appearance")
                ChoiceRow("Theme", ThemeMode.entries, settings.theme, { it.label }) { v -> onChange { it.copy(theme = v) } }

                Section("Lock screen & privacy")
                SwitchRow(
                    title = "Show player on lock screen",
                    summary = "The full player appears when you lock the phone while it is reading.",
                    checked = settings.lockScreenPlayer,
                ) { v -> onChange { it.copy(lockScreenPlayer = v) } }
                SwitchRow(
                    title = "Privacy mode",
                    summary = "Hide the document's title, cover and text on the lock screen. Media controls " +
                        "show “Reading aloud” instead (also in the notification shade).",
                    checked = settings.privacyMode,
                ) { v -> onChange { it.copy(privacyMode = v) } }

                Section("Playback")
                SwitchRow(
                    title = "Keep screen on while reading",
                    summary = "The screen stays awake while reading aloud.",
                    checked = settings.keepScreenOn,
                ) { v -> onChange { it.copy(keepScreenOn = v) } }

                Section("About")
                val version = runCatching {
                    context.packageManager.getPackageInfo(context.packageName, 0).versionName
                }.getOrNull() ?: "?"
                Text("$appName $version", style = MaterialTheme.typography.bodyLarge)
                Text(
                    "No ads, accounts, trackers, network access or permissions. Your documents and settings " +
                        "stay on this device. Free software (GPL-3.0).",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Section("Credits")
                LinkRow(
                    title = "Original app: Lector, by ${Credits.ORIGINAL_AUTHOR}",
                    summary = "$appName is built on Lector, the free, private text-to-speech reader created by " +
                        "${Credits.ORIGINAL_AUTHOR}. Thank you! ${Credits.ORIGINAL_URL_LABEL}",
                    onClick = { openUrl(context, Credits.ORIGINAL_URL) },
                )
                LinkRow(
                    title = "This version: $appName",
                    summary = "$appName is a modified version of Lector, distributed under the same license, " +
                        "the GNU General Public License v3.0. ${Credits.FORK_URL_LABEL}",
                    onClick = { openUrl(context, Credits.FORK_URL) },
                )
                Text("Open-source components", style = MaterialTheme.typography.bodyLarge)
                Credits.COMPONENTS.forEach { (name, use) ->
                    Text(
                        "• $name — $use",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun Section(title: String) {
    Spacer(Modifier.height(20.dp))
    Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
    Spacer(Modifier.height(4.dp))
    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
}

@Composable
private fun LinkRow(title: String, summary: String, enabled: Boolean = true, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(vertical = 12.dp),
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Text(summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SwitchRow(title: String, summary: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Switch) { onChange(!checked) }
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun <T> ChoiceRow(title: String, options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            options.forEach { option ->
                FilterChip(
                    selected = option == selected,
                    onClick = { onSelect(option) },
                    label = { Text(label(option), maxLines = 1) },
                    // Selection is never colour-only.
                    leadingIcon = if (option == selected) ({ Text("✓") }) else null,
                )
            }
        }
    }
}
