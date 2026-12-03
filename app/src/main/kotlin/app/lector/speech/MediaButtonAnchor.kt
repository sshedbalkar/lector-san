package app.lector.speech

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack

/**
 * Plays silence from Lector's own process while it reads aloud, so headset and Bluetooth
 * media buttons reach Lector (D-024).
 *
 * Android routes media buttons to the media session of the app that is *playing audio*, and
 * it attributes audio by process. Speech is rendered by the TTS engine's process (e.g.
 * Google Speech Services), so without this Lector never counts as playing and the buttons
 * go to whichever app played last. A looping static buffer of zeros costs almost nothing,
 * is inaudible, and needs no permission.
 */
internal class MediaButtonAnchor(private val attributes: AudioAttributes) {

    private var track: AudioTrack? = null

    @Synchronized
    fun start() {
        if (track != null) return
        track = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(attributes)
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(FRAMES * 2)
                .build()
                .apply {
                    write(ShortArray(FRAMES), 0, FRAMES) // one second of silence
                    setLoopPoints(0, FRAMES, -1)        // looped forever, no refills
                    play()
                }
        }.getOrNull()
    }

    @Synchronized
    fun stop() {
        track?.let { runCatching { it.stop() }; it.release() }
        track = null
    }

    private companion object {
        const val SAMPLE_RATE = 8000
        const val FRAMES = SAMPLE_RATE
    }
}
