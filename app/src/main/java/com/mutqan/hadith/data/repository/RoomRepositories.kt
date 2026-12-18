package com.mutqan.hadith.data.repository

import androidx.room.withTransaction
import com.mutqan.hadith.data.db.MutqanDatabase
import com.mutqan.hadith.data.entity.CatalogGroupEntity
import com.mutqan.hadith.data.entity.CollectionEntity
import com.mutqan.hadith.data.entity.HadithCollectionCrossRef
import com.mutqan.hadith.data.entity.HadithEntity
import com.mutqan.hadith.data.library.LibraryReader
import com.mutqan.hadith.data.entity.MasteryRecordEntity
import com.mutqan.hadith.data.entity.NarratorEntity
import com.mutqan.hadith.data.entity.NarratorReviewEventEntity
import com.mutqan.hadith.data.relation.HadithPlacement
import com.mutqan.hadith.data.relation.HadithWithFullSanad
import com.mutqan.hadith.domain.model.CollectionSummary
import com.mutqan.hadith.domain.model.CurriculumOrder
import com.mutqan.hadith.domain.model.HadithOutcomeCount
import com.mutqan.hadith.domain.model.NarratorOutcomeCount
import com.mutqan.hadith.domain.repository.CollectionRepository
import com.mutqan.hadith.domain.repository.HadithRepository
import com.mutqan.hadith.domain.repository.NarratorRepository
import com.mutqan.hadith.domain.repository.ReviewRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

/**
 * The library's hadiths ([reader]) seen through the learner's progress ([db]) where a query needs it. New hadiths are
 * taken from [newHadithsBook] on, the first book of the shelf when it gives none, skipping the ones not worth memorizing
 * ([LibraryReader.hadithIdsToLearnInBook]).
 */
class LibraryHadithRepository(
    private val reader: LibraryReader,
    private val db: MutqanDatabase,
    private val newHadithsBook: () -> Long? = { null },
) : HadithRepository {
    override suspend fun getWithSanad(id: Long): HadithWithFullSanad? = reader.hadith(id)

    override suspend fun getWithSanad(ids: Collection<Long>): List<HadithWithFullSanad> = reader.hadiths(ids)

    override suspend fun getUnseen(limit: Int): List<HadithWithFullSanad> {
        val started = db.masteryDao().getAll().mapTo(HashSet()) { it.hadithId }
        val unseen = mutableListOf<Long>()
        // The books in shelf order from the chosen one, then the ones before it: a book is a few hundred hadiths, so
        // this stops after one or two.
        val books = reader.groups().filter { it.parentId != null }.sortedWith(compareBy({ -it.parentId!! }, { it.position }))
        val from = books.indexOfFirst { it.id == newHadithsBook() }.coerceAtLeast(0)
        for (book in books.drop(from) + books.take(from)) {
            reader.hadithIdsToLearnInBook(book.id).filterTo(unseen) { it !in started }
            if (unseen.size >= limit) break
        }
        return reader.hadiths(unseen.take(limit))
    }

    override suspend fun getStudied(): List<HadithWithFullSanad> =
        reader.hadiths(db.masteryDao().getAll().map { it.hadithId })

    override suspend fun getThroughNarrator(narratorId: Long, limit: Int): List<HadithWithFullSanad> =
        reader.hadiths(reader.hadithIdsThroughNarrator(narratorId, limit))
            .filter { h -> h.sanad.any { it.narrator.id == narratorId } }

    override fun observeGroups(): Flow<List<CatalogGroupEntity>> = flow { emit(reader.groups()) }

    override suspend fun getPlacements(hadithIds: Collection<Long>): List<HadithPlacement> = reader.placements(hadithIds)

    override suspend fun getTextOnlyIds(hadithIds: Collection<Long>): Set<Long> = reader.textOnlyHadithIds(hadithIds)

    override fun getHadithsInGroup(groupId: Long): Flow<List<HadithEntity>> =
        flow { emit(if (groupId < 0) emptyList() else reader.hadithsInBook(groupId)) }

    override fun searchInGroups(groupIds: Collection<Long>, query: String): Flow<List<HadithEntity>> = flow {
        val books = groupIds.filterTo(HashSet()) { it >= 0 }
        val found = reader.hadiths(reader.search(query, HadithRepository.SEARCH_LIMIT)).map { it.hadith }
        emit(found.filter { it.groupId in books }.sortedWith(CurriculumOrder))
    }
}

