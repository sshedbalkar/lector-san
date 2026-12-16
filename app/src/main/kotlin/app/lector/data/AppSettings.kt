package app.lector.data

import android.content.SharedPreferences

/** App colour theme. */
enum class ThemeMode(val label: String) { SYSTEM("System"), LIGHT("Light"), DARK("Dark") }

/** Reader text size: font size and line height in sp. */
enum class TextSize(val label: String, val fontSp: Float, val lineHeightSp: Float) {
    SMALL("Small", 16f, 27f),
    DEFAULT("Default", 19f, 32f),
    LARGE("Large", 23f, 38f),
    EXTRA_LARGE("Extra large", 27f, 44f),
}

/** Silence between sentences and paragraphs, as a multiple of the default cadence. */
enum class PauseLength(val label: String, val factor: Float) {
    SHORT("Short", 0.5f),
    NORMAL("Normal", 1.0f),
    LONG("Long", 1.75f),
}

/**
 * User settings. Pure Kotlin (encode/decode are plain string maps) so the persistence rules
 * are unit-tested; [SettingsStore] only moves the strings in and out of SharedPreferences.
 */
data class AppSettings(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val textSize: TextSize = TextSize.DEFAULT,
    val pauses: PauseLength = PauseLength.NORMAL,
    /** Hide the document title, cover initials and current sentence on the lock screen. */
    val privacyMode: Boolean = false,
    /** Show Lector's own player over the lock screen while reading aloud. */
    val lockScreenPlayer: Boolean = true,
    val keepScreenOn: Boolean = true,
    /**
     * Speech rate and pitch from a loaded voice preset (1.0 = normal), used instead of
     * Android's text-to-speech settings; null = follow Android's.
     */
    val speechRate: Float? = null,
    val pitch: Float? = null,
) {
    fun encode(): Map<String, String> = mapOf(
        KEY_THEME to theme.name,
        KEY_TEXT_SIZE to textSize.name,
        KEY_PAUSES to pauses.name,
        KEY_PRIVACY to privacyMode.toString(),
        KEY_LOCK_PLAYER to lockScreenPlayer.toString(),
        KEY_KEEP_SCREEN_ON to keepScreenOn.toString(),
        KEY_SPEECH_RATE to (speechRate?.toString() ?: FOLLOW_SYSTEM),
        KEY_PITCH to (pitch?.toString() ?: FOLLOW_SYSTEM),
    )

    companion object {
        const val KEY_THEME = "lector.theme"
        const val KEY_TEXT_SIZE = "lector.textSize"
        const val KEY_PAUSES = "lector.pauses"
        const val KEY_PRIVACY = "lector.privacyMode"
        const val KEY_LOCK_PLAYER = "lector.lockScreenPlayer"
        const val KEY_KEEP_SCREEN_ON = "lector.keepScreenOn"
        const val KEY_SPEECH_RATE = "lector.speechRate"
        const val KEY_PITCH = "lector.pitch"
        val KEYS = listOf(
            KEY_THEME, KEY_TEXT_SIZE, KEY_PAUSES, KEY_PRIVACY, KEY_LOCK_PLAYER, KEY_KEEP_SCREEN_ON,
            KEY_SPEECH_RATE, KEY_PITCH,
        )
        private const val FOLLOW_SYSTEM = "system"

        /** Missing or unrecognised values fall back to the defaults, never fail. */
        fun decode(get: (String) -> String?): AppSettings {
            val d = AppSettings()
            return AppSettings(
                theme = enumOr(get(KEY_THEME), d.theme),
                textSize = enumOr(get(KEY_TEXT_SIZE), d.textSize),
                pauses = enumOr(get(KEY_PAUSES), d.pauses),
                privacyMode = get(KEY_PRIVACY)?.toBooleanStrictOrNull() ?: d.privacyMode,
                lockScreenPlayer = get(KEY_LOCK_PLAYER)?.toBooleanStrictOrNull() ?: d.lockScreenPlayer,
                keepScreenOn = get(KEY_KEEP_SCREEN_ON)?.toBooleanStrictOrNull() ?: d.keepScreenOn,
                speechRate = tuning(get(KEY_SPEECH_RATE)),
                pitch = tuning(get(KEY_PITCH)),
            )
        }

        /** A stored rate/pitch; "system", missing or unreadable → null (follow Android). */
        private fun tuning(value: String?): Float? =
            value?.toFloatOrNull()?.takeUnless { it.isNaN() }?.let(VoicePresets::clampTuning)

        private inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
            enumValues<E>().firstOrNull { it.name == name } ?: default
    }
}

/**
 * What the lock screen and system media controls show instead of the document in privacy mode.
 * The cover is generated from the app name (@string/app_name) instead of the title.
 */
object PrivacyMode {
    const val TITLE = "Reading aloud"
}

/** Settings in the app's private preferences (same file as speed, sort and voice). */
class SettingsStore(private val prefs: SharedPreferences) {

    // Stored as strings so decode() sees one uniform shape; a value of the wrong type
    // (e.g. hand-edited) reads as missing and falls back to the default.
    fun load(): AppSettings = AppSettings.decode { key -> runCatching { prefs.getString(key, null) }.getOrNull() }

    fun save(settings: AppSettings) {
        prefs.edit().apply { settings.encode().forEach { (k, v) -> putString(k, v) } }.apply()
    }
}
