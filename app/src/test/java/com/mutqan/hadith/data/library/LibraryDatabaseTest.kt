package com.mutqan.hadith.data.library

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.mutqan.hadith.data.text.ArabicNormalizer
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Opens library_fixture.db, the small library tools/import_sunnah.py packs from real rows of the pinned sunnah.com dump
 * (`fixture`), the way the app opens the bundled one: Room must accept the packed file as its own.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LibraryDatabaseTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var db: LibraryDatabase
    private val dao get() = db.libraryDao()

    @Before
    fun open() {
        val file = File(context.cacheDir, "library_fixture.db")
        javaClass.classLoader!!.getResourceAsStream("library_fixture.db")!!.use { input ->
            file.outputStream().use { input.copyTo(it) }
        }
        db = LibraryDatabase.fromFile(context, file, name = "library-test.db")
    }

    @After
    fun close() {
        db.close()
        context.deleteDatabase("library-test.db")
    }

    @Test
    fun shelf_isInSunnahComOrder_withTitles() = runBlocking {
        val shelf = dao.collections()
        assertEquals(listOf("bukhari", "muslim", "abudawud", "tirmidhi", "riyadussalihin", "forty"), shelf.map { it.id })
        assertEquals("صحيح البخاري", shelf.first().title)
        assertTrue(shelf.first().hasChains)
        assertEquals(false, shelf.single { it.id == "riyadussalihin" }.hasChains)
        val books = dao.books("bukhari")
        assertEquals(listOf("1", "2"), books.map { it.bookNumber })
        assertEquals("كتاب بدء الوحى", books.first().title)
        assertEquals(4, books.first().hadithCount)
        assertEquals("sunnah.com", dao.meta("attribution"))
    }

    @Test
    fun hadith_hasItsSections_andItsChainFromTheCompilersTeacherToTheCompanion() = runBlocking {
        val hadith = dao.hadith(BUKHARI_1)!!
        assertEquals("1", hadith.hadithNumber)
        assertEquals(1, hadith.numberInBook)
        assertEquals(0, hadith.primaryChain)
        assertEquals(listOf("isnad", "matn"), dao.sections(BUKHARI_1).map { it.kind })
        assertTrue(dao.sections(BUKHARI_1)[1].text.startsWith("إِنَّمَا الأَعْمَالُ بِالنِّيَّاتِ"))

        val links = dao.links(BUKHARI_1)
        assertEquals(6, links.size)
        assertEquals("first", links.first().role)
        assertEquals("حدثنا", links.first().term)
        assertEquals("sahabi", links.last().role)
        assertEquals("سمعت", links.last().term)
        assertEquals("عمر بن الخطاب العدوي", dao.narrator(links.last().narratorId)!!.name)
        assertTrue(dao.narrator(links.last().narratorId)!!.isCompanion)
    }

    @Test
    fun tahwil_keepsBothChains_andTheCoNarratorStaysOnItsPartnersLine() = runBlocking {
        val hadith = dao.hadith(TIRMIDHI_2516)!!
        assertEquals(1, hadith.primaryChain)
        val first = dao.links(TIRMIDHI_2516).filter { it.chainIndex == 0 }
        val coNarrator = first.single { it.coNarrator }
        assertEquals("عبد الله بن لهيعة الحضرمي", dao.narrator(coNarrator.narratorId)!!.name)
        assertNull(coNarrator.term)
        assertEquals(listOf("isnad", "matn", "note"), dao.sections(TIRMIDHI_2516).map { it.kind })
    }

    @Test
    fun search_findsTheWordsAsTheUserTypesThem() = runBlocking {
        fun match(query: String) = ArabicNormalizer.searchTokens(query).joinToString(" ") { "$it*" }
        // Riyad as-Salihin opens with the same hadith.
        assertEquals(listOf(BUKHARI_1, RIYAD_1), dao.search(match("إنّما الأعمال بالنيّات"), limit = 50).sorted())
        assertTrue(dao.search(match("حَدَّثَنَا"), limit = 50).size > 1)
        assertEquals(emptyList<Long>(), dao.search(match("كلمةلاتوجد"), limit = 50))
    }

    private companion object {
        const val BUKHARI_1 = 100010L
        const val TIRMIDHI_2516 = 727010L
        const val RIYAD_1 = 1700010L
    }
}