class LibraryNarratorRepository(private val reader: LibraryReader) : NarratorRepository {
    override suspend fun get(id: Long): NarratorEntity? = reader.narrator(id)
}

class RoomReviewRepository(private val db: MutqanDatabase) : ReviewRepository {
    override suspend fun getMastery(hadithId: Long): MasteryRecordEntity? =
        db.masteryDao().getByHadithId(hadithId)

    override suspend fun getDueMastery(now: Long): List<MasteryRecordEntity> =
        db.masteryDao().getDue(now)

    override suspend fun saveReview(record: MasteryRecordEntity, narratorEvents: List<NarratorReviewEventEntity>) {
        db.withTransaction {
            db.masteryDao().upsert(record)
            if (narratorEvents.isNotEmpty()) db.reviewHistoryDao().insertAll(narratorEvents)
        }
    }

    override suspend fun logNarratorEvents(narratorEvents: List<NarratorReviewEventEntity>) {
        if (narratorEvents.isNotEmpty()) db.reviewHistoryDao().insertAll(narratorEvents)
    }

    override suspend fun getAllMastery(): List<MasteryRecordEntity> = db.masteryDao().getAll()

    override fun observeAllMastery(): Flow<List<MasteryRecordEntity>> = db.masteryDao().observeAll()

    override suspend fun getNarratorOutcomeCounts(hadithId: Long): List<NarratorOutcomeCount> =
        db.reviewHistoryDao().getOutcomeCounts(hadithId)

    override suspend fun getNarratorOutcomeTotals(): List<NarratorOutcomeCount> =
        db.reviewHistoryDao().getOutcomeTotals()

    override suspend fun getOutcomeCountsByHadith(narratorId: Long): List<HadithOutcomeCount> =
        db.reviewHistoryDao().getOutcomeCountsByHadith(narratorId)

    override suspend fun getReviewTimestamps(): List<Long> = db.reviewHistoryDao().getReviewTimestamps()
}

class RoomCollectionRepository(
    private val db: MutqanDatabase,
    private val reader: LibraryReader,
) : CollectionRepository {
    private val dao get() = db.collectionDao()

    override fun observeAll(): Flow<List<CollectionSummary>> = dao.observeSummaries()

    override fun observe(id: Long): Flow<CollectionEntity?> = dao.observe(id)

    override fun observeHadiths(collectionId: Long): Flow<List<HadithEntity>> =
        dao.observeHadithIds(collectionId).map { ids -> reader.hadiths(ids).map { it.hadith } }

    override fun observeCollectionIdsOf(hadithId: Long): Flow<Set<Long>> = dao.observeCollectionIdsOf(hadithId).map { it.toSet() }

    override fun observeCollectedHadithIds(): Flow<Set<Long>> = dao.observeCollectedHadithIds().map { it.toSet() }

    override suspend fun getHadithIds(collectionId: Long): List<Long> = dao.getHadithIds(collectionId)

    override suspend fun isTitleTaken(title: String, exceptId: Long): Boolean = dao.countTitled(title, exceptId) > 0

    override suspend fun create(title: String, accent: Int, createdAt: Long, firstHadithId: Long?): Long =
        dao.insertWith(CollectionEntity(title = title, createdAt = createdAt, accent = accent), firstHadithId)

    override suspend fun update(id: Long, title: String, accent: Int) = dao.update(id, title, accent)

    override suspend fun delete(id: Long) = dao.delete(id)

    override suspend fun add(collectionId: Long, hadithId: Long, addedAt: Long) {
        dao.addReference(HadithCollectionCrossRef(collectionId, hadithId, addedAt))
    }

    override suspend fun remove(collectionId: Long, hadithId: Long) = dao.removeReference(collectionId, hadithId)

    override suspend fun getAddedAt(collectionId: Long, hadithId: Long): Long? = dao.getAddedAt(collectionId, hadithId)
}
