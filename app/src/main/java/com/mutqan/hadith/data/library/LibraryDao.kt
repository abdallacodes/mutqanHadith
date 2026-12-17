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
