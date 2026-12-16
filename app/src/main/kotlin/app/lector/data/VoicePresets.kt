package app.lector.data

/**
 * Named voice settings the user saved: the voice, pauses between sentences, and the speech
 * rate and pitch from Android's text-to-speech settings (1.0 = normal) at the time. [engine] /
 * [engineLabel] name the text-to-speech engine the voice belongs to (package / display name);
 * apps can't switch the system engine, so loading only warns when it differs.
 */
data class VoicePreset(
    val name: String,
    /** Null = "Default (system)". */
    val voiceId: String?,
    /** Shown in the list and when the voice is no longer installed. */
    val voiceLabel: String,
    val pauses: PauseLength,
    val speechRate: Float,
    val pitch: Float,
    val engine: String? = null,
    val engineLabel: String? = null,
)

/**
 * Pure list operations and persistence format for [VoicePreset]s (unit-tested). Stored in
 * `lector_prefs` under [KEY] as text: a version line, then one preset per line, fields
 * tab-separated with `\` escapes. Unreadable lines are skipped, never fatal.
 */
object VoicePresets {
    const val KEY = "lector.voicePresets"
    const val MAX_NAME = 40
    const val MAX_PRESETS = 50
    const val MIN_TUNING = 0.1f
    const val MAX_TUNING = 6f
    private const val VERSION = "1"
    private const val FIELDS = 8

    /** A typed name made storable: trimmed, inner whitespace collapsed, at most [MAX_NAME] chars. */
    fun cleanName(raw: String): String =
        raw.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString(" ").take(MAX_NAME).trim()

    /** The preset with [name] (case-insensitive), if any. */
    fun find(list: List<VoicePreset>, name: String): VoicePreset? =
        list.firstOrNull { it.name.equals(cleanName(name), ignoreCase = true) }

    /** Adds [preset], replacing one with the same name (case-insensitive). */
    fun upsert(list: List<VoicePreset>, preset: VoicePreset): List<VoicePreset> =
        (list.filterNot { it.name.equals(preset.name, ignoreCase = true) } + preset).let(::sorted)

    fun remove(list: List<VoicePreset>, name: String): List<VoicePreset> =
        list.filterNot { it.name.equals(name, ignoreCase = true) }

    fun sorted(list: List<VoicePreset>): List<VoicePreset> = list.sortedBy { it.name.lowercase() }

    fun clampTuning(value: Float): Float =
        if (value.isNaN()) 1f else value.coerceIn(MIN_TUNING, MAX_TUNING)

    fun encode(list: List<VoicePreset>): String = buildString {
        append(VERSION)
        for (p in list) {
            append('\n')
            listOf(
                p.name, p.voiceId.orEmpty(), p.voiceLabel, p.pauses.name,
                p.speechRate.toString(), p.pitch.toString(), p.engine.orEmpty(), p.engineLabel.orEmpty(),
            ).joinTo(this, "\t") { escape(it) }
        }
    }

    fun decode(stored: String?): List<VoicePreset> {
        if (stored.isNullOrEmpty()) return emptyList()
        val lines = stored.split('\n')
        if (lines.first() != VERSION) return emptyList()
        val out = ArrayList<VoicePreset>()
        for (line in lines.drop(1)) {
            val f = line.split('\t').map(::unescape)
            if (f.size != FIELDS) continue
            val name = cleanName(f[0])
            if (name.isEmpty() || out.any { it.name.equals(name, ignoreCase = true) }) continue
            out.add(
                VoicePreset(
                    name = name,
                    voiceId = f[1].ifEmpty { null },
                    voiceLabel = f[2],
                    pauses = PauseLength.entries.firstOrNull { it.name == f[3] } ?: PauseLength.NORMAL,
                    speechRate = clampTuning(f[4].toFloatOrNull() ?: 1f),
                    pitch = clampTuning(f[5].toFloatOrNull() ?: 1f),
                    engine = f[6].ifEmpty { null },
                    engineLabel = f[7].ifEmpty { null },
                ),
            )
        }
        return sorted(out).take(MAX_PRESETS)
    }

    /** "1.25×"-style label for a rate or pitch. */
    fun formatTuning(value: Float): String {
        val rounded = Math.round(value * 100) / 100f
        val text = if (rounded == rounded.toInt().toFloat()) "${rounded.toInt()}.0" else rounded.toString()
        return "$text×"
    }

    private fun escape(s: String): String = buildString(s.length) {
        for (c in s) when (c) {
            '\\' -> append("\\\\")
            '\t' -> append("\\t")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            else -> append(c)
        }
    }

    private fun unescape(s: String): String {
        if ('\\' !in s) return s
        val out = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) {
                out.append(
                    when (s[i + 1]) {
                        't' -> '\t'
                        'n' -> '\n'
                        'r' -> '\r'
                        else -> s[i + 1]
                    },
                )
                i += 2
            } else {
                out.append(c)
                i++
            }
        }
        return out.toString()
    }
}
