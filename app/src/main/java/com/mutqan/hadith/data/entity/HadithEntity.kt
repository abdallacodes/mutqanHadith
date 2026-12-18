package com.mutqan.hadith.data.entity

/**
 * A hadith of the library as the app shows and drills it, put together from the library's rows by
 * [com.mutqan.hadith.data.library.LibraryReader]. It is not a table: the library is read-only and lives in its own
 * database ([com.mutqan.hadith.data.library.LibraryDatabase]); the learner's database only refers to it by [id].
 */
data class HadithEntity(
    /** sunnah.com's Arabic URN, stable from one library refresh to the next. */
    val id: Long,
    /** The words of the hadith after its chain (the matn sections joined), vowelled as the collection gives them. */
    val matnWithTashkeel: String,
    /** [com.mutqan.hadith.data.text.ArabicNormalizer] output of [matnWithTashkeel]. */
    val matnClean: String,
    /** The collection's title: «صحيح البخاري». */
    val sourceBook: String,
    /** The number the collection gives it: `1`, `8 a`. */
    val hadithNumber: String,
    /** The title of its chapter (باب); blank when it has none. */
    val chapter: String,
    /** Its grades with who gave them («صحيح (الألباني)»); blank when the collection gives none. */
    val grade: String,
    /** Who received the chain's first link: the collection's title, as the head of the chain. */
    val collector: String,
    /** Where it is recorded, as the first layer asks for it: «صحيح البخاري 1». */
    val takhrij: String,
    /** The Companion of its primary chain, by sunnah.com's name for him; blank when no chain reaches one. */
    val sahabi: String,
    /** The book (كتاب) it is filed under. */
    val groupId: Long? = null,
    /** Its place on the whole shelf: the collection's place times a million, plus its place in the collection. */
    val position: Long = 0,
    /**
     * False when the library has no chain for it: its collection gives none («رياض الصالحين», the Forty…), or none of
     * its chains reaches the Companion. It is then memorized by its matn alone and never leaves layer 1 (UI review P0-3).
     */
    val hasChain: Boolean = true,
    /**
     * The six-book hadith its chain is borrowed from (an-Nawawi's Forty, D-035), with that hadith's collection id and
     * number as shown («bukhari», «8»); null and blank for a hadith whose chain is its own.
     */
    val chainFromId: Long? = null,
    val chainFromCollection: String = "",
    val chainFromNumber: String = "",
)
