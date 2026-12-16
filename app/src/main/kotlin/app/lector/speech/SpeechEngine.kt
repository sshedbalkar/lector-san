package app.lector.speech

import app.lector.core.Document
import kotlinx.coroutines.flow.StateFlow

/**
 * Where the highlight currently is. [wordStart]/[wordEnd] are offsets *within*
 * the sentence text (map to document offsets via Sentence.start); -1 = engine
 * gave no word-level callbacks (varies by system engine — degrade to
 * sentence-level highlighting).
 */
data class SpeechPosition(
    val sentenceIndex: Int,
    val wordStart: Int = -1,
    val wordEnd: Int = -1,
)

/** High-level engine status the UI can react to without knowing the implementation. */
enum class EngineStatus { INITIALIZING, READY, FAILED }

/** A selectable voice. [id] is the engine-stable identifier; [label] is human-facing. */
data class VoiceOption(
    val id: String,
    val label: String,
    val language: String,
)

/**
 * Android's text-to-speech settings: speech rate and pitch (1.0 = normal) and the default
 * engine ([engine] package, [engineLabel] display name; null when unknown).
 */
data class SystemSpeechSettings(
    val rate: Float = 1f,
    val pitch: Float = 1f,
    val engine: String? = null,
    val engineLabel: String? = null,
)

/**
 * Engine abstraction: SystemTtsEngine today, embedded sherpa-onnx
 * tomorrow — the reader must not care which is speaking.
 */
interface SpeechEngine {
    val status: StateFlow<EngineStatus>
    val speaking: StateFlow<Boolean>
    val position: StateFlow<SpeechPosition?>

    /** Emits true once when a document finishes speaking naturally (not on stop()). */
    val finished: StateFlow<Boolean>

    /** Offline voices the user can choose from (populated once the engine is ready). */
    val voices: StateFlow<List<VoiceOption>>

    /** Currently selected voice id, or null for the engine default. */
    val selectedVoiceId: StateFlow<String?>

    /**
     * True while speech is paused by a transient interruption (call, alarm, timer, navigation
     * prompt) and will resume when it ends. Cleared by [speak], [stop] and the resume itself.
     */
    val interrupted: StateFlow<Boolean>

    /**
     * Called on the main thread when an interruption ends: the owner should [speak] again from
     * its current position (it may have moved, or speed/voice changed, meanwhile).
     */
    var onInterruptionEnded: (() -> Unit)?

    /** Choose a voice by [VoiceOption.id]; null restores the engine default. Persisted. */
    fun selectVoice(id: String?)

    /** Android's text-to-speech settings, read now (the user may change them at any time). */
    fun systemSettings(): SystemSpeechSettings

    /**
     * Rate and pitch to use instead of Android's (a loaded voice preset); null = Android's.
     * Applies from the next [speak].
     */
    fun setTuning(rate: Float?, pitch: Float?)

    /** The base speech rate in use: the [setTuning] rate, else Android's. */
    fun baseRate(): Float

    /**
     * Start speaking [document] from [fromSentence] at [rate] × [baseRate] (1.0 = normal).
     * Setting a rate on the engine replaces Android's rate for this app, so the app's speed
     * is applied relative to it, never instead of it.
     */
    fun speak(document: Document, fromSentence: Int, rate: Float)

    /** Stop speech immediately. The caller retains the resume position. */
    fun stop()

    /** Use [cadence] for the pauses after sentences queued from now on. */
    fun setCadence(cadence: app.lector.core.ReadingCadence)

    /** Release all engine resources. The instance is unusable afterwards. */
    fun shutdown()
}
