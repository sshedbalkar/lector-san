package app.lector.media

import app.lector.data.LibraryEntry
import app.lector.data.PrivacyMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CarBrowseTreeTest {

    private val zebra = LibraryEntry("content://a/zebra", "Zebra Tales", "pdf", addedAt = 1, lastOpened = 30, sentenceIndex = 12)
    private val apple = LibraryEntry("content://a/apple", "apple pie", "epub", addedAt = 2, lastOpened = 20)
    private val mango = LibraryEntry("content://a/mango", "Mango", "", addedAt = 3)
    private val recents = listOf(zebra, apple)
    private val library = listOf(zebra, mango, apple)

    @Test
    fun `root has Recent and Library tabs`() {
        val root = CarBrowseTree.children(CarBrowseTree.ROOT, recents, library, privacy = false)!!
        assertEquals(listOf(CarBrowseTree.RECENT, CarBrowseTree.LIBRARY), root.map { it.id })
        assertTrue(root.none { it.playable })
    }

    @Test
    fun `recent keeps order, library sorts by title ignoring case`() {
        val recent = CarBrowseTree.children(CarBrowseTree.RECENT, recents, library, privacy = false)!!
        assertEquals(listOf("Zebra Tales", "apple pie"), recent.map { it.title })
        val lib = CarBrowseTree.children(CarBrowseTree.LIBRARY, recents, library, privacy = false)!!
        assertEquals(listOf("apple pie", "Mango", "Zebra Tales"), lib.map { it.title })
        assertTrue(lib.all { it.playable })
    }

    @Test
    fun `documents carry their uri and a short subtitle`() {
        val item = CarBrowseTree.children(CarBrowseTree.RECENT, recents, library, privacy = false)!!.first()
        assertEquals("doc:content://a/zebra", item.id)
        assertEquals("content://a/zebra", CarBrowseTree.uriOf(item.id))
        assertEquals("PDF · Resume", item.subtitle)
        val lib = CarBrowseTree.children(CarBrowseTree.LIBRARY, recents, library, privacy = false)!!
        assertEquals("EPUB", lib.first { it.title == "apple pie" }.subtitle)
        assertNull(lib.first { it.title == "Mango" }.subtitle) // no format, never opened
    }

    @Test
    fun `privacy mode shows no titles, only Continue reading`() {
        val root = CarBrowseTree.children(CarBrowseTree.ROOT, recents, library, privacy = true)!!
        assertEquals(1, root.size)
        assertEquals(CarBrowseTree.CONTINUE, root[0].id)
        assertTrue(root[0].playable)
        assertEquals(PrivacyMode.TITLE, root[0].subtitle)
        assertEquals(emptyList<CarItem>(), CarBrowseTree.children(CarBrowseTree.RECENT, recents, library, privacy = true))
        assertEquals(emptyList<CarItem>(), CarBrowseTree.children(CarBrowseTree.LIBRARY, recents, library, privacy = true))
        val allTitles = listOf(CarBrowseTree.ROOT, CarBrowseTree.RECENT, CarBrowseTree.LIBRARY)
            .flatMap { CarBrowseTree.children(it, recents, library, privacy = true)!! }.map { it.title }
        assertFalse(allTitles.any { it in library.map(LibraryEntry::title) })
    }

    @Test
    fun `privacy mode with nothing read yet is empty`() {
        assertEquals(emptyList<CarItem>(), CarBrowseTree.children(CarBrowseTree.ROOT, emptyList(), library, privacy = true))
    }

    @Test
    fun `empty library gives empty lists, unknown ids give null`() {
        assertEquals(emptyList<CarItem>(), CarBrowseTree.children(CarBrowseTree.LIBRARY, emptyList(), emptyList(), privacy = false))
        assertNull(CarBrowseTree.children("nope", recents, library, privacy = false))
        assertNull(CarBrowseTree.uriOf(CarBrowseTree.RECENT))
        assertNull(CarBrowseTree.uriOf("doc:"))
        assertNull(CarBrowseTree.uriOf(CarBrowseTree.CONTINUE))
    }

    @Test
    fun `callers - self, system and Google-signed Android Auto only`() {
        val me = 10123
        val gearheadCert = CarCallers.ANDROID_AUTO_CERTS.first()
        assertTrue(CarCallers.allowed(me, me, "app.lector", systemApp = false, certSha256 = emptySet()))
        assertTrue(CarCallers.allowed(1000, me, "android", systemApp = false, certSha256 = emptySet()))
        assertTrue(CarCallers.allowed(10200, me, "com.android.systemui", systemApp = true, certSha256 = emptySet()))
        assertTrue(CarCallers.allowed(10300, me, CarCallers.ANDROID_AUTO, systemApp = false, certSha256 = setOf(gearheadCert.uppercase())))
        // A Play-installed app pretending to be Android Auto, or any other app: refused.
        assertFalse(CarCallers.allowed(10300, me, CarCallers.ANDROID_AUTO, systemApp = false, certSha256 = setOf("00ff")))
        assertFalse(CarCallers.allowed(10400, me, "com.example.spy", systemApp = false, certSha256 = setOf(gearheadCert)))
    }
}
