package com.mutqan.hadith.domain.repository

import com.mutqan.hadith.data.entity.CatalogGroupEntity
import com.mutqan.hadith.data.entity.CollectionEntity
import com.mutqan.hadith.data.entity.HadithEntity
import com.mutqan.hadith.data.entity.MasteryRecordEntity
import com.mutqan.hadith.data.entity.NarratorEntity
import com.mutqan.hadith.data.entity.NarratorReviewEventEntity
import com.mutqan.hadith.data.relation.HadithPlacement
import com.mutqan.hadith.data.relation.HadithWithFullSanad
import com.mutqan.hadith.domain.model.CollectionSummary
import com.mutqan.hadith.domain.model.HadithOutcomeCount
import com.mutqan.hadith.domain.model.NarratorOutcomeCount
import kotlinx.coroutines.flow.Flow

/**
 * The library's hadiths, read a bounded slice at a time: by id, by book, by narrator with a limit, or the ones the
 * learner has taken into study. Nothing here reads the whole library (tens of thousands of hadiths).
 */
interface HadithRepository {
    suspend fun getWithSanad(id: Long): HadithWithFullSanad?

    /** The hadiths of [ids] the library holds, in the order of [ids]. */
    suspend fun getWithSanad(ids: Collection<Long>): List<HadithWithFullSanad>

    /** Up to [limit] hadiths with no mastery record yet, in the order of the shelf, from the book new hadiths come from. */
    suspend fun getUnseen(limit: Int = UNSEEN_LIMIT): List<HadithWithFullSanad>

    /** The hadiths the learner has taken into study (those with a mastery record). */
    suspend fun getStudied(): List<HadithWithFullSanad>

    /** Up to [limit] hadiths whose primary chain passes through [narratorId], in the order of the shelf. */
    suspend fun getThroughNarrator(narratorId: Long, limit: Int = THROUGH_NARRATOR_LIMIT): List<HadithWithFullSanad>

    /** The shelf: every collection and its books, among their siblings' order. */
    fun observeGroups(): Flow<List<CatalogGroupEntity>>

    /**
     * The ones of [hadithIds] the library has no chain for ([HadithEntity.hasChain] false): learned by the matn alone. One
     * bounded query, for the screens that have only the learner's records in hand.
     */
    suspend fun getTextOnlyIds(hadithIds: Collection<Long>): Set<Long> =
        getWithSanad(hadithIds).filter { !it.hadith.hasChain }.mapTo(HashSet()) { it.hadith.id }

    /** Where each of [hadithIds] is filed. */
    suspend fun getPlacements(hadithIds: Collection<Long>): List<HadithPlacement>

    /** The hadiths filed directly under [groupId] (a book) in its order; none for a collection. */
    fun getHadithsInGroup(groupId: Long): Flow<List<HadithEntity>>

    /**
     * The hadiths filed under any of [groupIds] whose words hold every word of [query], with or without tashkeel, at
     * most [SEARCH_LIMIT] of the library's matches; a query with nothing searchable in it finds none.
     */
    fun searchInGroups(groupIds: Collection<Long>, query: String): Flow<List<HadithEntity>>

    companion object {
        const val UNSEEN_LIMIT = 50
        const val THROUGH_NARRATOR_LIMIT = 300
        const val SEARCH_LIMIT = 300
    }
}

interface NarratorRepository {
    /** The narrator under sunnah.com's [id], by sunnah.com's name for them; null when the library has none. */
    suspend fun get(id: Long): NarratorEntity?
}

/** A [NarratorRepository] with nobody in it; the default for code that is not given the real one. */
class NoNarrators : NarratorRepository {
    override suspend fun get(id: Long): NarratorEntity? = null
}

/**
 * The user's personal collections of hadiths. A collection only ever refers to hadiths: nothing here creates, changes
 * or removes a hadith, a mastery record or any other study data.
 */
interface CollectionRepository {
    /** Every collection with its size, newest first. */
    fun observeAll(): Flow<List<CollectionSummary>>

    /** One collection; emits null when it does not exist or is deleted. */
    fun observe(id: Long): Flow<CollectionEntity?>

    /** The hadiths of a collection in the order they were added. */
    fun observeHadiths(collectionId: Long): Flow<List<HadithEntity>>

    /** The ids of the collections a hadith is in. */
    fun observeCollectionIdsOf(hadithId: Long): Flow<Set<Long>>

    /** The ids of all hadiths that are in some collection. */
    fun observeCollectedHadithIds(): Flow<Set<Long>>

    /** The ids of a collection's hadiths in the order they were added. */
    suspend fun getHadithIds(collectionId: Long): List<Long>

    /** Whether another collection than [exceptId] already has this name, whatever its case. */
    suspend fun isTitleTaken(title: String, exceptId: Long = 0): Boolean

    /** Creates a collection, together with its first hadith if one is given, or not at all; returns its id. */
    suspend fun create(title: String, accent: Int, createdAt: Long, firstHadithId: Long? = null): Long

    suspend fun update(id: Long, title: String, accent: Int)

    /** Deletes the collection and its references to hadiths; the hadiths themselves stay. */
    suspend fun delete(id: Long)

    /** Puts a hadith in a collection; nothing happens if it is there already. */
    suspend fun add(collectionId: Long, hadithId: Long, addedAt: Long)

    suspend fun remove(collectionId: Long, hadithId: Long)

    /** When a hadith was put in a collection, which sets its place in it; null when it is not in it. */
    suspend fun getAddedAt(collectionId: Long, hadithId: Long): Long?
}

interface ReviewRepository {
    suspend fun getMastery(hadithId: Long): MasteryRecordEntity?

    /** Mastery records whose `nextReviewDue` is at or before [now]. */
    suspend fun getDueMastery(now: Long): List<MasteryRecordEntity>

    /** Persists the new mastery state and the per-narrator outcomes of the same review atomically. */
    suspend fun saveReview(record: MasteryRecordEntity, narratorEvents: List<NarratorReviewEventEntity>)

    /** Records narrator outcomes without touching the Hadith's mastery state. */
    suspend fun logNarratorEvents(narratorEvents: List<NarratorReviewEventEntity>)

    suspend fun getAllMastery(): List<MasteryRecordEntity>

    fun observeAllMastery(): Flow<List<MasteryRecordEntity>>

    suspend fun getNarratorOutcomeCounts(hadithId: Long): List<NarratorOutcomeCount>

    /** Per-narrator tallies over every Hadith and review. */
    suspend fun getNarratorOutcomeTotals(): List<NarratorOutcomeCount>

    /** One narrator's tally in each Hadith they appear in. */
    suspend fun getOutcomeCountsByHadith(narratorId: Long): List<HadithOutcomeCount>

    /** The moments reviews were recorded, in epoch millis; each review is listed once. */
    suspend fun getReviewTimestamps(): List<Long>
}
