package com.mutqan.hadith.data.library

import androidx.room.Dao
import androidx.room.Query
import androidx.room.RawQuery
import androidx.sqlite.db.SimpleSQLiteQuery
import androidx.sqlite.db.SupportSQLiteQuery

/** Reads the library. Every query is bounded: by id, by book, by chapter or by a limit. */
@Dao
interface LibraryDao {
    @Query("SELECT value FROM meta WHERE `key` = :key")
    suspend fun meta(key: String): String?

    @Query("SELECT * FROM collection ORDER BY position")
    suspend fun collections(): List<LibraryCollectionEntity>

    /** The collections whose rows carry their own chains, not only chains borrowed from another collection's. */
    @Query("SELECT DISTINCT collectionId FROM hadith WHERE primaryChain IS NOT NULL AND chainFrom IS NULL")
    suspend fun collectionsWithOwnChains(): List<String>

    @Query("SELECT * FROM book WHERE collectionId = :collectionId ORDER BY position")
    suspend fun books(collectionId: String): List<LibraryBookEntity>

    @Query("SELECT * FROM chapter WHERE bookId = :bookId ORDER BY position")
    suspend fun chapters(bookId: Long): List<LibraryChapterEntity>

    @Query("SELECT * FROM hadith WHERE id = :id")
    suspend fun hadith(id: Long): LibraryHadithEntity?

    @Query("SELECT * FROM hadith_section WHERE hadithId = :hadithId ORDER BY idx")
    suspend fun sections(hadithId: Long): List<LibrarySectionEntity>

    @Query("SELECT * FROM chain_link WHERE hadithId = :hadithId ORDER BY chainIndex, orderIndex")
    suspend fun links(hadithId: Long): List<LibraryChainLinkEntity>

    @Query("SELECT * FROM narrator WHERE id = :id")
    suspend fun narrator(id: Long): LibraryNarratorEntity?

    @Query("SELECT * FROM collection WHERE id = :id")
    suspend fun collection(id: String): LibraryCollectionEntity?

    @Query("SELECT * FROM book ORDER BY collectionId, position")
    suspend fun allBooks(): List<LibraryBookEntity>

    @Query("SELECT * FROM chapter WHERE id IN (:ids)")
    suspend fun chaptersById(ids: Collection<Long>): List<LibraryChapterEntity>

    @Query("SELECT * FROM hadith WHERE id IN (:ids)")
    suspend fun hadiths(ids: Collection<Long>): List<LibraryHadithEntity>

    @Query("SELECT * FROM hadith WHERE bookId = :bookId ORDER BY numberInBook")
    suspend fun hadithsInBook(bookId: Long): List<LibraryHadithEntity>

    @Query("SELECT * FROM hadith_section WHERE hadithId IN (:hadithIds) ORDER BY hadithId, idx")
    suspend fun sections(hadithIds: Collection<Long>): List<LibrarySectionEntity>

    @Query("SELECT * FROM grade WHERE hadithId IN (:hadithIds) ORDER BY hadithId, idx")
    suspend fun grades(hadithIds: Collection<Long>): List<LibraryGradeEntity>

    @Query("SELECT * FROM chain_link WHERE hadithId IN (:hadithIds) ORDER BY hadithId, chainIndex, orderIndex")
    suspend fun links(hadithIds: Collection<Long>): List<LibraryChainLinkEntity>

    @Query("SELECT * FROM narrator WHERE id IN (:ids)")
    suspend fun narrators(ids: Collection<Long>): List<LibraryNarratorEntity>

    /** Up to [limit] hadiths with [narratorId] in one of their chains, in the order of the shelf. */
    @Query(
        "SELECT DISTINCT h.id FROM chain_link l JOIN hadith h ON h.id = l.hadithId " +
            "JOIN collection c ON c.id = h.collectionId WHERE l.narratorId = :narratorId " +
            "ORDER BY c.position, h.position LIMIT :limit",
    )
    suspend fun hadithIdsThroughNarrator(narratorId: Long, limit: Int): List<Long>

    /** Where each of [ids] is filed. */
    @Query("SELECT id AS hadithId, bookId AS groupId FROM hadith WHERE id IN (:ids)")
    suspend fun placements(ids: Collection<Long>): List<com.mutqan.hadith.data.relation.HadithPlacement>

    /** The ones of [ids] the library has no chain for: their collection gives none, or no chain reaches the Companion. */
    @Query(
        "SELECT h.id FROM hadith h JOIN collection c ON c.id = h.collectionId " +
            "WHERE h.id IN (:ids) AND (c.hasChains = 0 OR h.primaryChain IS NULL)",
    )
    suspend fun textOnlyHadithIds(ids: Collection<Long>): List<Long>

    @Query("SELECT id FROM hadith WHERE id IN (:ids)")
    suspend fun knownHadithIds(ids: Collection<Long>): List<Long>

    @Query("SELECT id FROM narrator WHERE id IN (:ids)")
    suspend fun knownNarratorIds(ids: Collection<Long>): List<Long>

    @RawQuery
    suspend fun ids(query: SupportSQLiteQuery): List<Long>

    /**
     * Ids of the hadiths whose words hold every term of [match], an FTS4 MATCH expression over
     * [com.mutqan.hadith.data.text.ArabicNormalizer] text (`word*` for a prefix), at most [limit] of them, in no
     * particular order.
     */
    suspend fun search(match: String, limit: Int): List<Long> =
        ids(SimpleSQLiteQuery("SELECT docid FROM hadith_search WHERE hadith_search MATCH ? LIMIT ?", arrayOf(match, limit)))
}
