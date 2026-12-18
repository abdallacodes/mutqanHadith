package com.mutqan.hadith.data.entity

/**
 * A shelf of the library as the library screen lists it: a collection (no [parentId]) or one of its books. Not a table;
 * see [HadithEntity].
 */
data class CatalogGroupEntity(
    /** A book's id; a collection's is negative, minus its place on the shelf, as collections have names for ids. */
    val id: Long,
    val parentId: Long?,
    val title: String,
    val titleEn: String,
    val position: Int,
    /** How many hadiths it holds, its books' included. */
    val hadithCount: Int = 0,
    /** False for a collection that gives no chains, and for its books: their hadiths are memorized by the matn alone. */
    val hasChains: Boolean = true,
    /**
     * The shelf says «المتن فقط» on it: a collection without chains, or a book without them in a collection that has some
     * (the Forty's Qudsi and ad-Dihlawi books beside an-Nawawi's).
     */
    val showsTextOnly: Boolean = !hasChains && parentId == null,
)
