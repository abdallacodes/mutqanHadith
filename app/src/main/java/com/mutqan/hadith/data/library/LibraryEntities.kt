package com.mutqan.hadith.data.library

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/*
 * The library: sunnah.com's hadith table as tools/import_sunnah.py reads it, Arabic only. The app never writes these
 * tables; the whole database is built by the import tool (`build`, then `pack` against this schema), bundled in the app
 * and replaced wholesale when the library is refreshed. Ids are sunnah.com's own, stable from one refresh to the next.
 */

/** A collection: «صحيح البخاري», «رياض الصالحين»... [id] is sunnah.com's name for it (`bukhari`). */
@Entity(tableName = "collection")
data class LibraryCollectionEntity(
    @PrimaryKey val id: String,
    /** Its place on the shelf, from 1. */
    val position: Int,
    val title: String?,
    /** Whether sunnah.com marks the chains of its hadiths (the six books today). */
    val hasChains: Boolean,
    val hadithCount: Int,
)

/** A book (كتاب) of a collection. [bookNumber] is sunnah.com's: `1`, `introduction`, `35b`. */
@Entity(tableName = "book", indices = [Index(value = ["collectionId", "bookNumber"], unique = true)])
data class LibraryBookEntity(
    @PrimaryKey val id: Long,
    val collectionId: String,
    val bookNumber: String,
    /** Its place in the collection, from 1. */
    val position: Int,
    /** Null when sunnah.com gives none; the book is then shown by its number. */
    val title: String?,
    val hadithCount: Int,
    /** Whether any of its hadiths has a chain; in the Forty, an-Nawawi's book has (borrowed) and the other two have not. */
    val hasChains: Boolean,
)

/** A chapter (باب) of a book. Many are titled «باب» alone. */
@Entity(tableName = "chapter", indices = [Index(value = ["bookId", "babId"], unique = true)])
data class LibraryChapterEntity(
    @PrimaryKey val id: Long,
    val bookId: Long,
    /** sunnah.com's chapter key within the book; orders the chapters. */
    val babId: Double,
    /** Its place in the book, from 1. */
    val position: Int,
    val number: String?,
    val title: String,
)

/** A hadith. Its words are its [LibrarySectionEntity] rows, its chains [LibraryChainEntity] rows. */
@Entity(
    tableName = "hadith",
    indices = [
        Index(value = ["bookId", "numberInBook"]),
        Index(value = ["chapterId"]),
        Index(value = ["collectionId", "position"], unique = true),
    ],
)
data class LibraryHadithEntity(
    /** sunnah.com's Arabic URN. */
    @PrimaryKey val id: Long,
    val collectionId: String,
    val bookId: Long,
    val chapterId: Long,
    /** Its place in the whole collection, from 1. */
    val position: Int,
    /** Its place in its book, from 1: sunnah.com's in-book reference. */
    val numberInBook: Int,
    /** The number the collection gives it: `1`, `8 a`. */
    val hadithNumber: String,
    /** The index of the first chain that reaches the Companion; null when none does. */
    val primaryChain: Int?,
    /** When sunnah.com last changed the row. */
    val sourceUpdatedAt: String?,
    /**
     * The six-book hadith whose primary chain this one's chain is a copy of: a hadith of an-Nawawi's Forty, which keeps
     * his wording and borrows the chain of the narration he quotes (D-035, tools/data/sunnah/forty_links.json).
     */
    val chainFrom: Long?,
)

/** One part of a hadith's words, in order: `isnad`, `matn`, `note` (the compiler's words after it) or `text` (unmarked). */
@Entity(tableName = "hadith_section", primaryKeys = ["hadithId", "idx"])
data class LibrarySectionEntity(
    val hadithId: Long,
    val idx: Int,
    val kind: String,
    val text: String,
)

/** A grade of a hadith and who gave it (null when the collection's usual grader is meant). */
@Entity(tableName = "grade", primaryKeys = ["hadithId", "idx"])
data class LibraryGradeEntity(
    val hadithId: Long,
    val idx: Int,
    val gradedBy: String?,
    val grade: String,
)

/** A narrator under sunnah.com's id: one id is one person. */
@Entity(tableName = "narrator")
data class LibraryNarratorEntity(
    @PrimaryKey val id: Long,
    /** sunnah.com's canonical name for the person. */
    val name: String,
    /** Marked as the Companion of at least one chain. */
    val isCompanion: Boolean,
    /** How many hadiths have the narrator in one of their chains. */
    val hadithCount: Int,
)

/** One chain of a hadith; a hadith with taḥwīl has several. */
@Entity(tableName = "chain", primaryKeys = ["hadithId", "chainIndex"])
data class LibraryChainEntity(
    val hadithId: Long,
    val chainIndex: Int,
    /** The section the chain is written in. */
    val sectionIdx: Int,
    val reachesCompanion: Boolean,
)

/** One narrator of a chain, in the order written: the compiler's teacher first, the Companion last. */
@Entity(
    tableName = "chain_link",
    primaryKeys = ["hadithId", "chainIndex", "orderIndex"],
    indices = [Index(value = ["narratorId"])],
)
data class LibraryChainLinkEntity(
    val hadithId: Long,
    val chainIndex: Int,
    val orderIndex: Int,
    val narratorId: Long,
    /** `first` (the compiler's teacher), `chain` or `sahabi`. */
    val role: String,
    /** The transmission term, unvowelled («حدثنا», «عن»); null for a co-narrator or when none is known. */
    val term: String?,
    /** Joined to the narrator before by «و» (or offered as an alternative by «أو»): not a link of the line itself. */
    val coNarrator: Boolean,
    /** The name as the chain writes it, vowelled. */
    val shownName: String,
    /** The words written between the previous narrator and this one, vowelled. */
    val gapText: String,
)

/** Facts about the library itself: `schemaVersion`, `sourceSha256`, `attribution`... */
@Entity(tableName = "meta")
data class LibraryMetaEntity(
    @PrimaryKey val key: String,
    val value: String,
)
