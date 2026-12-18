package com.mutqan.hadith.data.library

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What the reader makes of the library's rows, over the fixture the import tool builds from real sunnah.com rows. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LibraryReaderTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var library: LibraryDatabase
    private lateinit var reader: LibraryReader

    @Before
    fun setUp() {
        library = LibraryFixture.open(context)
        reader = LibraryReader(library.libraryDao())
    }

    @After
    fun tearDown() = library.close()

    // -- Hadiths without a chain (UI review P0-3) ---------------------------------------------------------------------

    @Test
    fun aHadithHasAChainOnlyWhenItsCollectionGivesChainsAndOneReachesTheCompanion() = runBlocking {
        val noChain = setOf(
            LibraryFixture.BUKHARI_4_NO_CHAIN, LibraryFixture.MUSLIM_8B_NO_CHAIN,
            LibraryFixture.RIYAD_1_NO_CHAIN, LibraryFixture.RIYAD_2_NO_CHAIN, LibraryFixture.FORTY_30_NO_CHAIN,
            LibraryFixture.QUDSI_3, LibraryFixture.QUDSI_30, LibraryFixture.DIHLAWI_3, LibraryFixture.DIHLAWI_30,
        )
        val all = reader.hadiths(LibraryFixture.ALL_HADITHS)

        assertEquals(noChain, all.filter { !it.hadith.hasChain }.map { it.hadith.id }.toSet())
        // The query the screens use for records alone agrees with the hadiths themselves.
        assertEquals(noChain, reader.textOnlyHadithIds(LibraryFixture.ALL_HADITHS))
    }

    @Test
    fun theShelfMarksACollectionWithoutChainsAndItsBooks() = runBlocking {
        val groups = reader.groups()
        val riyad = groups.single { it.parentId == null && !it.hasChains }

        assertEquals("riyadussalihin", library.libraryDao().collections().single { -it.position.toLong() == riyad.id }.id)
        assertTrue(groups.filter { it.parentId == riyad.id }.isNotEmpty())
        assertTrue(groups.filter { it.parentId == riyad.id }.none { it.hasChains })
        // The Forty's Qudsi and ad-Dihlawi books (8 and 9) give none either, though their collection does.
        assertTrue(groups.filter { it.parentId != riyad.id && it.id != riyad.id && it.id != 8L && it.id != 9L }.all { it.hasChains })
    }

    @Test
    fun theShelfSaysTextOnlyOnACollectionWithoutChainsAndOnABookWithoutThemInACollectionThatHasSome() = runBlocking {
        val groups = reader.groups()
        val forty = groups.single { it.parentId == null && it.title == "الأربعينات" }
        val riyad = groups.single { it.parentId == null && it.title == "رياض الصالحين" }

        assertTrue(forty.hasChains)
        assertFalse(forty.showsTextOnly)
        assertTrue(riyad.showsTextOnly)
        assertFalse(groups.single { it.parentId == riyad.id }.showsTextOnly)
        // an-Nawawi's book has the borrowed chains; the other two have none.
        groups.single { it.id == 7L }.let {
            assertEquals(forty.id, it.parentId)
            assertTrue(it.hasChains)
            assertFalse(it.showsTextOnly)
        }
        listOf(8L, 9L).forEach { id ->
            val book = groups.single { it.id == id }
            assertEquals(forty.id, book.parentId)
            assertFalse(book.hasChains)
            assertTrue(book.showsTextOnly)
        }
        // Nothing else on the shelf says it.
        assertEquals(setOf(riyad.id, 8L, 9L), groups.filter { it.showsTextOnly }.map { it.id }.toSet())
    }

    // -- Hadiths by id -----------------------------------------------------------------------------------------------

    @Test
    fun hadithsComeInTheOrderTheyWereAskedFor() = runBlocking {
        val asked = listOf(LibraryFixture.ABU_DAWUD, LibraryFixture.BUKHARI_1, LibraryFixture.TIRMIDHI)

        assertEquals(asked, reader.hadiths(asked).map { it.hadith.id })
        assertEquals(asked.reversed(), reader.hadiths(asked.reversed()).map { it.hadith.id })
    }

    @Test
    fun anIdTheLibraryDoesNotHoldIsLeftOutAndARepeatedOneComesOnce() = runBlocking {
        val found = reader.hadiths(listOf(LibraryFixture.BUKHARI_2, 987_654L, LibraryFixture.BUKHARI_1, LibraryFixture.BUKHARI_2))

        assertEquals(listOf(LibraryFixture.BUKHARI_2, LibraryFixture.BUKHARI_1), found.map { it.hadith.id })
        assertNull(reader.hadith(987_654L))
        assertTrue(reader.hadiths(emptyList()).isEmpty())
    }

    @Test
    fun theHadithNumberIsTheBooksOwnText() = runBlocking {
        assertEquals("1", reader.hadith(LibraryFixture.BUKHARI_1)!!.hadith.hadithNumber)
        // sunnah.com's «8 a», written for the Arabic page (UI review P2-1).
        assertEquals("8 أ", reader.hadith(LibraryFixture.MUSLIM_8A)!!.hadith.hadithNumber)
        assertEquals("2516", reader.hadith(LibraryFixture.TIRMIDHI)!!.hadith.hadithNumber)
    }

    // -- The chain ---------------------------------------------------------------------------------------------------

    @Test
    fun theChainRunsFromTheCompilersTeacherToTheCompanion() = runBlocking {
        val sanad = reader.hadith(LibraryFixture.BUKHARI_1)!!.sanad

        assertEquals(listOf(4698L, 3443L, 8272L, 6796L, 5719L, 5913L), sanad.map { it.narrator.id })
        assertEquals(listOf(0, 1, 2, 3, 4, 5), sanad.map { it.orderIndex })
        assertEquals(
            listOf(LibraryReader.TEACHER_TIER) + List(4) { LibraryReader.NARRATOR_TIER } + LibraryReader.COMPANION_TIER,
            sanad.map { it.narrator.tier },
        )
        assertEquals("حدثنا", sanad.first().transmissionTerm)
        assertEquals("سمعت", sanad.last().transmissionTerm)
        assertEquals("عمر بن الخطاب العدوي", sanad.last().narrator.fullName)
        assertEquals("عمر بن الخطاب", sanad.last().narrator.primaryName)
    }

    @Test
    fun aNarratorIsNamedAsTheChainNamesHimAndByHisFullNameOnce() = runBlocking {
        val teacher = reader.hadith(LibraryFixture.BUKHARI_1)!!.sanad.first().narrator

        assertEquals("الحميدي عبد الله بن الزبير", teacher.fullName)
        assertEquals("الحميدي عبد الله بن الزبير", teacher.primaryName)
        val sufyan = reader.hadith(LibraryFixture.BUKHARI_1)!!.sanad[1].narrator
        assertEquals("سفيان", sufyan.primaryName)
        assertEquals("سفيان بن عيينة الهلالي", sufyan.fullName)
    }

    @Test
    fun theHadithsCompanionIsTheLastOfItsChain() = runBlocking {
        val aisha = reader.hadith(LibraryFixture.BUKHARI_2)!!

        assertEquals("عائشة بنت أبي بكر الصديق", aisha.hadith.sahabi)
        assertEquals(4049L, aisha.sanad.last().narrator.id)
        assertEquals(LibraryReader.COMPANION_TIER, aisha.sanad.last().narrator.tier)
    }

    @Test
    fun theChainOfTheMarkedPrimaryNarrationIsTheOneShownWithoutItsCoNarrators() = runBlocking {
        // Muslim 8 a has two narrations; the second is the primary one.
        val sanad = reader.hadith(LibraryFixture.MUSLIM_8A)!!.sanad

        assertEquals(listOf(5435L, 7561L, 6622L, 4740L, 8359L, 4967L, 5913L), sanad.map { it.narrator.id })
        assertEquals(LibraryReader.TEACHER_TIER, sanad.first().narrator.tier)
        // Abu Dawud's chain names a co-narrator (Hujr ibn Hujr) who is not a link of it.
        assertFalse(2312L in reader.hadith(LibraryFixture.ABU_DAWUD)!!.sanad.map { it.narrator.id })
    }

    @Test
    fun aHadithWithNoPrimaryChainHasAnEmptySanad() = runBlocking {
        listOf(
            LibraryFixture.BUKHARI_4_NO_CHAIN, LibraryFixture.MUSLIM_8B_NO_CHAIN,
            LibraryFixture.RIYAD_1_NO_CHAIN, LibraryFixture.RIYAD_2_NO_CHAIN,
        ).forEach { id ->
            val hadith = reader.hadith(id)!!
            assertTrue("$id has no chain", hadith.sanad.isEmpty())
            assertEquals("", hadith.hadith.sahabi)
        }
    }

    @Test
    fun aFortyHadithBorrowsTheChainOfTheNarrationItQuotesAndKeepsItsOwnWords() = runBlocking {
        val forty = reader.hadith(LibraryFixture.FORTY_3_BORROWED)!!
        val source = reader.hadith(LibraryFixture.BUKHARI_8)!!

        assertTrue(forty.hadith.hasChain)
        assertTrue(forty.sanad.isNotEmpty())
        assertEquals(source.sanad.map { it.narrator.id }, forty.sanad.map { it.narrator.id })
        assertEquals(source.hadith.sahabi, forty.hadith.sahabi)
        assertTrue(forty.hadith.sahabi.isNotEmpty())
        // The chain is headed by its collector, and the hadith says where it is taken from.
        assertEquals(source.hadith.sourceBook, forty.hadith.collector)
        assertEquals(LibraryFixture.BUKHARI_8, forty.hadith.chainFromId)
        assertEquals("bukhari", forty.hadith.chainFromCollection)
        assertEquals("8", forty.hadith.chainFromNumber)
        // The words are an-Nawawi's, filed in his book.
        assertEquals("الأربعينات", forty.hadith.sourceBook)
        assertTrue(forty.hadith.matnWithTashkeel, forty.hadith.matnWithTashkeel.contains("وَحَجِّ الْبَيْتِ"))
        assertFalse(forty.hadith.matnWithTashkeel == source.hadith.matnWithTashkeel)
        // A hadith whose chain is its own names no source.
        assertNull(source.hadith.chainFromId)
        assertEquals("", source.hadith.chainFromCollection)
        assertEquals("", source.hadith.chainFromNumber)
    }

    @Test
    fun aFortyHadithWithoutALinkedNarrationAndTheBooksWithoutChainsHaveNoChain() = runBlocking {
        listOf(
            LibraryFixture.FORTY_30_NO_CHAIN, LibraryFixture.QUDSI_3, LibraryFixture.QUDSI_30,
            LibraryFixture.DIHLAWI_3, LibraryFixture.DIHLAWI_30,
        ).forEach { id ->
            val hadith = reader.hadith(id)!!
            assertFalse("$id has no chain", hadith.hadith.hasChain)
            assertTrue("$id has no chain", hadith.sanad.isEmpty())
            assertNull(hadith.hadith.chainFromId)
        }
        val forty = listOf(
            LibraryFixture.FORTY_3_BORROWED, LibraryFixture.FORTY_30_NO_CHAIN, LibraryFixture.QUDSI_3, LibraryFixture.QUDSI_30,
            LibraryFixture.DIHLAWI_3, LibraryFixture.DIHLAWI_30,
        )
        assertEquals((forty - LibraryFixture.FORTY_3_BORROWED).toSet(), reader.textOnlyHadithIds(forty))
    }

    // -- What is written about a hadith -----------------------------------------------------------------------------

    @Test
    fun theTakhrijIsTheCollectionsTitleAndTheHadithsNumber() = runBlocking {
        assertEquals("صحيح البخاري 1", reader.hadith(LibraryFixture.BUKHARI_1)!!.hadith.takhrij)
        assertEquals("صحيح مسلم 8 أ", reader.hadith(LibraryFixture.MUSLIM_8A)!!.hadith.takhrij)
        assertEquals("سنن أبي داود 4607", reader.hadith(LibraryFixture.ABU_DAWUD)!!.hadith.takhrij)
        assertEquals("رياض الصالحين 1", reader.hadith(LibraryFixture.RIYAD_1_NO_CHAIN)!!.hadith.takhrij)
        reader.hadith(LibraryFixture.BUKHARI_1)!!.hadith.let {
            assertEquals("صحيح البخاري", it.sourceBook)
            assertEquals("صحيح البخاري", it.collector)
        }
    }

    @Test
    fun theChapterIsNamedWithoutItsLeadingBab() = runBlocking {
        assertEquals(
            "كَيْفَ كَانَ بَدْءُ الْوَحْىِ إِلَى رَسُولِ اللَّهِ صلى الله عليه وسلم",
            reader.hadith(LibraryFixture.BUKHARI_1)!!.hadith.chapter,
        )
        assertEquals("دُعَاؤُكُمْ إِيمَانُكُمْ", reader.hadith(LibraryFixture.BUKHARI_8)!!.hadith.chapter)
        assertEquals("فِي لُزُومِ السُّنَّةِ", reader.hadith(LibraryFixture.ABU_DAWUD)!!.hadith.chapter)
        // A chapter whose whole title is «باب» has no name to show.
        assertEquals("", reader.hadith(LibraryFixture.BUKHARI_2)!!.hadith.chapter)
        LibraryFixture.ALL_HADITHS.mapNotNull { reader.hadith(it)?.hadith?.chapter }.forEach { chapter ->
            assertFalse("«$chapter» keeps its «باب»", chapter.startsWith("باب "))
        }
    }

    @Test
    fun theGradeIsWhatTheLibraryGrades() = runBlocking {
        assertEquals("صحيح", reader.hadith(LibraryFixture.BUKHARI_1)!!.hadith.grade)
    }

    // -- The matn ----------------------------------------------------------------------------------------------------

    @Test
    fun theMatnOfBukhari1StartsAtTheWordsOfItsCompanionWhomTheNarratorHeard() = runBlocking {
        val matn = reader.hadith(LibraryFixture.BUKHARI_1)!!.hadith.matnWithTashkeel

        // Not «سمعت عمر بن الخطاب ـ رضى الله عنه ـ على المنبر قال»: that is Alqama speaking (UI review P1-4).
        assertTrue(matn, matn.startsWith("سَمِعْتُ رَسُولَ اللَّهِ صَلَّى اللَّهُ عَلَيْهِ وَسَلَّمَ يَقُولُ \"إِنَّمَا الأَعْمَالُ بِالنِّيَّاتِ"))
        assertFalse(matn.contains("عُمَرَ"))
        assertTrue(matn.endsWith("فَهِجْرَتُهُ إِلَى مَا هَاجَرَ إِلَيْهِ\""))
        // None of the names of the chain is in it.
        assertFalse(matn.contains("الْحُمَيْدِيُّ"))
        assertFalse(matn.contains("حَدَّثَنَا"))
    }

    @Test
    fun theMatnOfAHadithQuotedFromItsCompanionStartsWithTheWordThatLeadsToHim() = runBlocking {
        val matn = reader.hadith(LibraryFixture.BUKHARI_2)!!.hadith.matnWithTashkeel

        assertTrue(matn, matn.startsWith("عَنْ عَائِشَةَ"))
        assertTrue(matn.contains("أَحْيَانًا يَأْتِينِي مِثْلَ صَلْصَلَةِ الْجَرَسِ"))
        // The blessing on a Companion without its dashes; the dashes of an aside stay.
        assertTrue(matn, matn.contains(" رضى الله عنها "))
        assertFalse(matn, matn.contains("ـ رضى") || matn.contains("عنها ـ"))
        assertTrue(matn, matn.contains(" ـ وَهُوَ "))
        assertFalse(matn.contains("عَبْدُ اللَّهِ بْنُ يُوسُفَ"))
    }

    @Test
    fun noMatnHasAQuotationMarkLeftAlone() = runBlocking {
        // Qudsi 3 is the dump's own text, with a quotation inside a quotation and three marks in all.
        reader.hadiths(LibraryFixture.ALL_HADITHS - LibraryFixture.QUDSI_3).forEach { h ->
            val matn = h.hadith.matnWithTashkeel
            assertEquals("${h.hadith.id}: $matn", 0, matn.count { it == '"' } % 2)
            assertFalse("${h.hadith.id} starts with a lone mark", matn.startsWith("\"") && matn.count { it == '"' } == 1)
        }
    }

    @Test
    fun theCleanMatnIsTheMatnWithoutItsTashkeel() = runBlocking {
        val h = reader.hadith(LibraryFixture.BUKHARI_1)!!.hadith

        assertTrue(h.matnClean, h.matnClean.startsWith("سمعت رسول الله"))
        assertFalse(h.matnClean.any { it in '\u064B'..'\u0652' })
    }

    @Test
    fun aHadithWithNoMarkedMatnIsItsWholeText() = runBlocking {
        val matn = reader.hadith(LibraryFixture.RIYAD_1_NO_CHAIN)!!.hadith.matnWithTashkeel

        assertTrue(matn, matn.contains("إنما الأعمال بالنيات"))
    }

    @Test
    fun aHadithGivenOnlyAsANoteIsItsNote() = runBlocking {
        val matn = reader.hadith(LibraryFixture.BUKHARI_4_NO_CHAIN)!!.hadith.matnClean

        assertTrue(matn, matn.startsWith("قال ابن شهاب"))
    }

    @Test
    fun aQuotationMarkStandsAgainstTheWordsItQuotes() {
        assertEquals("قال \"إنما الأعمال بالنيات\". ثم", MatnText.tidy("قال \" إنما الأعمال بالنيات \". ثم"))
        assertEquals("فقال \"نعم\" و\"لا\"", MatnText.tidy("فقال \" نعم \" و\" لا \""))
    }

    @Test
    fun theBlessingOnTheProphetIsVowelledOnlyInAVowelledMatn() {
        val vowelled = "قَالَ رَسُولُ اللَّهِ صلى الله عليه وسلم إِنَّمَا الأَعْمَالُ بِالنِّيَّاتِ"
        assertEquals("قَالَ رَسُولُ اللَّهِ صَلَّى اللَّهُ عَلَيْهِ وَسَلَّمَ إِنَّمَا الأَعْمَالُ بِالنِّيَّاتِ", MatnText.tidy(vowelled))
        val bare = "قال رسول الله صلى الله عليه وسلم إنما الأعمال بالنيات"
        assertEquals(bare, MatnText.tidy(bare))
    }

    @Test
    fun theDashesAroundABlessingOnACompanionGoAndADashLeftAtTheStartToo() {
        assertEquals("عن أنس رضى الله عنه قال", MatnText.tidy("عن أنس ـ رضى الله عنه ـ قال"))
        assertEquals("عن عمر رضي الله عنه يخطب", MatnText.tidy("عن عمر - رضي الله عنه - يخطب"))
        assertEquals("يُقْسِمُ لَنَزَلَتْ", MatnText.tidy("ـ يُقْسِمُ لَنَزَلَتْ"))
    }

    @Test
    fun aMatnThatOnlyPointsBackToTheHadithBeforeItIsKnown() {
        assertTrue(MatnText.pointsBack("يُقْسِمُ لَنَزَلَتْ هَؤُلاَءِ الآيَاتُ يَوْمَ بَدْرٍ. نَحْوَهُ"))
        assertTrue(MatnText.pointsBack("وَإِذَا قَالَ حِينَ يُصْبِحُ فَمَاتَ مِنْ يَوْمِهِ \". مِثْلَهُ."))
        assertTrue(MatnText.pointsBack("ثم ساق الحديث بمثله"))
        assertTrue(MatnText.pointsBack("حدثنا شعبة، عن منصور، بهذا الإسناد مثله"))
        // Whole hadiths that use the words.
        assertFalse(MatnText.pointsBack("وكانوا سبعين أو نحوه."))
        assertFalse(MatnText.pointsBack("قال \" تصدق بهذا \""))
        assertFalse(MatnText.pointsBack("من بنى مسجدا لله بنى الله له في الجنة مثله \""))
    }

    // -- Next to learn (UI review P1-4) ------------------------------------------------------------------------------

    @Test
    fun aBookOffersToLearnOnlyHadithsSplitIntoChainAndMatnWhenItsCollectionGivesChains() = runBlocking {
        // Bukhari 4 is a note on the one before it («قال ابن شهاب وأخبرني أبو سلمة…»).
        assertEquals(
            listOf(LibraryFixture.BUKHARI_1, LibraryFixture.BUKHARI_2, LibraryFixture.BUKHARI_3),
            reader.hadithIdsToLearnInBook(1),
        )
        // A collection without chains splits none, and all of its hadiths are offered.
        assertEquals(reader.hadithIdsInBook(RIYAD_BOOK), reader.hadithIdsToLearnInBook(RIYAD_BOOK))
        assertTrue(reader.hadithIdsInBook(RIYAD_BOOK).isNotEmpty())
        // The Forty's chains are borrowed, its rows unsplit: all of an-Nawawi's are offered, with a chain or without.
        assertEquals(listOf(LibraryFixture.FORTY_3_BORROWED, LibraryFixture.FORTY_30_NO_CHAIN), reader.hadithIdsToLearnInBook(7))
    }

    // -- Finding -----------------------------------------------------------------------------------------------------

    @Test
    fun aSearchFindsAWordOfAMatnWithOrWithoutTashkeel() = runBlocking {
        assertEquals(listOf(LibraryFixture.TIRMIDHI), reader.search("احفظ الله", 10))
        assertEquals(listOf(LibraryFixture.TIRMIDHI), reader.search("احْفَظِ اللَّهَ", 10))
        // A prefix of a word is enough.
        assertEquals(listOf(LibraryFixture.TIRMIDHI), reader.search("احف", 10))
    }

    @Test
    fun aSearchFindsEveryHadithThatHasTheWordAndHonoursItsLimit() = runBlocking {
        val found = reader.search("بالنيات", 10)

        assertTrue(LibraryFixture.BUKHARI_1 in found)
        assertTrue(LibraryFixture.RIYAD_1_NO_CHAIN in found)
        assertEquals(1, reader.search("بالنيات", 1).size)
    }

    @Test
    fun aBlankOrUnmatchedSearchFindsNothing() = runBlocking {
        assertTrue(reader.search("", 10).isEmpty())
        assertTrue(reader.search("   ", 10).isEmpty())
        assertTrue(reader.search("zzzz", 10).isEmpty())
        assertTrue(reader.search("كلمةلاوجودلها", 10).isEmpty())
    }

    // -- The shelf ---------------------------------------------------------------------------------------------------

    @Test
    fun theShelfListsTheCollectionsThenTheirBooksWithTheirCounts() = runBlocking {
        val groups = reader.groups()

        val collections = groups.filter { it.parentId == null }
        assertEquals(
            listOf("صحيح البخاري", "صحيح مسلم", "سنن أبي داود", "جامع الترمذي", "رياض الصالحين", "الأربعينات"),
            collections.map { it.title },
        )
        assertEquals(listOf(5, 2, 1, 1, 2, 6), collections.map { it.hadithCount })
        assertEquals(collections, groups.take(collections.size))
        assertTrue("a collection has a negative id", collections.all { it.id < 0 })

        val books = groups.filter { it.parentId != null }.sortedBy { it.id }
        assertEquals(listOf(1L, 2L, 3L, 4L, 5L, 6L, 7L, 8L, 9L), books.map { it.id })
        assertEquals(listOf("كتاب بدء الوحى", "كتاب الإيمان", "كتاب الإيمان", "كتاب السنة"), books.take(4).map { it.title })
        assertEquals(listOf(4, 1, 2, 1, 1, 2, 2, 2, 2), books.map { it.hadithCount })
        val parentOf = books.associate { it.id to collections.first { c -> c.id == it.parentId }.title }
        assertEquals("صحيح البخاري", parentOf[1L])
        assertEquals("صحيح البخاري", parentOf[2L])
        assertEquals("صحيح مسلم", parentOf[3L])
        assertEquals("رياض الصالحين", parentOf[6L])
        assertEquals("الأربعينات", parentOf[7L])
        assertEquals("الأربعينات", parentOf[9L])
        assertEquals(collections.sumOf { it.hadithCount }, books.sumOf { it.hadithCount })
    }

    @Test
    fun aBooksHadithsComeInItsOrderAndPlaceWhereTheyAreFiled() = runBlocking {
        assertEquals(
            listOf(LibraryFixture.BUKHARI_1, LibraryFixture.BUKHARI_2, LibraryFixture.BUKHARI_3, LibraryFixture.BUKHARI_4_NO_CHAIN),
            reader.hadithIdsInBook(1),
        )
        assertEquals(listOf(LibraryFixture.BUKHARI_8), reader.hadithIdsInBook(2))
        assertEquals(
            LibraryFixture.ALL_HADITHS.toSet(),
            reader.placements(LibraryFixture.ALL_HADITHS).map { it.hadithId }.toSet(),
        )
        assertEquals(1L, reader.placements(listOf(LibraryFixture.BUKHARI_3)).single().groupId)
        assertEquals(setOf(LibraryFixture.BUKHARI_1), reader.knownHadithIds(listOf(LibraryFixture.BUKHARI_1, 1L)))
    }

    @Test
    fun theHadithsOfTheShelfAreOrderedByCollectionThenPosition() = runBlocking {
        val positions = reader.hadiths(LibraryFixture.ALL_HADITHS).map { it.hadith.position }

        assertEquals(positions.sorted(), positions)
        assertEquals(positions.size, positions.toSet().size)
    }

    // -- Narrators ---------------------------------------------------------------------------------------------------

    @Test
    fun aNarratorCarriesTheNumberOfHadithsHeIsIn() = runBlocking {
        val aisha = reader.narrator(4049)!!

        assertEquals("عائشة بنت أبي بكر الصديق", aisha.fullName)
        assertEquals(2, aisha.hadithCount)
        assertEquals(LibraryReader.COMPANION_TIER, aisha.tier)
        assertEquals(2, reader.narrator(5175)!!.hadithCount)
        assertEquals(LibraryReader.NARRATOR_TIER, reader.narrator(3443)!!.tier)
        assertNull(reader.narrator(1L))
    }

    @Test
    fun theHadithsThroughANarratorAreThoseWhoseChainHasHim() = runBlocking {
        assertEquals(
            listOf(LibraryFixture.BUKHARI_2, LibraryFixture.BUKHARI_3),
            reader.hadithIdsThroughNarrator(5594, 10),
        )
        assertEquals(1, reader.hadithIdsThroughNarrator(5594, 1).size)
        assertEquals(setOf(5913L), reader.knownNarratorIds(listOf(5913L, 1L)))
        assertNotNull(reader.narrator(5913))
    }

    @Test
    fun theHadithsThroughACompanionIncludeTheFortyHadithThatBorrowsTheChain() = runBlocking {
        val companion = reader.hadith(LibraryFixture.BUKHARI_8)!!.sanad.last().narrator.id

        val through = reader.hadithIdsThroughNarrator(companion, 50)

        assertTrue(LibraryFixture.BUKHARI_8 in through)
        assertTrue(LibraryFixture.FORTY_3_BORROWED in through)
    }

    private companion object {
        const val RIYAD_BOOK = 6L
    }
}
