package com.mutqan.hadith.data.entity

/**
 * A narrator of the library: one sunnah.com id is one person. Not a table; see [HadithEntity].
 */
data class NarratorEntity(
    /** sunnah.com's narrator id. */
    val id: Long,
    /** The name as the chain at hand writes it, in the nominative and unvowelled; sunnah.com's name outside a chain. */
    val primaryName: String,
    /** sunnah.com's canonical name for the person. */
    val fullName: String,
    /** Their place in the chain at hand: the Companion, the compiler's teacher, or a narrator; see `TierRank`. */
    val tier: String,
    val isPivot: Boolean = false,
    /** In how many hadiths of the whole library he is in a chain; 0 when read from a chain. */
    val hadithCount: Int = 0,
)
