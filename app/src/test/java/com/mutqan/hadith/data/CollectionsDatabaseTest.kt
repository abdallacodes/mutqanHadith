package com.mutqan.hadith.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.mutqan.hadith.data.db.MutqanDatabase
import com.mutqan.hadith.data.entity.MasteryRecordEntity
import com.mutqan.hadith.data.entity.NarratorReviewEventEntity
import com.mutqan.hadith.data.library.LibraryDatabase
import com.mutqan.hadith.data.library.LibraryFixture
import com.mutqan.hadith.data.library.LibraryReader
import com.mutqan.hadith.data.repository.LibraryHadithRepository
import com.mutqan.hadith.data.repository.RoomBackupRepository
import com.mutqan.hadith.data.repository.RoomCollectionRepository
import com.mutqan.hadith.domain.backup.UserData
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Personal collections on the real schema and the library fixture, with the user's study history next to them. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CollectionsDatabaseTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var db: MutqanDatabase
    private lateinit var library: LibraryDatabase
    private lateinit var reader: LibraryReader
    private lateinit var collections: RoomCollectionRepository

    @Before
    fun setUp() {
        db = MutqanDatabase.builder(context, name = null).allowMainThreadQueries().build()
        library = LibraryFixture.open(context)
        reader = LibraryReader(library.libraryDao())
        collections = RoomCollectionRepository(db, reader)
    }

    @After
    fun tearDown() {
        db.close()
        library.close()
    }

    // Hadiths of the fixture, named by their place in these tests.
    private val H11 = LibraryFixture.BUKHARI_1
    private val H12 = LibraryFixture.BUKHARI_2
    private val H13 = LibraryFixture.BUKHARI_3
    private val H14 = LibraryFixture.BUKHARI_8
    private val H15 = LibraryFixture.MUSLIM_8A
    private val H16 = LibraryFixture.ABU_DAWUD
    private val H19 = LibraryFixture.TIRMIDHI

    private fun record(hadithId: Long, matn: Float = 6f, sanad: Float = 2f) = MasteryRecordEntity(
        hadithId, matn, sanad, matnLastReviewedAt = 1_000L, sanadLastReviewedAt = 2_000L, nextReviewDue = 9_000L, repetitionCount = 3,
    )

    /** A study history on hadiths [H11] and [H12]: their mastery records and the narrator outcome of [H11]. */
    private suspend fun studyHistory(): Pair<List<MasteryRecordEntity>, List<NarratorReviewEventEntity>> {
        db.masteryDao().upsertAll(listOf(record(H11, 12.5f, 3.25f), record(H12)))
        val chain = LibraryHadithRepository(reader, db).getWithSanad(H11)!!.sanad.map { it.narrator.id }
        db.reviewHistoryDao().insertAll(chain.mapIndexed { i, id -> NarratorReviewEventEntity(hadithId = H11, narratorId = id, reviewedAt = 5_000L + i, succeeded = i != 1) })
        return db.masteryDao().getAll() to db.reviewHistoryDao().getAll()
    }

    private fun rowCount(table: String): Int = db.openHelper.writableDatabase.query("SELECT COUNT(*) FROM $table").use { it.moveToFirst(); it.getInt(0) }

    /** Every hadith of the library with its chain, to see that nothing done to a collection reaches it. */
    private fun libraryRows() = runBlocking { reader.hadiths(LibraryFixture.ALL_HADITHS) }

    @Test
    fun aFreshInstallStartsWithNoCollections() = runBlocking {
        assertTrue(collections.observeAll().first().isEmpty())
        assertEquals(LibraryFixture.ALL_HADITHS.size, libraryRows().size)
    }

    @Test
    fun aCollectionIsCreatedWithItsFirstHadithInOneStep() = runBlocking {
        val id = collections.create("Friday sermon", accent = 2, createdAt = 100, firstHadithId = H11)

        val summary = collections.observeAll().first().single()
        assertEquals(id, summary.id)
        assertEquals("Friday sermon", summary.title)
        assertEquals(2, summary.accent)
        assertEquals(1, summary.hadithCount)
        assertEquals(listOf(H11), collections.getHadithIds(id))
    }

    @Test
    fun theHadithsOfACollectionComeInTheOrderTheyWereAdded() = runBlocking {
        val id = collections.create("Order", 0, createdAt = 1)
        collections.add(id, H13, addedAt = 30)
        collections.add(id, H11, addedAt = 10)
        collections.add(id, H12, addedAt = 20)

        assertEquals(listOf(H11, H12, H13), collections.getHadithIds(id))
        assertEquals(listOf(H11, H12, H13), collections.observeHadiths(id).first().map { it.id })
    }

    @Test
    fun addingAHadithTwiceKeepsOneReferenceAndTheFirstDate() = runBlocking {
        val id = collections.create("Twice", 0, createdAt = 1)
        collections.add(id, H15, addedAt = 10)
        collections.add(id, H16, addedAt = 15)
        collections.add(id, H15, addedAt = 99)

        assertEquals(listOf(H15, H16), collections.getHadithIds(id))
        assertEquals(2, collections.observeAll().first().single().hadithCount)
    }

    @Test
    fun removingAHadithTakesItOutOfThatCollectionOnly() = runBlocking {
        val a = collections.create("A", 0, createdAt = 1, firstHadithId = H11)
        val b = collections.create("B", 0, createdAt = 2, firstHadithId = H11)
        val libraryBefore = libraryRows()

        collections.remove(a, H11)

        assertTrue(collections.getHadithIds(a).isEmpty())
        assertEquals(listOf(H11), collections.getHadithIds(b))
        assertEquals(libraryBefore, libraryRows())
    }

    @Test
    fun summariesListTheNewestFirstAndCountAnEmptyCollectionAsZero() = runBlocking {
        collections.create("Old", 0, createdAt = 10, firstHadithId = H11)
        collections.create("New", 0, createdAt = 20)

        assertEquals(listOf("New" to 0, "Old" to 1), collections.observeAll().first().map { it.title to it.hadithCount })
    }

    @Test
    fun aHadithKnowsWhichCollectionsItIsIn() = runBlocking {
        val a = collections.create("A", 0, 1, firstHadithId = H14)
        val b = collections.create("B", 0, 2, firstHadithId = H14)
        collections.create("C", 0, 3, firstHadithId = H15)

        assertEquals(setOf(a, b), collections.observeCollectionIdsOf(H14).first())
        assertEquals(setOf(H14, H15), collections.observeCollectedHadithIds().first())
        assertTrue(collections.observeCollectionIdsOf(H16).first().isEmpty())
    }

    @Test
    fun aNameIsTakenWhateverItsCaseExceptByTheCollectionThatHasIt() = runBlocking {
        val id = collections.create("Adhkar", 0, 1)

        assertTrue(collections.isTitleTaken("adhkar"))
        assertTrue(collections.isTitleTaken("ADHKAR"))
        assertFalse("it may be saved again under its own name", collections.isTitleTaken("Adhkar", exceptId = id))
        assertFalse(collections.isTitleTaken("Other"))
    }

    @Test
    fun updatingACollectionChangesItsNameAndAccentOnly() = runBlocking {
        val id = collections.create("Before", 0, createdAt = 7, firstHadithId = H12)

        collections.update(id, "After", 4)

        val summary = collections.observeAll().first().single()
        assertEquals(Triple("After", 4, 7L), Triple(summary.title, summary.accent, summary.createdAt))
        assertEquals(listOf(H12), collections.getHadithIds(id))
    }

    // -- Cascade isolation: deleting a collection never reaches the library or the study history ----------------------

    @Test
    fun deletingACollectionRemovesItsReferencesAndNoHadith() = runBlocking {
        val doomed = collections.create("Doomed", 0, 1)
        listOf(H11, H12, H13).forEachIndexed { i, id -> collections.add(doomed, id, addedAt = i.toLong()) }
        val hadithsBefore = libraryRows()
        assertEquals(3, rowCount("hadith_collection_cross_ref"))

        collections.delete(doomed)

        assertEquals("its references are gone", 0, rowCount("hadith_collection_cross_ref"))
        assertEquals(0, rowCount("collections"))
        assertEquals("every hadith, with its chain, is as it was", hadithsBefore, libraryRows())
        assertEquals(LibraryFixture.ALL_HADITHS.size, libraryRows().size)
    }

    @Test
    fun deletingACollectionLeavesTheStudyHistoryOfItsHadithsAsItWas() = runBlocking {
        val (masteryBefore, eventsBefore) = studyHistory()
        val doomed = collections.create("Doomed", 0, 1, firstHadithId = H11)
        collections.add(doomed, H12, addedAt = 2)

        collections.delete(doomed)

        assertEquals(masteryBefore, db.masteryDao().getAll())
        assertEquals(eventsBefore, db.reviewHistoryDao().getAll())
        assertEquals(2, db.masteryDao().getAll().size)
    }

    @Test
    fun deletingOneCollectionLeavesAnotherThatHoldsTheSameHadiths() = runBlocking {
        val kept = collections.create("Kept", 0, 1)
        val doomed = collections.create("Doomed", 0, 2)
        listOf(H11, H12).forEach { collections.add(kept, it, 10); collections.add(doomed, it, 10) }

        collections.delete(doomed)

        assertEquals(listOf(H11, H12), collections.getHadithIds(kept))
        assertEquals(listOf("Kept" to 2), collections.observeAll().first().map { it.title to it.hadithCount })
    }

    @Test
    fun deletingAnEmptyOrMissingCollectionIsHarmless() = runBlocking {
        val empty = collections.create("Empty", 0, 1)

        collections.delete(empty)
        collections.delete(empty)
        collections.delete(424_242)

        assertTrue(collections.observeAll().first().isEmpty())
        assertEquals(LibraryFixture.ALL_HADITHS.size, libraryRows().size)
    }

    // -- Collections are not progress: nothing that touches progress touches them -----------------------------------

    @Test
    fun resettingProgressKeepsTheCollections() = runBlocking {
        studyHistory()
        val id = collections.create("Mine", 0, 1, firstHadithId = H11)

        RoomBackupRepository(db, reader).clearUserData()

        assertTrue(db.masteryDao().getAll().isEmpty())
        assertEquals(listOf(H11), collections.getHadithIds(id))
    }

    @Test
    fun restoringABackupKeepsTheCollections() = runBlocking {
        val (mastery, events) = studyHistory()
        val id = collections.create("Mine", 0, 1)
        collections.add(id, H11, 5)
        collections.add(id, H19, 6)

        RoomBackupRepository(db, reader).replaceUserData(UserData(mastery.take(1), events.take(1)))

        assertEquals(1, db.masteryDao().getAll().size)
        assertEquals(listOf(H11, H19), collections.getHadithIds(id))
    }

    @Test
    fun aHadithTheLibraryDoesNotHoldIsLeftOutOfTheCollectionsList() = runBlocking {
        val id = collections.create("Mine", 0, 1)
        collections.add(id, H11, 5)
        collections.add(id, 987_654, 6)
        collections.add(id, H12, 7)

        assertEquals(listOf(H11, H12), collections.observeHadiths(id).first().map { it.id })
    }

    @Test
    fun theCollectionsSurviveOpeningTheDatabaseAgain() = runBlocking {
        val name = "collections-reopen.db"
        val first = MutqanDatabase.builder(context, name).allowMainThreadQueries().build()
        val id = RoomCollectionRepository(first, reader).create("Mine", 3, 1, firstHadithId = H11)
        RoomCollectionRepository(first, reader).add(id, H12, 2)
        first.close()

        val reopened = MutqanDatabase.builder(context, name).allowMainThreadQueries().build()
        val repo = RoomCollectionRepository(reopened, reader)

        assertEquals(listOf(H11, H12), repo.getHadithIds(id))
        assertEquals("Mine", repo.observeAll().first().single().title)
        reopened.close()
        context.deleteDatabase(name)
        Unit
    }
}
