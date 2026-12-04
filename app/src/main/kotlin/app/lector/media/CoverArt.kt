package app.lector.media

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface

/**
 * Generated "album art" for a document: a gradient in a colour derived from the title, with
 * the title's initials. Documents have no artwork, and a stable per-title cover makes the
 * lock-screen and system media player recognisable (Spotify-style). Shared by the media
 * session and the lock-screen player so both show the same cover.
 */
object CoverArt {

    /** Stable accent colour for [title] (ARGB). */
    fun accentColor(title: String): Int {
        val hue = ((title.hashCode().toLong() and 0xFFFFFFFFL) % 360).toFloat()
        return Color.HSVToColor(floatArrayOf(hue, 0.55f, 0.62f))
    }

    /** The cover gradient's dark end for [title] (ARGB): the accent's hue, much darker. */
    fun shadeColor(title: String): Int =
        Color.HSVToColor(FloatArray(3).also { Color.colorToHSV(accentColor(title), it); it[2] = 0.22f })

    /** Cover for [title]; [brand] (the app name) is printed small along the bottom. */
    fun render(title: String, brand: String, sizePx: Int = 512): Bitmap {
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val accent = accentColor(title)
        val size = sizePx.toFloat()

        val dark = shadeColor(title)
        canvas.drawRect(0f, 0f, size, size, Paint().apply {
            shader = LinearGradient(0f, 0f, size, size, accent, dark, Shader.TileMode.CLAMP)
        })

        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            textSize = size * 0.36f
        }
        val baseline = size / 2 - (text.descent() + text.ascent()) / 2
        canvas.drawText(initials(title), size / 2, baseline, text)

        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(170, 255, 255, 255)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            textSize = size * 0.07f
            letterSpacing = 0.25f
        }
        // Shrink a long name to fit the cover width with a margin.
        val label = brand.uppercase()
        val maxWidth = size * 0.85f
        val width = brandPaint.measureText(label)
        if (width > maxWidth) brandPaint.textSize *= maxWidth / width
        canvas.drawText(label, size / 2, size * 0.9f, brandPaint)
        return bitmap
    }

    /** Up to two initials from the title's words ("Not Quite Dead Yet" → "NQ"); "♪" if none. */
    fun initials(title: String): String =
        title.split(Regex("""[^\p{L}\p{N}]+"""))
            .filter { it.isNotEmpty() }
            .take(2)
            .joinToString("") { it.take(1).uppercase() }
            .ifEmpty { "♪" }
}
