package app.lector.media

import app.lector.data.LibraryEntry
import app.lector.data.PrivacyMode

/** One row in Android Auto's browse screens; [playable] rows start reading, others open a list. */
data class CarItem(val id: String, val title: String, val subtitle: String?, val playable: Boolean)

/**
 * What Android Auto may browse (D-042). Pure Kotlin, unit-tested.
 *
 * Normal: the root holds two tabs, Recent (most recently opened first) and Library (by
 * title); each lists playable documents. Privacy mode (D-025): no titles anywhere, so the
 * root holds a single "Continue reading" item that resumes the most recent document.
 */
object CarBrowseTree {
    const val ROOT = "root"
    const val RECENT = "recent"
    const val LIBRARY = "library"
    const val CONTINUE = "continue"
    const val DOC_PREFIX = "doc:"

    /** Children of [parentId], or null if there is no such node. */
    fun children(
        parentId: String,
        recents: List<LibraryEntry>,
        library: List<LibraryEntry>,
        privacy: Boolean,
    ): List<CarItem>? = when (parentId) {
        ROOT -> when {
            privacy -> if (recents.isEmpty()) emptyList() else listOf(CarItem(CONTINUE, "Continue reading", PrivacyMode.TITLE, playable = true))
            else -> listOf(
                CarItem(RECENT, "Recent", null, playable = false),
                CarItem(LIBRARY, "Library", null, playable = false),
            )
        }
        RECENT -> if (privacy) emptyList() else recents.map(::document)
        LIBRARY -> if (privacy) emptyList() else library.sortedBy { it.title.lowercase() }.map(::document)
        else -> null
    }

    /** The library key of a document item, or null for any other id. */
    fun uriOf(mediaId: String): String? =
        mediaId.takeIf { it.startsWith(DOC_PREFIX) }?.removePrefix(DOC_PREFIX)?.takeIf { it.isNotEmpty() }

    private fun document(e: LibraryEntry) = CarItem(
        id = DOC_PREFIX + e.uri,
        title = e.title,
        subtitle = listOfNotNull(e.format.uppercase().ifBlank { null }, if (e.sentenceIndex > 0) "Resume" else null)
            .joinToString(" · ").ifBlank { null },
        playable = true,
    )
}

/**
 * Who may browse the library through [LectorMediaService] (D-042). Titles are private: only
 * this app, the system, apps preinstalled in the system image, and Android Auto signed by
 * Google may connect. Android Auto is a system app on Android 10+; on older phones it comes
 * from the Play Store, so its signing certificate is checked instead.
 */
object CarCallers {
    const val ANDROID_AUTO = "com.google.android.projection.gearhead"

    /** SHA-256 of Android Auto's signing certificate (Google), lowercase hex. */
    val ANDROID_AUTO_CERTS = setOf("1ca8dcc0bed3cbd872d2cb791200c0292ca9975768a82d676b8b424fb65b5295")

    /** android.os.Process.SYSTEM_UID, here so the rule is testable without Android. */
    private const val SYSTEM_UID = 1000

    fun allowed(callerUid: Int, myUid: Int, packageName: String, systemApp: Boolean, certSha256: Set<String>): Boolean =
        callerUid == myUid || callerUid == SYSTEM_UID || systemApp ||
            (packageName == ANDROID_AUTO && certSha256.any { it.lowercase() in ANDROID_AUTO_CERTS })
}
